package com.silverenchant.state;

import com.silverenchant.SilverEnchantments;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.util.ItemUtils;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 把 {@link StateStore} 接到 Minecraft 上：提供当前 tick、解析作用域对应的 UUID、负责清扫任务。
 *
 * <p>所有「拿不到键」的情况（例如 {@code scope: item} 但物品为空）都只警告一次并按放行处理：
 * 配置错误应该在加载期被 {@code /se validate} 拦下，运行时不能再因为一条坏配置把玩法悄悄锁死。</p>
 */
public final class StateService {

    /** 物品身份键。只在真正用到 {@code scope: item} 时写入，每个物品只写一次。 */
    public static final String ITEM_UID_KEY = "se_uid";

    /** 服务端固定 20 tick/秒；低 TPS 时冷却的实际秒数会变长，这与原版冷却表现一致。 */
    public static final int TICKS_PER_SECOND = 20;

    private final SilverEnchantments plugin;
    private final StateStore store;
    private final NamespacedKey uidKey;
    private final Set<String> warned = ConcurrentHashMap.newKeySet();
    private volatile int taskId = -1;

    public StateService(SilverEnchantments plugin) {
        this.plugin = plugin;
        this.store = new StateStore(plugin.config().stateMaxEntries());
        this.uidKey = new NamespacedKey(plugin, ITEM_UID_KEY);
    }

    public StateStore store() {
        return store;
    }

    public boolean enabled() {
        return plugin.config().stateEnabled();
    }

    /** 当前服务端 tick。重启后从 0 开始，因此内存状态天然失效。 */
    public long now() {
        return Bukkit.getCurrentTick();
    }

    public long ticks(double seconds) {
        if (!Double.isFinite(seconds) || seconds <= 0) {
            return 0;
        }
        double ticks = Math.ceil(seconds * TICKS_PER_SECOND);
        return ticks >= Long.MAX_VALUE ? Long.MAX_VALUE : (long) ticks;
    }

    // ------------------------------------------------------------------
    // 键
    // ------------------------------------------------------------------

    /**
     * 根据上下文与作用域生成键。
     *
     * @return {@code null} 表示该作用域缺少必要信息（没有目标 / 没有物品身份）
     */
    public StateKey keyOf(EffectContext context, Scope scope, String name) {
        if (context == null || scope == null) {
            return null;
        }
        StateKey key = key(context.player(), context.victim(), context.item(), context.enchant().id(), scope, name);
        if (key == null) {
            warnOnce(scope, name, context);
        }
        return key;
    }

    public StateKey key(Player player, LivingEntity victim, ItemStack item, String enchant, Scope scope, String name) {
        if (scope == null || enchant == null || name == null || name.isBlank()) {
            return null;
        }
        UUID owner = player == null ? null : player.getUniqueId();
        StateKey key = switch (scope) {
            case PLAYER -> owner == null ? null : StateKey.player(enchant, name, owner);
            case ITEM -> {
                UUID identity = itemId(item);
                yield identity == null ? null : StateKey.item(enchant, name, identity);
            }
            case TARGET -> {
                UUID target = victim == null ? null : victim.getUniqueId();
                yield target == null ? null : StateKey.target(enchant, name, target);
            }
            case PAIR -> {
                if (owner == null || victim == null) {
                    yield null;
                }
                yield StateKey.pair(enchant, name, owner, victim.getUniqueId());
            }
        };
        var rules = plugin.matchRules();
        return key == null || owner == null || rules == null ? key : key.inPartition(rules.statePartition(owner));
    }

    /**
     * 物品身份：写在 PDC 里的随机 UUID。
     *
     * <p>用 UUID 而不是「材质 + 附魔组合」是因为同一把剑的两件副本必须能区分；
     * 而 UUID 会被复制（创造模式复制、第三方复制插件）一起带走，所以复制品与原物品共享冷却 ——
     * 这正是「复制不能无意绕过冷却」想要的行为。</p>
     *
     * @return {@code null} 表示物品为空或无法写入元数据
     */
    public UUID itemId(ItemStack item) {
        if (ItemUtils.isEmpty(item)) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        PersistentDataContainer container = meta.getPersistentDataContainer();
        String raw = container.get(uidKey, PersistentDataType.STRING);
        UUID id = parse(raw);
        if (id != null) {
            return id;
        }
        id = UUID.randomUUID();
        container.set(uidKey, PersistentDataType.STRING, id.toString());
        try {
            item.setItemMeta(meta);
        } catch (RuntimeException exception) {
            if (warned.add("item-id")) {
                plugin.getLogger().warning("无法为物品写入身份标签，" + ITEM_UID_KEY
                        + " 作用域将每次重新生成（冷却可能失效）: " + exception.getMessage());
            }
            return null;
        }
        return id;
    }

