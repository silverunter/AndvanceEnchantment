package com.silverenchant.state;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Predicate;

/**
 * 通用战斗状态 + 冷却的存储。纯内存、纯 Java（不依赖 Bukkit），可在离线测试中直接驱动。
 *
 * <p>设计约束：</p>
 * <ul>
 *   <li><b>时间只用 tick</b>：所有过期都按调用方传入的单调 tick 判定，服务端重启后自然清空。
 *       状态不写 PDC、不写盘，这是 R4 的默认策略。</li>
 *   <li><b>容量有硬上限</b>：状态与冷却各自最多 {@code maxEntries} 条，满了拒绝新键并计数，
 *       不做随机淘汰（淘汰会让同一份配置的行为不可预测）。</li>
 *   <li><b>过期即视为不存在</b>：读到过期条目直接返回 0 并顺手删掉，不依赖清扫任务。</li>
 *   <li><b>读不加锁</b>：写入走 {@link ConcurrentHashMap#compute}，同一键的读改写原子完成；
 *       不同键之间互不影响，因此不需要全局锁。</li>
 * </ul>
 *
 * <p>{@code duration <= 0} 表示永不过期。对 TARGET / PAIR 这两种跟实体绑定的作用域，
 * 调用方（{@link StateService}）会补上默认持续时间，避免实体消失后留下永久条目。</p>
 */
public final class StateStore {
    static final String WORLD_ENTRY_COOLDOWN_PREFIX = "world-entry:";

    /** 一条状态：数值 + 过期 tick（0 = 永不过期）。不可变，写入时整体替换。 */
    private record Entry(double value, long expiresAt) {
    }

    /** 供 /se diag 与 /se state 展示的快照。 */
    public record Snapshot(int entries, int cooldowns, long rejected, long swept, long cleared, int capacity) {
    }

    private static final double EPSILON = 1.0e-9;

    private final ConcurrentHashMap<StateKey, Entry> states = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<StateKey, Long> cooldowns = new ConcurrentHashMap<>();
    private final AtomicInteger stateCount = new AtomicInteger();
    private final AtomicInteger cooldownCount = new AtomicInteger();
    private final LongAdder rejected = new LongAdder();
    private final LongAdder swept = new LongAdder();
    private final LongAdder cleared = new LongAdder();

    private volatile int maxEntries;

    public StateStore(int maxEntries) {
        this.maxEntries = Math.max(1, maxEntries);
    }

    public void setMaxEntries(int value) {
        this.maxEntries = Math.max(1, value);
    }

    public int maxEntries() {
        return maxEntries;
    }

    // ------------------------------------------------------------------
    // 读
    // ------------------------------------------------------------------

    /** 当前数值；过期返回 0 并删除旧条目。 */
    public double value(StateKey key, long now) {
        if (key == null) {
            return 0;
        }
        Entry entry = states.get(key);
        if (entry == null) {
            return 0;
        }
        if (expired(entry, now)) {
            if (states.remove(key, entry)) {
                stateCount.decrementAndGet();
            }
            return 0;
        }
        return entry.value();
    }

    /** 冷却剩余 tick；0 表示可用。 */
    public long remaining(StateKey key, long now) {
        if (key == null) {
            return 0;
        }
        Long readyAt = cooldowns.get(key);
        if (readyAt == null) {
            return 0;
        }
        long remaining = readyAt - now;
        return remaining > 0 ? remaining : 0;
    }

    public int stateCount() {
        return stateCount.get();
    }

    public int cooldownCount() {
        return cooldownCount.get();
    }

    public Snapshot snapshot() {
        return new Snapshot(stateCount.get(), cooldownCount.get(),
                rejected.sum(), swept.sum(), cleared.sum(), maxEntries);
    }

    // ------------------------------------------------------------------
    // 写：数值状态
    // ------------------------------------------------------------------

