package com.silverenchant.diagnostics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

/**
 * 轻量诊断统计。
 *
 * <p>设计目标是"默认零负担"：关闭时每个埋点只做一次 volatile 读后立即返回，
 * 不取时间戳、不分配对象、不碰计数器；开启后才走 {@link LongAdder} 记账。
 *
 * <p>用法（热路径上不要用 try-with-resources，避免分配）：
 * <pre>{@code
 * long t0 = Diagnostics.start();      // 关闭时返回 NO_TIMING
 * try {
 *     ...
 * } finally {
 *     Diagnostics.effect(id, t0, failed);   // 关闭时直接返回
 * }
 * }</pre>
 *
 * <p>本类不依赖 Bukkit，可在离线测试中直接驱动。
 */
public final class Diagnostics {

    /** 关闭状态下 {@link #start()} 的返回值。 */
    public static final long NO_TIMING = Long.MIN_VALUE;

    private static final String EFFECT = "effect";
    private static final String ENCHANT = "enchant";
    private static final String TRIGGER = "trigger";
    private static final String CONDITION = "condition";

    private static final Map<String, ConcurrentHashMap<String, Metric>> METRICS = new ConcurrentHashMap<>();
    private static final LongAdder EVENTS = new LongAdder();
    private static final LongAdder CHAIN_BLOCKED = new LongAdder();
    private static final LongAdder BUDGET_EXHAUSTED = new LongAdder();
    private static final LongAdder CONDITION_FAILURES = new LongAdder();
    private static final AtomicInteger PENDING_TASKS = new AtomicInteger();

    private static volatile boolean enabled;
    private static volatile int topEntries = 8;
    private static volatile long startedAt = System.currentTimeMillis();

    private Diagnostics() {
    }

    // ------------------------------------------------------------------
    // 开关
    // ------------------------------------------------------------------

    /**
     * 应用一次配置：开关、随机种子、报表条数。
     *
     * @param randomSeed 0 表示使用系统随机源
     */
    public static void configure(boolean on, long randomSeed, int top) {
        enabled = on;
        topEntries = Math.max(1, Math.min(64, top));
        // 只在种子真的变化时重设，避免每次 /se reload 都把随机序列拨回开头
        if (randomSeed != RandomSource.seed()) {
            RandomSource.seed(randomSeed);
        }
    }

    public static boolean enabled() {
        return enabled;
    }

    public static int topEntries() {
        return topEntries;
    }

    /**
     * 只切开关（供 /se diag on|off 使用，不写回 config.yml）。
     */
    public static void setEnabled(boolean on) {
        enabled = on;
    }

    // ------------------------------------------------------------------
    // 采集
    // ------------------------------------------------------------------

    /**
     * @return 起始时间戳；诊断关闭时返回 {@link #NO_TIMING}
     */
    public static long start() {
        return enabled ? System.nanoTime() : NO_TIMING;
    }

    /** 事件入口计数（一个 Bukkit 事件算一次，与触发器数量无关）。 */
    public static void event() {
        if (!enabled) {
            return;
        }
        EVENTS.increment();
    }

    /**
     * 记录一次触发器派发（同一事件可能派发多个触发器，例如攻击者近战 + 受击方护甲）。
     */
    public static void trigger(String id) {
        if (!enabled || id == null) {
            return;
        }
        metric(TRIGGER, id).count();
    }

    /**
     * 记录一次附魔实际触发（已通过条件）。
     *
     * @param since  {@link #start()} 的返回值
     * @param failed 附魔执行期间是否抛出异常（异常在内部已被吞掉）
     */
    public static void enchant(String id, long since, boolean failed) {
        record(ENCHANT, id, since, failed);
    }

    /**
     * 记录一次效果执行。
     */
    public static void effect(String id, long since, boolean failed) {
        record(EFFECT, id, since, failed);
    }

    /**
     * 记录一次"被条件拦下"（条件不成立、未知条件或求值异常）。
     */
    public static void conditionBlocked(String id) {
        if (!enabled) {
            return;
        }
        CONDITION_FAILURES.increment();
        metric(CONDITION, id).count();
    }

    public static void chainBlocked() {
        if (!enabled) {
            return;
        }
        CHAIN_BLOCKED.increment();
    }

    public static void budgetExhausted() {
        if (!enabled) {
            return;
        }
        BUDGET_EXHAUSTED.increment();
    }

    /** 延迟任务入队 / 出队，用于观察在途任务数（R7 的延迟执行接入）。 */
    public static void taskScheduled() {
        PENDING_TASKS.incrementAndGet();
    }

    public static void taskFinished() {
        PENDING_TASKS.updateAndGet(value -> value > 0 ? value - 1 : 0);
    }

    public static int pendingTasks() {
        return PENDING_TASKS.get();
    }

    // ------------------------------------------------------------------
    // 快照
    // ------------------------------------------------------------------

    public static DiagSnapshot snapshot() {
        return snapshot(topEntries);
    }

    public static DiagSnapshot snapshot(int top) {
        int limit = Math.max(1, top);
        return new DiagSnapshot(
                enabled,
                RandomSource.seed(),
                Math.max(0, System.currentTimeMillis() - startedAt),
                EVENTS.sum(),
                CHAIN_BLOCKED.sum(),
                BUDGET_EXHAUSTED.sum(),
                PENDING_TASKS.get(),
                CONDITION_FAILURES.sum(),
                rows(EFFECT, limit),
                rows(ENCHANT, limit),
                rows(TRIGGER, limit),
                rows(CONDITION, limit));
    }

    public static void reset() {
        METRICS.clear();
        EVENTS.reset();
        CHAIN_BLOCKED.reset();
        BUDGET_EXHAUSTED.reset();
        CONDITION_FAILURES.reset();
        // Pending work is a live gauge, not a counter in the reset statistics window.
        startedAt = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private static void record(String kind, String id, long since, boolean failed) {
        if (since == NO_TIMING || id == null) {
            return;
        }
        long elapsed = System.nanoTime() - since;
        metric(kind, id).record(elapsed, failed);
    }

    private static Metric metric(String kind, String id) {
        return METRICS.computeIfAbsent(kind, key -> new ConcurrentHashMap<>())
                .computeIfAbsent(id, key -> new Metric());
    }

    private static List<DiagRow> rows(String kind, int limit) {
        Map<String, Metric> source = METRICS.get(kind);
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        List<DiagRow> result = new ArrayList<>(source.size());
        for (Map.Entry<String, Metric> entry : source.entrySet()) {
            Metric metric = entry.getValue();
            if (metric.empty()) {
                continue;
            }
            result.add(new DiagRow(entry.getKey(), metric.calls(), metric.nanos(),
                    metric.maxNanos(), metric.errors()));
        }
        result.sort(Comparator.comparingLong(DiagRow::nanos)
                .thenComparingLong(DiagRow::calls)
                .reversed().thenComparing(DiagRow::id));
        return result.size() <= limit ? List.copyOf(result) : List.copyOf(result.subList(0, limit));
    }
}