    private static UUID parse(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 状态读写
    // ------------------------------------------------------------------

    public double value(EffectContext context, Scope scope, String name) {
        if (!enabled()) {
            return 0;
        }
        StateKey key = keyOf(context, scope, name);
        return key == null ? 0 : store.value(key, now());
    }

    public double add(EffectContext context, Scope scope, String name, double delta, double cap, long ttl) {
        if (!enabled()) {
            return 0;
        }
        StateKey key = keyOf(context, scope, name);
        if (key == null) {
            return 0;
        }
        return store.add(key, delta, cap, effectiveTtl(scope, ttl), now());
    }

    public double set(EffectContext context, Scope scope, String name, double value, long ttl) {
        if (!enabled()) {
            return 0;
        }
        StateKey key = keyOf(context, scope, name);
        if (key == null) {
            return 0;
        }
        return store.set(key, value, effectiveTtl(scope, ttl), now());
    }

    public boolean clear(EffectContext context, Scope scope, String name) {
        if (!enabled()) {
            return false;
        }
        StateKey key = keyOf(context, scope, name);
        return key != null && store.remove(key) != 0;
    }

    public boolean tryCooldown(EffectContext context, Scope scope, String name, long ticks) {
        if (!enabled() || ticks <= 0) {
            return true;
        }
        StateKey key = keyOf(context, scope, context.trigger() == com.silverenchant.effect.Trigger.WORLD_ENTRY
                ? StateStore.WORLD_ENTRY_COOLDOWN_PREFIX + name : name);
        if (key == null) {
            return true;
        }
        return store.tryCooldown(key, ticks, now());
    }

    public long remaining(EffectContext context, Scope scope, String name) {
        if (!enabled()) {
            return 0;
        }
        StateKey key = keyOf(context, scope, context.trigger() == com.silverenchant.effect.Trigger.WORLD_ENTRY
                ? StateStore.WORLD_ENTRY_COOLDOWN_PREFIX + name : name);
        return key == null ? 0 : store.remaining(key, now());
    }

    /**
     * TARGET / PAIR 跟实体绑定，实体被移除（不是死亡）时不会再有事件，
     * 因此未写 duration 时补一个默认持续时间，避免永久条目。
     */
    private long effectiveTtl(Scope scope, long ttl) {
        if (ttl > 0) {
            return ttl;
        }
        if (scope == Scope.TARGET || scope == Scope.PAIR) {
            return ticks(plugin.config().stateDefaultDuration());
        }
        return 0;
    }

    private void warnOnce(Scope scope, String name, EffectContext context) {
        String id = context.enchant().id() + "/" + scope.id() + "/" + name;
        if (!warned.add(id)) {
            return;
        }
        context.warn("状态 " + name + " 的 " + scope.id() + " 作用域拿不到归属（"
                + (scope == Scope.ITEM ? "物品为空或无法写入身份" : "缺少目标实体")
                + "），本次按不存在处理");
    }

    // ------------------------------------------------------------------
    // 生命周期
    // ------------------------------------------------------------------

    public int clearPlayerForWorldChange(UUID player) {
        return store.clearPlayerForWorldChange(player);
    }

    public int clearPlayer(UUID player) {
        return store.clearPlayer(player);
    }

    public int clearTarget(UUID target) {
        return store.clearTarget(target);
    }

    public int clearAll() {
        return store.clearAll();
    }

    public StateStore.Snapshot snapshot() {
        return store.snapshot();
    }

    /** 配置重载后：应用新容量，丢掉已经被删除的附魔留下的状态（冷却不跨重载重置）。 */
    public void reload() {
        store.setMaxEntries(plugin.config().stateMaxEntries());
        if (!enabled()) {
            store.clearAll();
            restartSweeper();
            return;
        }
        Set<String> ids = new HashSet<>();
        for (EnchantDefinition definition : plugin.enchants().all()) {
            ids.add(definition.id());
        }
        int removed = store.retainEnchants(ids);
        if (removed > 0) {
            plugin.getLogger().info("配置重载：清除 " + removed + " 条已失效附魔的状态");
        }
        restartSweeper();
    }

    public void start() {
        restartSweeper();
    }

    public void stop() {
        if (taskId != -1) {
            Bukkit.getScheduler().cancelTask(taskId);
            taskId = -1;
        }
        store.clearAll();
    }

    private void restartSweeper() {
        if (taskId != -1) {
            Bukkit.getScheduler().cancelTask(taskId);
            taskId = -1;
        }
        int interval = plugin.config().stateSweepInterval();
        taskId = Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, interval, interval).getTaskId();
    }

    private void sweep() {
        int removed = store.sweep(now());
        if (removed > 0 && plugin.config().debug()) {
            plugin.getLogger().info("清扫过期状态 " + removed + " 条，剩余 "
                    + store.stateCount() + " 条状态 / " + store.cooldownCount() + " 条冷却");
        }
    }
}