    /**
     * 累加数值。
     *
     * @param delta 可以为负（负到 0 以下即删除条目）
     * @param cap   &gt; 0 时上限；0 表示不限
     * @param ttl   持续时间（tick），&lt;= 0 表示永不过期
     * @return 写入后的数值，被拒绝或删除时为 0
     */
    public double add(StateKey key, double delta, double cap, long ttl, long now) {
        if (key == null || !Double.isFinite(delta) || delta == 0) {
            return value(key, now);
        }
        long expiresAt = expiry(ttl, now);
        double[] result = new double[1];
        states.compute(key, (ignored, current) -> {
            Entry entry = current;
            if (entry != null && expired(entry, now)) {
                // 过期条目在这里就地作废，避免下一次读还要再判断一次
                entry = null;
                stateCount.decrementAndGet();
            }
            double base = entry == null ? 0 : entry.value();
            double next = base + delta;
            if (cap > 0) {
                next = Math.min(cap, next);
            }
            if (next <= 0) {
                if (entry != null) {
                    stateCount.decrementAndGet();
                }
                result[0] = 0;
                return null;
            }
            if (entry == null) {
                if (stateCount.get() >= maxEntries) {
                    rejected.increment();
                    result[0] = 0;
                    return null;
                }
                stateCount.incrementAndGet();
            }
            result[0] = next;
            return new Entry(next, expiresAt);
        });
        return result[0];
    }

    /** 直接赋值；{@code value <= 0} 等价于删除。 */
    public double set(StateKey key, double value, long ttl, long now) {
        if (key == null || !Double.isFinite(value)) {
            return 0;
        }
        if (value <= 0) {
            remove(key);
            return 0;
        }
        long expiresAt = expiry(ttl, now);
        double[] result = new double[1];
        states.compute(key, (ignored, current) -> {
            Entry entry = current;
            if (entry != null && expired(entry, now)) {
                entry = null;
                stateCount.decrementAndGet();
            }
            if (entry == null) {
                if (stateCount.get() >= maxEntries) {
                    rejected.increment();
                    result[0] = 0;
                    return null;
                }
                stateCount.incrementAndGet();
            }
            result[0] = value;
            return new Entry(value, expiresAt);
        });
        return result[0];
    }

    /** 显式删除，返回删除前的数值。 */
    public double remove(StateKey key) {
        if (key == null) {
            return 0;
        }
        Entry previous = states.remove(key);
        if (previous == null) {
            return 0;
        }
        stateCount.decrementAndGet();
        return previous.value();
    }

    // ------------------------------------------------------------------
    // 写：冷却
    // ------------------------------------------------------------------

    /**
     * 尝试占用一次冷却。
     *
     * @return {@code true} 表示当前可用（并已开始冷却）；{@code false} 表示仍在冷却中
     */
    public boolean tryCooldown(StateKey key, long ticks, long now) {
        if (key == null || ticks <= 0) {
            return true;
        }
        boolean[] fired = new boolean[1];
        long readyAt = now + ticks;
        cooldowns.compute(key, (ignored, current) -> {
            if (current != null && current > now) {
                return current;
            }
            if (current == null) {
                if (cooldownCount.get() >= maxEntries) {
                    // 冷却表满：放行这一次并计数，不因为容量问题把玩法悄悄锁死。
                    // 真正的原因（键空间泄漏）会在 /se diag 的「超限拒绝」里暴露出来。
                    rejected.increment();
                    fired[0] = true;
                    return null;
                }
                cooldownCount.incrementAndGet();
            }
            fired[0] = true;
            return readyAt;
        });
        return fired[0];
    }

    /** 只读地判断是否仍在冷却中。 */
    public boolean cooling(StateKey key, long now) {
        return remaining(key, now) > 0;
    }

    // ------------------------------------------------------------------
    // 清理
    // ------------------------------------------------------------------

    /** 清掉某个玩家名下的状态（PLAYER / PAIR），退出、死亡、换世界时调用。 */
    public int clearPlayer(UUID player) {
        if (player == null) {
            return 0;
        }
        return clearMatching(key -> (key.scope() == Scope.PLAYER || key.scope() == Scope.PAIR)
                && player.equals(key.owner()));
    }

