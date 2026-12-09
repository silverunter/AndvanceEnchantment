package com.silverenchant.listener;

import com.silverenchant.SilverEnchantments;
import com.silverenchant.api.event.EnchantTriggerEvent;
import com.silverenchant.condition.ConditionRegistry;
import com.silverenchant.diagnostics.Diagnostics;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EffectRegistry;
import com.silverenchant.effect.EnchantEffect;
import com.silverenchant.effect.Trigger;
import com.silverenchant.effect.chain.ChainContext;
import com.silverenchant.effect.chain.ExecutionChain;
import com.silverenchant.enchant.EffectConfig;
import com.silverenchant.state.Scope;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantStorage;
import com.silverenchant.util.ItemUtils;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Firework;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 所有触发器共用一个监听器，避免每个附魔各注册一堆事件。
 *
 * <p>递归保护通过 {@link ExecutionChain} 完成，而不是按玩家的全局锁：
 * <ul>
 *   <li>同一个事件上的多次派发共享一条链（例如攻击者近战 + 防具受击）；</li>
 *   <li>每个附魔执行前 {@link ExecutionChain#enter(String)} 登记祖先路径，成环直接跳过；</li>
 *   <li>附魔自身造成的伤害/闪电由 {@code EffectContext#damage} 派生新节点，
 *       监听器通过 {@link ChainContext#derived()} 识别并继承父链；</li>
 *   <li>全链共享效果执行预算，兜住一次爆炸命中大量目标造成的宽链表。</li>
 * </ul>
 */
public final class TriggerListener implements Listener {
    private static final NamespacedKey LAUNCH_OWNER = new NamespacedKey("silverenchantments", "launch_owner_v1");
    private static final NamespacedKey LAUNCH_WEAPON = new NamespacedKey("silverenchantments", "launch_weapon_v1");
    private static final int MAX_WEAPON_SNAPSHOT = 64 * 1024;

    private final java.util.function.Function<UUID, Player> onlinePlayer;

    public TriggerListener() {
        this(Bukkit::getPlayer);
    }

    // Enables isolated scheduler verification without logging an account into a server.
    TriggerListener(java.util.function.Function<UUID, Player> onlinePlayer) {
        this.onlinePlayer = java.util.Objects.requireNonNull(onlinePlayer);
    }



    private static final int LANDING_QUEUE_CAP = 64;
    private static final int LANDING_TICK_LIMIT = 16;
    private final java.util.LinkedHashMap<UUID, LandingMove> landingMoves = new java.util.LinkedHashMap<>();
    private final Map<UUID, LandingTrack> landingTracks = new java.util.HashMap<>();
    private com.silverenchant.enchant.EnchantSnapshot landingSnapshot;
    private boolean landingEnabled;
    private record LandingMove(Player player, org.bukkit.event.player.PlayerMoveEvent event, ItemStack boots) {}
    private record LandingTrack(LandingSequence sequence, ItemStack boots) {}

    public void resetLanding() {
        landingMoves.clear();
        landingTracks.clear();
        landingSnapshot = null;
        landingEnabled = false;
    }

    private void forgetLanding(UUID id) {
        landingMoves.remove(id);
        landingTracks.remove(id);
    }

    private boolean landingConfigured(SilverEnchantments plugin) {
        var snapshot = plugin.enchants().snapshot();
        if (landingSnapshot != snapshot) {
            resetLanding();
            landingSnapshot = snapshot;
            landingEnabled = snapshot.all().stream().anyMatch(d -> d.enabled() && d.hasTrigger(Trigger.LANDING));
        }
        return landingEnabled;
    }

    private static boolean landingEligible(SilverEnchantments plugin, Player player) {
        return player.isOnline() && player.isValid() && !player.isDead()
                && player.getGameMode() != org.bukkit.GameMode.SPECTATOR && !player.isInsideVehicle()
                && !player.isGliding() && !player.isSwimming() && !player.isInWater() && !player.isFlying()
                && !player.isClimbing() && !player.isRiptiding() && plugin.config().allowsEffects(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLandingMove(org.bukkit.event.player.PlayerMoveEvent event) {
        var plugin = SilverEnchantments.get();
        if (plugin == null || !plugin.isEnabled() || !landingConfigured(plugin)) return;
        var player = event.getPlayer();
        var id = player.getUniqueId();
        if (event.isCancelled() || event instanceof org.bukkit.event.player.PlayerTeleportEvent
                || event.getTo() == null || event.getFrom().getWorld() != event.getTo().getWorld()) {
            forgetLanding(id);
            return;
        }
        var from = event.getFrom();
        var to = event.getTo();
        if (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ()) return;
        var boots = player.getInventory().getBoots();
        if (!equippedTrigger(plugin, boots, Trigger.LANDING) || !landingEligible(plugin, player)
                || (landingMoves.size() >= LANDING_QUEUE_CAP && !landingMoves.containsKey(id))) {
            forgetLanding(id);
            return;
        }
        landingMoves.put(id, new LandingMove(player, event, boots.clone()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLandingTick(com.destroystokyo.paper.event.server.ServerTickEndEvent tick) {
        if (landingMoves.isEmpty()) return;
        var plugin = SilverEnchantments.get();
        if (plugin == null || !plugin.isEnabled()) { resetLanding(); return; }
        if (!landingConfigured(plugin)) return;
        var initialSnapshot = landingSnapshot;
        for (int i = 0; i < LANDING_TICK_LIMIT && !landingMoves.isEmpty(); i++) {
            var it = landingMoves.entrySet().iterator();
            var e = it.next();
            var id = e.getKey();
            var move = e.getValue();
            it.remove();
            var player = move.player();
            var expected = move.event().getTo();
            var actual = player.getLocation();
            var boots = player.getInventory().getBoots();
            if (move.event().isCancelled() || expected == null || actual.getWorld() == null
                    || actual.getWorld() != expected.getWorld() || !(actual.distanceSquared(expected) <= 0.0025)
                    || !move.boots().equals(boots) || !landingEligible(plugin, player)) {
                landingTracks.remove(id);
                continue;
            }
            var contact = LandingSurface.feet(actual.getWorld(), player.getBoundingBox());
            var prior = landingTracks.get(id);
            var sequence = prior != null && prior.boots().equals(boots) ? prior.sequence() : new LandingSequence();
            boolean landed = sequence.observe(actual.getWorld().getUID(), tick.getTickNumber(), actual.getY(), contact);
            if (contact == LandingSurface.Contact.AIRBORNE) landingTracks.put(id, new LandingTrack(sequence, move.boots()));
            else landingTracks.remove(id);
            if (landed) dispatchStandalone(Trigger.LANDING, player, boots, null);
            if (plugin.enchants().snapshot() != initialSnapshot) { resetLanding(); return; }
        }
        // Do not turn dropped observations into a later landing.
        landingMoves.keySet().forEach(landingTracks::remove);
        landingMoves.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLandingTeleport(org.bukkit.event.player.PlayerTeleportEvent event) {
        forgetLanding(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLandingDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
        forgetLanding(event.getEntity().getUniqueId());
        forgetCombat(event.getEntity().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLandingRespawn(org.bukkit.event.player.PlayerRespawnEvent event) {
        forgetLanding(event.getPlayer().getUniqueId());
        forgetCombat(event.getPlayer().getUniqueId());
    }


    private static final int COMBAT_OBSERVATIONS_PER_TICK = 64;
    private static final int COMBAT_EXITS_PER_TICK = 16;
    private final CombatWindow combat = new CombatWindow(512, 100);
    private final java.util.ArrayDeque<CombatHit> combatHits = new java.util.ArrayDeque<>();
    private com.silverenchant.enchant.EnchantSnapshot combatSnapshot;
    private boolean combatEnabled;
    private long combatTick;

    private record CombatSide(Player player, UUID id, List<Map<String, Integer>> equipment) {}
    private record CombatHit(EntityDamageByEntityEvent event, LivingEntity victim, org.bukkit.World world,
                             double health, double absorption, CombatSide attacker, CombatSide defender) {
        boolean involves(UUID id) {
            return (attacker != null && attacker.id().equals(id)) || (defender != null && defender.id().equals(id));
        }
    }

    public void resetCombat() {
        combat.clear();
        combatHits.clear();
        combatSnapshot = null;
        combatEnabled = false;
        combatTick = 0;
    }

    private void forgetCombat(UUID id) {
        combat.forget(id);
        combatHits.removeIf(hit -> hit.involves(id));
    }

    private boolean combatConfigured(SilverEnchantments plugin) {
        var snapshot = plugin.enchants().snapshot();
        if (combatSnapshot != snapshot) {
            resetCombat();
            combatSnapshot = snapshot;
            combatEnabled = snapshot.all().stream().anyMatch(d -> d.enabled()
                    && (d.hasTrigger(Trigger.COMBAT_ENTER) || d.hasTrigger(Trigger.COMBAT_EXIT)));
        }
        return combatEnabled;
    }

    private static boolean combatEligible(SilverEnchantments plugin, Player p) {
        return p.isOnline() && p.isValid() && !p.isDead()
                && p.getGameMode() != org.bukkit.GameMode.SPECTATOR && plugin.config().allowsEffects(p);
    }

    private static List<ItemStack> combatEquipment(Player p) {
        var inv = p.getInventory();
        var items = new java.util.ArrayList<ItemStack>(6);
        items.add(inv.getItemInMainHand());
        items.add(inv.getItemInOffHand());
        java.util.Collections.addAll(items, inv.getArmorContents());
        return items;
    }

    private CombatSide combatSide(SilverEnchantments plugin, LivingEntity entity, org.bukkit.World world) {
        if (!(entity instanceof Player p) || !world.equals(p.getWorld()) || !combatEligible(plugin, p)) return null;
        UUID id = p.getUniqueId();
        var gear = combatEquipment(p);
        if (!combat.tracks(id) && gear.stream().noneMatch(item -> equippedTrigger(plugin, item, Trigger.COMBAT_ENTER)
                || equippedTrigger(plugin, item, Trigger.COMBAT_EXIT))) return null;
        return new CombatSide(p, id, gear.stream().map(EnchantStorage::getEnchants).toList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCombatDamage(EntityDamageByEntityEvent event) {
        if (event.isCancelled() || ChainContext.current() != null || ChainContext.derived() != null || combatHits.size() >= COMBAT_OBSERVATIONS_PER_TICK
                || !(event.getEntity() instanceof LivingEntity victim)) return;
        boolean projectile = event.getDamager() instanceof Projectile;
        if (projectile ? event.getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.PROJECTILE
                : event.getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK
                  && event.getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) return;
        var plugin = SilverEnchantments.get();
        if (plugin == null || !plugin.isEnabled() || !combatConfigured(plugin)) return;
        var source = resolveLiving(event.getDamager());
        if (source == null || source.getUniqueId().equals(victim.getUniqueId())) return;
        var world = victim.getWorld();
        var attacker = combatSide(plugin, source, world);
        var defender = combatSide(plugin, victim, world);
        if (attacker == null && defender == null) return;
        combatHits.addLast(new CombatHit(event, victim, world, victim.getHealth(), victim.getAbsorptionAmount(),
                attacker, defender));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCombatTick(com.destroystokyo.paper.event.server.ServerTickEndEvent ignored) {
        if (combatHits.isEmpty() && combat.isEmpty()) return;
        var plugin = SilverEnchantments.get();
        if (plugin == null || !plugin.isEnabled()) { resetCombat(); return; }
        if (!combatConfigured(plugin)) return;
        var snapshot = combatSnapshot;
        ++combatTick;
        // Only emit upon corroborating vanilla settlement. An ambiguous/overwritten hit is skipped.
        int pending = combatHits.size();
        for (int i = 0; i < pending && !combatHits.isEmpty(); i++) {
            var hit = combatHits.removeFirst();
            var v = hit.victim();
            if (hit.event().isCancelled() || !hit.world().equals(v.getWorld())
                    || v.getLastDamageCause() != hit.event()
                    || !(v.getHealth() < hit.health() || v.getAbsorptionAmount() < hit.absorption())) continue;
            enterCombat(plugin, snapshot, hit.attacker(), hit.world());
            enterCombat(plugin, snapshot, hit.defender(), hit.world());
            if (snapshot != combatSnapshot || snapshot != plugin.enchants().snapshot()) { resetCombat(); return; }
        }
        for (var exit : combat.drainExpired(combatTick, COMBAT_EXITS_PER_TICK)) {
            var p = onlinePlayer.apply(exit.player());
            if (p != null && p.getWorld().getUID().equals(exit.world()) && combatEligible(plugin, p)) {
                dispatchCombat(plugin, snapshot, Trigger.COMBAT_EXIT, p, p.getWorld(), null);
                if (snapshot != combatSnapshot || snapshot != plugin.enchants().snapshot()) { resetCombat(); return; }
            }
        }
    }

    private void enterCombat(SilverEnchantments plugin, com.silverenchant.enchant.EnchantSnapshot snapshot,
                             CombatSide side, org.bukkit.World world) {
        if (side == null || snapshot != combatSnapshot || snapshot != plugin.enchants().snapshot()) return;
        var p = onlinePlayer.apply(side.id());
        if (p != side.player() || !world.equals(p.getWorld()) || !combatEligible(plugin, p)) return;
        if (combat.hit(side.id(), world.getUID(), combatTick) == CombatWindow.Hit.ENTER) {
            dispatchCombat(plugin, snapshot, Trigger.COMBAT_ENTER, p, world, side.equipment());
        }
    }

    private void dispatchCombat(SilverEnchantments plugin, com.silverenchant.enchant.EnchantSnapshot snapshot,
                                Trigger trigger, Player p, org.bukkit.World world, List<Map<String, Integer>> captured) {
        var chain = chainFor(plugin, trigger.id());
        if (chain == null) return;
        var gear = combatEquipment(p);
        for (int i = 0; i < gear.size(); ++i) {
            if (snapshot != combatSnapshot || snapshot != plugin.enchants().snapshot()
                    || !world.equals(p.getWorld()) || !combatEligible(plugin, p)) return;
            var item = gear.get(i);
            if ((captured == null || (i < captured.size() && captured.get(i).equals(EnchantStorage.getEnchants(item))))
                    && equippedTrigger(plugin, item, trigger)) dispatch(plugin, chain, trigger, p, item, null, p, null);
        }
    }

    private PeriodicOwners periodicOwners;
    private org.bukkit.scheduler.BukkitTask periodicTask;

    public void refreshPeriodic(SilverEnchantments plugin) {
        stopPeriodic();
        var snapshot = plugin.enchants().snapshot();
        if (snapshot.all().stream().noneMatch(d -> d.enabled() && d.hasTrigger(Trigger.PERIODIC))) return;
        var owners = new PeriodicOwners();
        periodicOwners = owners;
        plugin.getServer().getOnlinePlayers().forEach(p -> owners.add(p.getUniqueId()));
        periodicTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () ->
            owners.pulse(id -> {
                if (periodicOwners != owners || snapshot != plugin.enchants().snapshot()) return;
                var player = onlinePlayer.apply(id);
                if (player == null || !player.isOnline()) { owners.remove(id); return; }
                if (player.isDead() || !player.isValid() || player.getGameMode() == org.bukkit.GameMode.SPECTATOR
                        || !plugin.config().allowsEffects(player)) return;
                var chain = chainFor(plugin, Trigger.PERIODIC.id());
                if (chain == null) return;
                var inventory = player.getInventory();
                var equipment = new java.util.ArrayList<ItemStack>();
                equipment.add(inventory.getItemInMainHand());
                equipment.add(inventory.getItemInOffHand());
                java.util.Collections.addAll(equipment, inventory.getArmorContents());
                for (var item : equipment) {
                    if (periodicOwners != owners || snapshot != plugin.enchants().snapshot()
                            || !player.isOnline() || player.isDead()) return;
                    dispatch(plugin, chain, Trigger.PERIODIC, player, item, null, player, null);
                }
            }), 1L, 1L);
    }

    public void stopPeriodic() {
        if (periodicTask != null) periodicTask.cancel();
        periodicTask = null;
        periodicOwners = null;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPeriodicJoin(org.bukkit.event.player.PlayerJoinEvent event) {
        if (periodicOwners != null) periodicOwners.add(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPeriodicQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        forgetLanding(event.getPlayer().getUniqueId());
        forgetCombat(event.getPlayer().getUniqueId());
        if (periodicOwners != null) periodicOwners.remove(event.getPlayer().getUniqueId());
    }

    /** Opt-in, post-settlement signal for nonlethal damage crossing 25% max health. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLowHealth(org.bukkit.event.entity.EntityDamageEvent event) {
        if (event.isCancelled() || !(event.getEntity() instanceof Player player)) return;
        var plugin = SilverEnchantments.get();
        if (plugin == null || !plugin.isEnabled() || !plugin.config().allowsEffects(player)) return;
        double damage = event.getFinalDamage();
        if (!(damage > 0) || !Double.isFinite(damage)) return;
        var capacity = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        if (capacity == null) return;
        double threshold = capacity.getValue() * .25, before = player.getHealth(), projected = before - damage;
        if (!(threshold > 0 && before > threshold && projected <= threshold && projected > 0)) return;
        var snapshot = plugin.enchants().snapshot();
        var carriers = lowHealthEquipment(player);
        boolean hasTrigger = java.util.Arrays.stream(carriers)
                .flatMap(item -> EnchantStorage.getEnchants(item).keySet().stream())
                .map(snapshot::get).anyMatch(d -> d != null && d.enabled() && d.hasTrigger(Trigger.LOW_HEALTH));
        if (!hasTrigger) return;
        var chain = chainFor(plugin, "low_health");
        if (chain == null) return;
        var owner = player.getUniqueId();
        var world = player.getWorld();
        var captured = java.util.Arrays.stream(carriers).map(EnchantStorage::getEnchants).toList();
        plugin.pendingEffects().submitUnique(owner, "low_health", 1, () -> {
            if (event.isCancelled() || onlinePlayer.apply(owner) != player || !player.isOnline() || player.isDead()
                    || !player.isValid() || !world.equals(player.getWorld()) || snapshot != plugin.enchants().snapshot()) return;
            double settled = player.getHealth();
            if (!(settled > 0 && settled <= threshold)) return;
            var current = lowHealthEquipment(player);
            if (current.length != captured.size()) return;
            for (int i = 0; i < current.length; i++) {
                if (!captured.get(i).isEmpty() && captured.get(i).equals(EnchantStorage.getEnchants(current[i]))) {
                    dispatch(plugin, chain, Trigger.LOW_HEALTH, player, current[i], null, player, null);
                }
            }
        });
    }

    private static ItemStack[] lowHealthEquipment(Player player) {
        var inventory = player.getInventory();
        var armor = inventory.getArmorContents();
        var equipped = java.util.Arrays.copyOf(armor, armor.length + 1);
        equipped[armor.length] = inventory.getItemInOffHand();
        return equipped;
    }


    private static final Set<String> WARNED_EFFECTS = ConcurrentHashMap.newKeySet();
    private static final Set<String> WARNED_COOLDOWNS = ConcurrentHashMap.newKeySet();

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null) {
            return;
        }
        Diagnostics.event();
        ExecutionChain chain = chainFor(plugin, "damage");
        if (chain == null) {
            return;
        }

        Player attacker = resolveAttacker(event.getDamager());
        LivingEntity victim = event.getEntity() instanceof LivingEntity living ? living : null;

        if (attacker != null && !attacker.equals(event.getEntity())) {
            Trigger trigger = event.getDamager() instanceof Projectile ? Trigger.PROJECTILE_HIT : Trigger.MELEE_ATTACK;
            ItemStack weapon = weaponAtAttack(event.getDamager(), attacker);
            dispatch(plugin, chain, trigger, attacker, weapon, event, victim, attacker);
            if (trigger == Trigger.MELEE_ATTACK || victim != null) {
                dispatchResonances(plugin, chain, trigger, attacker, event, victim);
            }
        }

        if (event.getEntity() instanceof Player defender && !defender.equals(attacker)) {
            // 受击类触发器要能拿到「谁打的」：target: attacker 靠它工作
            LivingEntity source = resolveLiving(event.getDamager());
            dispatch(plugin, chain, Trigger.TAKE_DAMAGE, defender,
                    defender.getInventory().getItemInOffHand(), event, defender, source);
            for (ItemStack armor : defender.getInventory().getArmorContents()) {
                dispatch(plugin, chain, Trigger.TAKE_DAMAGE, defender, armor, event, defender, source);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHazardDamage(org.bukkit.event.entity.EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player defender)) return;
        Trigger trigger = switch (event.getCause()) {
            case FALL -> Trigger.FALL_DAMAGE;
            case DROWNING -> Trigger.DROWNING_DAMAGE;
            case FIRE, FIRE_TICK, LAVA, HOT_FLOOR -> Trigger.FIRE_DAMAGE;
            case POISON -> Trigger.POISON_DAMAGE;
            case WITHER -> Trigger.WITHER_DAMAGE;
            case FREEZE -> Trigger.FREEZE_DAMAGE;
            case SONIC_BOOM -> Trigger.SONIC_DAMAGE;
            case BLOCK_EXPLOSION, ENTITY_EXPLOSION -> Trigger.EXPLOSION_DAMAGE;
            default -> null;
        };
        if (trigger == null) return;
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null) return;
        Diagnostics.event();
        ExecutionChain chain = chainFor(plugin, trigger.id());
        if (chain == null) return;
        var inventory = defender.getInventory();
        ItemStack chosen = switch (trigger) {
            case FALL_DAMAGE, FREEZE_DAMAGE -> inventory.getBoots();
            case DROWNING_DAMAGE, SONIC_DAMAGE -> inventory.getHelmet();
            case FIRE_DAMAGE -> inventory.getChestplate();
            case POISON_DAMAGE -> inventory.getLeggings();
            case WITHER_DAMAGE, EXPLOSION_DAMAGE -> inventory.getChestplate();
            default -> null;
        };
        dispatch(plugin, chain, trigger, defender, chosen, event, defender, null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null) {
            return;
        }
        Diagnostics.event();
        Player killer = event.getEntity().getKiller();
        if (killer == null) {
            return;
        }
        ExecutionChain chain = chainFor(plugin, "death");
        if (chain == null) {
            return;
        }
        dispatch(plugin, chain, Trigger.KILL_ENTITY, killer, killer.getInventory().getItemInMainHand(),
                event, event.getEntity(), killer);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null) {
            return;
        }
        Diagnostics.event();
        ExecutionChain chain = chainFor(plugin, "block_break");
        if (chain == null) {
            return;
        }
        dispatch(plugin, chain, Trigger.BLOCK_BREAK, event.getPlayer(),
                event.getPlayer().getInventory().getItemInMainHand(), event, null, event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockHarvest(org.bukkit.event.block.BlockDropItemEvent event) {
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null || event.getItems().isEmpty()) return;
        Diagnostics.event();
        ExecutionChain chain = chainFor(plugin, "block_harvest");
        if (chain != null) dispatch(plugin, chain, Trigger.BLOCK_HARVEST, event.getPlayer(),
                event.getPlayer().getInventory().getItemInMainHand(), event, null, null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGlide(org.bukkit.event.entity.EntityToggleGlideEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        ItemStack chest = player.getInventory().getChestplate();
        if (chest == null || chest.getType() != org.bukkit.Material.ELYTRA) return;
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null) return;
        Trigger trigger = event.isGliding() ? Trigger.GLIDE_START : Trigger.GLIDE_END;
        ExecutionChain chain = chainFor(plugin, trigger.id());
        if (chain != null) dispatch(plugin, chain, trigger, player, chest, event, null, null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMend(org.bukkit.event.player.PlayerItemMendEvent event) {
        if (event.getRepairAmount() > 0) dispatchStandalone(Trigger.MEND, event.getPlayer(), event.getItem(), event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFoodRestore(org.bukkit.event.entity.FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getItem() == null
                || event.getFoodLevel() <= player.getFoodLevel()) return;
        dispatchStandalone(Trigger.FOOD_RESTORE, player, player.getInventory().getLeggings(), event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(org.bukkit.event.player.PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        dispatchStandalone(Trigger.CONSUME, player, player.getInventory().getHelmet(), event);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRiptide(org.bukkit.event.player.PlayerRiptideEvent event) {
        dispatchStandalone(Trigger.RIPTIDE, event.getPlayer(), event.getItem(), event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBowRelease(org.bukkit.event.entity.EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player)
                || !(event.getProjectile() instanceof Projectile)) return;
        dispatchStandalone(Trigger.BOW_RELEASE, player, event.getBow(), event);
    }

    /** Capture only completed bow releases. The snapshot lives and dies with the projectile. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void captureLaunchWeapon(org.bukkit.event.entity.EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || !supportsLaunchSnapshot(event.getProjectile())) return;
        var data = event.getProjectile().getPersistentDataContainer();
        if (data.has(LAUNCH_OWNER)) return;
        data.set(LAUNCH_OWNER, PersistentDataType.STRING, player.getUniqueId().toString());
        ItemStack bow = event.getBow();
        if (ItemUtils.isEmpty(bow) || EnchantStorage.getEnchants(bow).isEmpty()) return;
        try {
            byte[] snapshot = bow.serializeAsBytes();
            if (snapshot.length <= MAX_WEAPON_SNAPSHOT) {
                data.set(LAUNCH_WEAPON, PersistentDataType.BYTE_ARRAY, snapshot);
            }
        } catch (RuntimeException ignored) {
            // A known shot without a usable snapshot must not borrow the current hand.
        }
    }

    private static boolean supportsLaunchSnapshot(Entity entity) {
        return entity instanceof AbstractArrow || entity instanceof Firework;
    }

    private ItemStack weaponAtAttack(Entity source, Player attacker) {
        if (supportsLaunchSnapshot(source)) {
            var data = source.getPersistentDataContainer();
            if (data.has(LAUNCH_OWNER)) {
                if (!attacker.getUniqueId().toString().equals(data.get(LAUNCH_OWNER, PersistentDataType.STRING))) {
                    return null;
                }
                byte[] snapshot = data.get(LAUNCH_WEAPON, PersistentDataType.BYTE_ARRAY);
                if (snapshot == null || snapshot.length == 0 || snapshot.length > MAX_WEAPON_SNAPSHOT) return null;
                try {
                    return ItemStack.deserializeBytes(snapshot);
                } catch (RuntimeException ignored) {
                    return null;
                }
            }
        }
        // Non-bow sources and arrows already in flight when this feature is installed keep legacy behavior.
        return attacker.getInventory().getItemInMainHand();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onShear(org.bukkit.event.player.PlayerShearEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity animal) || ItemUtils.isEmpty(event.getItem())) return;
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null) return;
        ExecutionChain chain = chainFor(plugin, "shear");
        if (chain != null) dispatch(plugin, chain, Trigger.SHEAR, event.getPlayer(), event.getItem(), event, animal, null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwapShieldIn(org.bukkit.event.player.PlayerSwapHandItemsEvent event) {
        if (event.isCancelled()) return;
        var player = event.getPlayer();
        var main = event.getMainHandItem();
        var off = event.getOffHandItem();
        if (!java.util.Objects.equals(main, off)) {
            var plugin = SilverEnchantments.get();
            if (plugin != null && plugin.config().allowsEffects(player)
                    && (equippedTrigger(plugin, main, Trigger.SWAP_HAND) || equippedTrigger(plugin, off, Trigger.SWAP_HAND))) {
                var chain = chainFor(plugin, Trigger.SWAP_HAND.id());
                if (chain != null) {
                    dispatch(plugin, chain, Trigger.SWAP_HAND, player, main, null, player, null);
                    dispatch(plugin, chain, Trigger.SWAP_HAND, player, off, null, player, null);
                }
            }
        }
        ItemStack shield = event.getOffHandItem();
        if (shield == null || shield.getType() != org.bukkit.Material.SHIELD
                || (event.getMainHandItem() != null
                    && event.getMainHandItem().getType() == org.bukkit.Material.SHIELD)) return;
        dispatchStandalone(Trigger.SWAP_SHIELD_IN, event.getPlayer(), shield, event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    @SuppressWarnings("removal")
    public void onShieldBlock(org.bukkit.event.entity.EntityDamageEvent event) {
        if (event.isCancelled() || !(event.getEntity() instanceof Player player)) return;
        var modifier = org.bukkit.event.entity.EntityDamageEvent.DamageModifier.BLOCKING;
        if (!event.isApplicable(modifier)) return;
        double absorbed = event.getDamage(modifier);
        if (!(absorbed < 0) || !Double.isFinite(absorbed)) return;
        var active = player.getActiveItem();
        if (active == null || active.getType() != org.bukkit.Material.SHIELD) return;
        var plugin = SilverEnchantments.get();
        if (plugin != null && equippedTrigger(plugin, active, Trigger.SHIELD_BLOCK)) {
            dispatchStandalone(Trigger.SHIELD_BLOCK, player, active, null);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotemRevive(org.bukkit.event.entity.EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getHand() == null) return;
        ItemStack held = player.getInventory().getItem(event.getHand());
        if (held == null || held.getType() != org.bukkit.Material.TOTEM_OF_UNDYING) return;
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null) return;
        if (event.isCancelled()) return;
        plugin.pendingEffects().cancelKey(player.getUniqueId(), com.silverenchant.effect.impl.RewindDamageEffect.PENDING_KEY);
        ExecutionChain chain = chainFor(plugin, "totem_revive");
        if (chain == null) return;
        var inventory = player.getInventory();
        dispatch(plugin, chain, Trigger.TOTEM_REVIVE, player, inventory.getBoots(), event, null, null);
        dispatch(plugin, chain, Trigger.TOTEM_REVIVE, player, inventory.getChestplate(), event, null, null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldEntry(org.bukkit.event.player.PlayerChangedWorldEvent event) {
        forgetLanding(event.getPlayer().getUniqueId());
        forgetCombat(event.getPlayer().getUniqueId());
        var player = event.getPlayer();
        dispatchStandalone(Trigger.WORLD_ENTRY, player, player.getInventory().getBoots(), event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwimStart(org.bukkit.event.entity.EntityToggleSwimEvent event) {
        if (!event.isSwimming() || !(event.getEntity() instanceof Player player)) return;
        dispatchStandalone(Trigger.SWIM_START, player, player.getInventory().getHelmet(), event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(org.bukkit.event.block.BlockPlaceEvent event) {
        if (!event.canBuild()) return;
        var player = event.getPlayer();
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null) return;
        ExecutionChain chain = chainFor(plugin, "block_place");
        if (chain == null) return;
        dispatch(plugin, chain, Trigger.BLOCK_PLACE, player, player.getInventory().getBoots(), event, null, null);
        dispatch(plugin, chain, Trigger.BLOCK_PLACE, player, player.getInventory().getChestplate(), event, null, null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onNaturalHeal(org.bukkit.event.entity.EntityRegainHealthEvent event) {
        if (event.getRegainReason() != org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.SATIATED
                || !(event.getEntity() instanceof Player player) || event.getAmount() <= 0) return;
        dispatchStandalone(Trigger.NATURAL_HEAL, player, player.getInventory().getChestplate(), event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSprintExhaustion(org.bukkit.event.entity.EntityExhaustionEvent event) {
        if (event.getExhaustionReason() != org.bukkit.event.entity.EntityExhaustionEvent.ExhaustionReason.SPRINT
                || !(event.getEntity() instanceof Player player) || event.getExhaustion() <= 0) return;
        var boots = player.getInventory().getBoots();
        if (ItemUtils.isEmpty(boots) || EnchantStorage.getEnchants(boots).isEmpty()) return;
        dispatchStandalone(Trigger.SPRINT_EXHAUST, player, boots, event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWaterFill(org.bukkit.event.player.PlayerBucketFillEvent event) {
        if (event.getItemStack() == null || event.getItemStack().getType() != org.bukkit.Material.WATER_BUCKET) return;
        var player = event.getPlayer();
        dispatchStandalone(Trigger.WATER_FILL, player, player.getInventory().getHelmet(), event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBerryPick(org.bukkit.event.player.PlayerHarvestBlockEvent event) {
        if (event.getItemsHarvested().isEmpty()) return;
        var player = event.getPlayer();
        dispatchStandalone(Trigger.BERRY_PICK, player, player.getInventory().getChestplate(), event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShieldDisable(io.papermc.paper.event.player.PlayerShieldDisableEvent event) {
        var player = event.getPlayer();
        var active = player.getActiveItem();
        if (active != null && active.getType() == org.bukkit.Material.SHIELD) {
            dispatchStandalone(Trigger.SHIELD_DISABLE, player, active, event);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPearlArrival(org.bukkit.event.player.PlayerTeleportEvent event) {
        var destination = event.getTo();
        if (event.getCause() != org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                || destination == null || !java.util.Objects.equals(event.getFrom().getWorld(), destination.getWorld())) return;
        var player = event.getPlayer();
        dispatchStandalone(Trigger.PEARL_ARRIVAL, player, player.getInventory().getLeggings(), event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBedRest(org.bukkit.event.player.PlayerBedEnterEvent event) {
        if (event.getBedEnterResult() != org.bukkit.event.player.PlayerBedEnterEvent.BedEnterResult.OK) return;
        var player = event.getPlayer();
        dispatchStandalone(Trigger.BED_REST, player, player.getInventory().getBoots(), event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onShieldBreak(org.bukkit.event.player.PlayerItemBreakEvent event) {
        var broken = event.getBrokenItem();
        if (broken != null && broken.getType() == org.bukkit.Material.SHIELD) {
            dispatchStandalone(Trigger.SHIELD_BREAK, event.getPlayer(), broken, event);
        }
    }

    private static boolean equippedTrigger(SilverEnchantments plugin, ItemStack item, Trigger trigger) {
        if (ItemUtils.isEmpty(item)) return false;
        var snapshot = plugin.enchants().snapshot();
        return EnchantStorage.getEnchants(item).keySet().stream().map(snapshot::get)
                .anyMatch(d -> d != null && d.enabled() && d.hasTrigger(trigger));
    }

    private void dispatchStandalone(Trigger trigger, Player player, ItemStack carrier, Event event) {
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null || ItemUtils.isEmpty(carrier)) return;
        Diagnostics.event();
        ExecutionChain chain = chainFor(plugin, trigger.id());
        if (chain != null) dispatch(plugin, chain, trigger, player, carrier, event, null, null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFish(org.bukkit.event.player.PlayerFishEvent event) {
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null || event.getHook() == null) return;
        var data = event.getHook().getPersistentDataContainer();
        var key = new org.bukkit.NamespacedKey(plugin, "fishing_cast");
        var string = org.bukkit.persistence.PersistentDataType.STRING;
        var inventory = event.getPlayer().getInventory();
        if (event.getState() == org.bukkit.event.player.PlayerFishEvent.State.FISHING) {
            var hand = event.getHand();
            if (hand != org.bukkit.inventory.EquipmentSlot.HAND && hand != org.bukkit.inventory.EquipmentSlot.OFF_HAND) return;
            ItemStack rod = hand == org.bukkit.inventory.EquipmentSlot.HAND
                    ? inventory.getItemInMainHand() : inventory.getItemInOffHand();
            if (rod.getType() != org.bukkit.Material.FISHING_ROD) return;
            var enchantments = EnchantStorage.getEnchants(rod);
            if (enchantments.isEmpty()) return;
            data.set(key, string, event.getPlayer().getUniqueId() + "|" + hand.name() + "|" + new java.util.TreeMap<>(enchantments));
            return;
        }
        if (event.getState() != org.bukkit.event.player.PlayerFishEvent.State.CAUGHT_FISH) return;
        String cast = data.get(key, string);
        if (cast == null) return;
        String prefix = event.getPlayer().getUniqueId() + "|";
        if (!cast.startsWith(prefix)) return;
        data.remove(key);
        if (!(event.getCaught() instanceof org.bukkit.entity.Item)) return;
        String main = prefix + "HAND|";
        String off = prefix + "OFF_HAND|";
        String selected = cast.startsWith(main) ? main : cast.startsWith(off) ? off : null;
        if (selected == null) return;
        ItemStack rod = selected.equals(main) ? inventory.getItemInMainHand() : inventory.getItemInOffHand();
        if (rod.getType() != org.bukkit.Material.FISHING_ROD
                || !cast.equals(selected + new java.util.TreeMap<>(EnchantStorage.getEnchants(rod)))) return;
        Diagnostics.event();
        ExecutionChain chain = chainFor(plugin, "fish_catch");
        if (chain != null) dispatch(plugin, chain, Trigger.FISH_CATCH, event.getPlayer(), rod, event, null, null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null) {
            return;
        }
        Diagnostics.event();
        ExecutionChain chain = chainFor(plugin, "item_damage");
        if (chain == null) {
            return;
        }
        dispatch(plugin, chain, Trigger.ITEM_DAMAGE, event.getPlayer(), event.getItem(), event, null,
                event.getPlayer());
    }

    /**
     * 解析本次事件所属的链。
     *
     * @return 原始事件返回新建的根链；衍生事件返回其父链；衍生触发被配置关闭时返回 {@code null}
     */
    private ExecutionChain chainFor(SilverEnchantments plugin, String where) {
        ExecutionChain derived = ChainContext.derived();
        if (derived == null) {
            return ExecutionChain.root(plugin.config().chainMaxDepth(), plugin.config().chainEffectBudget());
        }
        if (!plugin.config().chainAllowDerivedTriggers()) {
            if (plugin.config().debug()) {
                plugin.getLogger().info("[chain " + derived.fingerprint() + "] 衍生触发已关闭，忽略 "
                        + where + "（深度 " + derived.depth() + "）");
            }
            return null;
        }
        if (plugin.config().debug()) {
            plugin.getLogger().info("[chain " + derived.fingerprint() + "] 衍生事件 " + where
                    + " 继承父链，深度 " + derived.depth() + "/" + derived.maxDepth()
                    + "，剩余预算 " + derived.remainingBudget());
        }
        return derived;
    }

    /** 把伤害来源解析成实体：直接命中就是攻击者，弹射物取发射者。 */
    private LivingEntity resolveLiving(Entity damager) {
        if (damager instanceof LivingEntity living) {
            return living;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof LivingEntity shooter) {
            return shooter;
        }
        return null;
    }

    private Player resolveAttacker(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player) {
            return player;
        }
        return null;
    }

    /** Resonances use current equipment and the originating event's chain budget. */
    private void dispatchResonances(SilverEnchantments plugin, ExecutionChain chain, Trigger trigger, Player player,
                                    Event event, LivingEntity victim) {
        if (!plugin.config().allowsEffects(player)) return;
        var snapshot = plugin.enchants().snapshot();
        var definitions = snapshot.resonances(trigger);
        if (definitions.isEmpty()) return;
        var inventory = player.getInventory();
        java.util.List<ItemStack> equipped = new java.util.ArrayList<>();
        equipped.add(inventory.getItemInMainHand());
        equipped.add(inventory.getItemInOffHand());
        java.util.Collections.addAll(equipped, inventory.getArmorContents());
        Map<String, Integer> levels = new java.util.HashMap<>();
        for (ItemStack item : equipped) {
            for (var entry : EnchantStorage.getEnchants(item).entrySet())
                levels.merge(entry.getKey(), entry.getValue(), Math::max);
        }
        for (EnchantDefinition definition : definitions) {
            if (!plugin.allowsEnchant(player, definition.id()) || !definition.optionalExtensionsAvailable()) continue;
            var resonance = definition.resonance();
            boolean matched = resonance.requirements().stream().allMatch(requirement -> {
                EnchantDefinition required = snapshot.get(requirement.id());
                return required != null && required.enabled() && plugin.allowsEnchant(player, required.id())
                        && levels.getOrDefault(required.id(), 0) >= requirement.level();
            });
            if (!matched || !chain.claimOnce(event, "resonance:" + definition.id() + ":" + player.getUniqueId())) continue;
            ExecutionChain node = chain.enter("resonance:" + definition.id() + "@" + trigger.id());
            if (node == null) { Diagnostics.chainBlocked(); continue; }
            EffectContext context = new EffectContext(plugin, player, victim, inventory.getItemInMainHand(),
                    definition, 1, trigger, event, node, player);
            EnchantTriggerEvent apiEvent = new EnchantTriggerEvent(context);
            Bukkit.getPluginManager().callEvent(apiEvent);
            if (apiEvent.isCancelled()) continue;
            if (!node.consume()) { Diagnostics.budgetExhausted(); continue; }
            var effect = resonance.effect();
            EnchantEffect implementation = EffectRegistry.get(effect.id());
            if (implementation == null) continue;
            long started = Diagnostics.start();
            boolean failed = false;
            try {
                ChainContext.run(node, () -> implementation.execute(context, new Args(effect.args(), context)));
            } catch (RuntimeException exception) {
                failed = true;
                plugin.getLogger().warning("共鸣 " + definition.id() + " 执行失败: " + exception.getMessage());
            }
            Diagnostics.effect(effect.id(), started, failed);
        }
    }

    public boolean emitOwned(String id, Object token, Player player) {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("External triggers require the server thread");
        var plugin = SilverEnchantments.get();
        if (plugin == null || !plugin.isEnabled() || player == null || !player.isOnline() || player.isDead()
                || !com.silverenchant.api.OwnedExtensions.isCurrentTrigger(id, token)) return false;
        var item = player.getInventory().getItemInMainHand();
        if (ItemUtils.isEmpty(item) || !plugin.config().allowsEffects(player)) return false;
        var chain = ChainContext.current();
        if (chain != null && !plugin.config().chainAllowDerivedTriggers()) return false;
        if (chain == null) chain = chainFor(plugin, id);
        if (chain == null) return false;
        Diagnostics.event();
        dispatch(plugin, chain, null, id, token, player, item, null, null, null);
        return true;
    }

    private void dispatch(SilverEnchantments plugin, ExecutionChain chain, Trigger trigger, Player player,
                          ItemStack item, Event event, LivingEntity victim, LivingEntity attacker) {
        dispatch(plugin, chain, trigger, trigger.id(), null, player, item, event, victim, attacker);
    }

    private void dispatch(SilverEnchantments plugin, ExecutionChain chain, Trigger trigger, String triggerId,
                          Object token, Player player, ItemStack item, Event event, LivingEntity victim, LivingEntity attacker) {
        if (ItemUtils.isEmpty(item) || !plugin.config().allowsEffects(player)) {
            return;
        }

        Map<String, Integer> enchants = EnchantStorage.getEnchants(item);
        if (enchants.isEmpty()) {
            return;
        }

        Diagnostics.trigger(triggerId);
        boolean debug = plugin.config().debug();
        for (Map.Entry<String, Integer> entry : enchants.entrySet()) {
            if (trigger == null && !com.silverenchant.api.OwnedExtensions.isCurrentTrigger(triggerId, token)) return;
            EnchantDefinition definition = plugin.enchants().get(entry.getKey());
            if (definition == null || !definition.enabled()
                    || !(trigger == null ? definition.hasExternalTrigger(triggerId) : definition.hasTrigger(trigger))
                    || !plugin.allowsEnchant(player, definition.id()) || !definition.optionalExtensionsAvailable()) {
                continue;
            }

            // 祖先路径里已经有这个节点 = 成环，直接跳过（A→B→A 的第二次 A）
            ExecutionChain node = chain.enter(definition.id() + "@" + triggerId);
            if (node == null) {
                Diagnostics.chainBlocked();
                if (debug) {
                    plugin.getLogger().info("[chain " + chain.fingerprint() + "] 跳过成环节点 "
                            + definition.id() + "@" + triggerId);
                }
                continue;
            }

            long since = Diagnostics.start();
            EffectContext context = new EffectContext(plugin, player, victim, item, definition,
                    entry.getValue(), trigger, triggerId, event, node, attacker, Map.of());
            boolean allowed = trigger == null
                    ? ChainContext.call(node, () -> ConditionRegistry.testAll(definition.conditions(), context))
                    : ConditionRegistry.testAll(definition.conditions(), context);
            if (!allowed) continue;

            EnchantTriggerEvent apiEvent = new EnchantTriggerEvent(context);
            if (trigger == null) ChainContext.run(node, () -> Bukkit.getPluginManager().callEvent(apiEvent));
            else Bukkit.getPluginManager().callEvent(apiEvent);
            if (apiEvent.isCancelled() || (trigger == null
                    && !com.silverenchant.api.OwnedExtensions.isCurrentTrigger(triggerId, token))) {
                continue;
            }

            boolean proceed = ChainContext.call(node,
                    () -> execute(plugin, context, definition, trigger, node, debug, 0, false));
            Diagnostics.enchant(definition.id(), since, false);
            if (!proceed) {
                return;
            }
        }
    }

    /**
     * 把 {@code cooldown}（秒）换算成 tick。
     *
     * <p>表达式按当前等级求值；求值失败按「没有冷却」处理并只警告一次，
     * 避免一条坏配置把已经写好的效果永久拦下。</p>
     */
    private long cooldownTicks(EffectContext context, EffectConfig effect, String key) {
        try {
            double seconds = context.evaluate(effect.cooldown());
            if (!Double.isFinite(seconds) || seconds <= 0) {
                return 0;
            }
            return context.plugin().states().ticks(seconds);
        } catch (RuntimeException exception) {
            if (WARNED_COOLDOWNS.add(context.enchant().id() + "/" + key)) {
                context.warn("冷却表达式 '" + effect.cooldown() + "' 无法求值: "
                        + exception.getMessage() + "，本次按无冷却处理");
            }
            return 0;
        }
    }

    /**
     * 执行某个附魔在当前触发器上的全部效果。
     *
     * @return {@code false} 表示整条链的预算已耗尽，调用方应停止继续派发
     */
    private boolean execute(SilverEnchantments plugin, EffectContext context, EnchantDefinition definition,
                            Trigger trigger, ExecutionChain node, boolean debug, int start, boolean resumed) {
        List<EffectConfig> effects = definition.effects();
        long revision = com.silverenchant.api.OwnedExtensions.revision();
        for (int index = start; index < effects.size(); index++) {
            if (trigger == null && (revision != com.silverenchant.api.OwnedExtensions.revision()
                    || !com.silverenchant.api.OwnedExtensions.hasTrigger(context.triggerId()))) return true;
            EffectConfig effect = effects.get(index);
            if (!(trigger == null ? effect.runsOnExternal(context.triggerId()) : effect.runsOn(trigger))) {
                continue;
            }
            // 条件先过、冷却后扣：条件失败（例如 chance 没中）不该白吃一次冷却
            if (effect.delayTicks() > 0 && !(resumed && index == start)) {
                if (node.remainingBudget() <= 0) {
                    Diagnostics.budgetExhausted();
                    return false;
                }
                try {
                    schedule(plugin, context, definition, trigger, node, debug, index, effect.delayTicks());
                } catch (RuntimeException exception) {
                    context.warn("延迟附魔排程失败： " + exception.getMessage());
                }
                return true;
            }
            if (!ConditionRegistry.testAll(effect.conditions(), context)) {
                continue;
            }
            EnchantEffect implementation = EffectRegistry.get(effect.id());
            if (implementation == null) {
                if (WARNED_EFFECTS.add(effect.id())) {
                    plugin.getLogger().warning("未知效果: " + effect.id() + "（附魔 " + definition.id() + "）");
                }
                continue;
            }

            if (!node.consume()) {
                Diagnostics.budgetExhausted();
                plugin.getLogger().warning("触发链预算耗尽，跳过剩余效果（附魔 " + definition.id()
                        + "，链 " + node.fingerprint() + "）；请检查是否存在异常联动");
                return false;
            }

            // 冷却放在条件与预算之后扣：条件没过、预算已耗尽都不该白吃一次冷却
            if (effect.hasCooldown()) {
                String key = "cd:" + index + ":" + effect.id();
                long ticks = cooldownTicks(context, effect, key);
                if (ticks > 0 && !context.cooldown(effect.cooldownScope(), key, ticks)) {
                    if (debug) {
                        plugin.getLogger().info("[chain " + node.fingerprint() + "] 效果 "
                                + effect.id() + " 冷却中（剩余 " + context.cooldownRemaining(
                                effect.cooldownScope(), key) + " tick），跳过");
                    }
                    continue;
                }
            }

            long since = Diagnostics.start();
            boolean failed = false;
            try {
                implementation.execute(context, new Args(effect.args(), context));
            } catch (RuntimeException exception) {
                failed = true;
                plugin.getLogger().warning("执行效果 " + effect.id() + " 失败（附魔 "
                        + definition.id() + "）: " + exception.getMessage());
                if (debug) {
                    exception.printStackTrace();
                }
                // 单个效果异常不影响同链的其他附魔与效果
            }
            Diagnostics.effect(effect.id(), since, failed);
        }
        return true;
    }
    private static boolean isItemScope(java.util.Map<String, Object> args) {
        Object scope = args.get("scope");
        return scope != null && Scope.parse(scope.toString()) == Scope.ITEM;
    }

    private void schedule(SilverEnchantments plugin, EffectContext context, EnchantDefinition definition,
                          Trigger trigger, ExecutionChain node, boolean debug, int index, int ticks) {
        UUID owner = context.player().getUniqueId();
        UUID world = context.player().getWorld().getUID();
        UUID victim = context.victim() == null ? null : context.victim().getUniqueId();
        UUID attacker = context.attacker() == null ? null : context.attacker().getUniqueId();
        int level = context.level();
        ItemStack item = context.item();
        if (item != null && definition.effects().stream().skip(index).filter(effect -> trigger == null ? effect.runsOnExternal(context.triggerId()) : effect.runsOn(trigger))
                .anyMatch(effect -> (effect.hasCooldown() && effect.cooldownScope() == Scope.ITEM)
                        || isItemScope(effect.args())
                        || effect.conditions().stream().anyMatch(condition ->
                                condition.anyMatching(leaf -> isItemScope(leaf.args()))))) {
            plugin.states().itemId(item);
        }
        boolean external = definition.hasOptionalExtensions();
        long extensionRevision = com.silverenchant.api.OwnedExtensions.revision();
        String triggerId = context.triggerId();
        byte[] itemBytes = item == null ? null : item.serializeAsBytes();
        Map<String, Double> localSnapshot = context.localSnapshot();
        var originatingEvent = context.event();
        boolean accepted = plugin.pendingEffects().submit(owner, ticks, () -> {
            if (originatingEvent instanceof org.bukkit.event.Cancellable original && original.isCancelled()) return;
            if ((external || trigger == null) && (extensionRevision != com.silverenchant.api.OwnedExtensions.revision()
                    || !definition.optionalExtensionsAvailable())) return;
            Player player = onlinePlayer.apply(owner);
            if (player == null || !player.isOnline() || player.isDead() || !player.getWorld().getUID().equals(world)) return;
            if (!plugin.config().allowsEffects(player) || !plugin.allowsEnchant(player, definition.id())) return;
            Entity v = victim == null ? null : victim.equals(owner) ? player : Bukkit.getEntity(victim);
            Entity a = attacker == null ? null : attacker.equals(owner) ? player : Bukkit.getEntity(attacker);
            if (victim != null && (!(v instanceof LivingEntity living) || living.isDead() || !living.isValid() || !living.getWorld().getUID().equals(world))) return;
            if (attacker != null && (!(a instanceof LivingEntity living) || living.isDead() || !living.isValid() || !living.getWorld().getUID().equals(world))) return;
            ItemStack restored = itemBytes == null ? null : ItemStack.deserializeBytes(itemBytes);
            EffectContext next = new EffectContext(plugin, player, (LivingEntity) v, restored,
                    definition, level, trigger, triggerId, null, node, (LivingEntity) a, localSnapshot);
            ChainContext.run(node, () -> execute(plugin, next, definition, trigger, node, debug, index, true));
        });
        if (!accepted) context.warn("delayed effect exceeds the configured delay or queue limits; sequence cancelled");
    }

}
