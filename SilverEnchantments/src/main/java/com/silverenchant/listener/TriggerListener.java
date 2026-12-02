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
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantStorage;
import com.silverenchant.util.ItemUtils;
import org.bukkit.Bukkit;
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
            dispatch(plugin, chain, trigger, attacker, attacker.getInventory().getItemInMainHand(), event, victim,
                    attacker);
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

    private void dispatch(SilverEnchantments plugin, ExecutionChain chain, Trigger trigger, Player player,
                          ItemStack item, Event event, LivingEntity victim, LivingEntity attacker) {
        if (ItemUtils.isEmpty(item)) {
            return;
        }

        Map<String, Integer> enchants = EnchantStorage.getEnchants(item);
        if (enchants.isEmpty()) {
            return;
        }

        Diagnostics.trigger(trigger.id());
        boolean debug = plugin.config().debug();
        for (Map.Entry<String, Integer> entry : enchants.entrySet()) {
            EnchantDefinition definition = plugin.enchants().get(entry.getKey());
            if (definition == null || !definition.enabled() || !definition.hasTrigger(trigger)) {
                continue;
            }

            // 祖先路径里已经有这个节点 = 成环，直接跳过（A→B→A 的第二次 A）
            ExecutionChain node = chain.enter(definition.id() + "@" + trigger.id());
            if (node == null) {
                Diagnostics.chainBlocked();
                if (debug) {
                    plugin.getLogger().info("[chain " + chain.fingerprint() + "] 跳过成环节点 "
                            + definition.id() + "@" + trigger.id());
                }
                continue;
            }

            long since = Diagnostics.start();
            EffectContext context = new EffectContext(plugin, player, victim, item, definition,
                    entry.getValue(), trigger, event, node, attacker);
            if (!ConditionRegistry.testAll(definition.conditions(), context)) {
                continue;
            }

            EnchantTriggerEvent apiEvent = new EnchantTriggerEvent(context);
            Bukkit.getPluginManager().callEvent(apiEvent);
            if (apiEvent.isCancelled()) {
                continue;
            }

            boolean proceed = ChainContext.call(node,
                    () -> execute(plugin, context, definition, trigger, node, debug));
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
                            Trigger trigger, ExecutionChain node, boolean debug) {
        List<EffectConfig> effects = definition.effects();
        for (int index = 0; index < effects.size(); index++) {
            EffectConfig effect = effects.get(index);
            if (!effect.runsOn(trigger)) {
                continue;
            }
            // 条件先过、冷却后扣：条件失败（例如 chance 没中）不该白吃一次冷却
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
}