    /** 清掉跟某个实体有关的状态（TARGET / PAIR），实体死亡或离线时调用。 */
    public int clearPlayerForWorldChange(UUID player) {
        if (player == null) return 0;
        Predicate<StateKey> belongsToPlayer = key -> (key.scope() == Scope.PLAYER || key.scope() == Scope.PAIR)
                && player.equals(key.owner());
        return clearMatching(belongsToPlayer, key -> belongsToPlayer.test(key)
                && !key.name().startsWith(WORLD_ENTRY_COOLDOWN_PREFIX));
    }

    public int clearTarget(UUID target) {
        if (target == null) {
            return 0;
        }
        return clearMatching(key -> key.target() != null && target.equals(key.target()));
    }

    /** 清掉某件物品的状态与冷却。 */
    public int clearItem(UUID item) {
        if (item == null) {
            return 0;
        }
        return clearMatching(key -> item.equals(key.item()));
    }

    /** 清掉某个附魔的全部状态，重载时用于已删除的附魔。 */
    public int clearEnchant(String enchant) {
        if (enchant == null) {
            return 0;
        }
        String id = enchant.toLowerCase(java.util.Locale.ROOT);
        return clearMatching(key -> key.enchant().equals(id));
    }

    /** 只保留仍然存在的附魔，其余全部丢弃。重载后调用。 */
    public int retainEnchants(Set<String> enchantIds) {
        Set<String> keep = new HashSet<>(enchantIds.size());
        for (String id : enchantIds) {
            if (id != null) {
                keep.add(id.toLowerCase(java.util.Locale.ROOT));
            }
        }
        return clearMatching(key -> !keep.contains(key.enchant()));
    }

    public int clearPartition(UUID partition) {
        return partition == null ? 0 : clearMatching(key -> partition.equals(key.partition()));
    }

    public int clearAll() {
        int removed = states.size() + cooldowns.size();
        states.clear();
        cooldowns.clear();
        stateCount.set(0);
        cooldownCount.set(0);
        cleared.add(removed);
        return removed;
    }

    /**
     * 清扫过期条目。由周期任务调用，兜住「再也不会被读到」的条目
     * （例如目标实体被移除、玩家再没触发过该附魔）。
     *
     * @return 本次删除的条目数
     */
    public int sweep(long now) {
        int removed = 0;
        for (Iterator<Map.Entry<StateKey, Entry>> iterator = states.entrySet().iterator(); iterator.hasNext(); ) {
            if (expired(iterator.next().getValue(), now)) {
                iterator.remove();
                removed++;
            }
        }
        for (Iterator<Map.Entry<StateKey, Long>> iterator = cooldowns.entrySet().iterator(); iterator.hasNext(); ) {
            if (iterator.next().getValue() <= now) {
                iterator.remove();
                removed++;
            }
        }
        if (removed > 0) {
            stateCount.set(states.size());
            cooldownCount.set(cooldowns.size());
            swept.add(removed);
        }
        return removed;
    }

    private int clearMatching(Predicate<StateKey> predicate) {
        return clearMatching(predicate, predicate);
    }

    private int clearMatching(Predicate<StateKey> statePredicate, Predicate<StateKey> cooldownPredicate) {
        int before = states.size() + cooldowns.size();
        states.keySet().removeIf(statePredicate);
        cooldowns.keySet().removeIf(cooldownPredicate);
        int after = states.size() + cooldowns.size();
        if (before != after) {
            stateCount.set(states.size());
            cooldownCount.set(cooldowns.size());
            cleared.add(before - after);
        }
        return before - after;
    }

    // ------------------------------------------------------------------

    private static boolean expired(Entry entry, long now) {
        return entry.expiresAt() != 0 && entry.expiresAt() <= now;
    }

    private static long expiry(long ttl, long now) {
        if (ttl <= 0) {
            return 0;
        }
        long expiresAt = now + ttl;
        return expiresAt < now ? Long.MAX_VALUE : expiresAt;
    }
}
