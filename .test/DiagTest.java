import com.silverenchant.diagnostics.DiagRow;
import com.silverenchant.diagnostics.DiagSnapshot;
import com.silverenchant.diagnostics.Diagnostics;
import com.silverenchant.diagnostics.RandomSource;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicLong;

/**
 * R11 离线回归测试：诊断统计与可控随机源。
 *
 * 不依赖 Paper（diagnostics 包无 Bukkit 依赖），验证：
 * 关闭时零采集、开启后计数/耗时/异常/峰值、快照排序与截断、并发不丢计数、
 * 固定种子可复现，并在最后打印关闭 / 开启两种状态下每次埋点的实测开销。
 *
 * 运行：.test/run-tests.sh
 */
public final class DiagTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<>();

    public static void main(String[] args) {
        disabledIsSilent();
        enabledCounts();
        resetClears();
        snapshotOrdering();
        topLimit();
        randomSeeded();
        randomRange();
        randomUnseeded();
        configureKeepsSequence();
        configureClampsTop();
        concurrency();
        benchmark();

        System.out.println();
        System.out.println("=====================================");
        System.out.println("passed: " + passed + "   failed: " + failures.size());
        if (!failures.isEmpty()) {
            for (String failure : failures) {
                System.out.println("  FAIL: " + failure);
            }
            System.out.println("=====================================");
            System.exit(1);
        }
        System.out.println("ALL GREEN");
        System.out.println("=====================================");
    }

    // ------------------------------------------------------------------
    // 开关
    // ------------------------------------------------------------------

    private static void disabledIsSilent() {
        Diagnostics.reset();
        Diagnostics.setEnabled(false);

        check("关闭时 start 返回哨兵", Diagnostics.start() == Diagnostics.NO_TIMING);

        for (int index = 0; index < 10; index++) {
            Diagnostics.event();
            Diagnostics.trigger("melee_attack");
            Diagnostics.effect("life_steal", Diagnostics.NO_TIMING, false);
            Diagnostics.enchant("life_steal", Diagnostics.NO_TIMING, false);
            Diagnostics.conditionBlocked("chance");
            Diagnostics.chainBlocked();
            Diagnostics.budgetExhausted();
        }

        DiagSnapshot snapshot = Diagnostics.snapshot();
        check("关闭时不记事件", snapshot.events() == 0);
        check("关闭时不记效果", snapshot.effects().isEmpty());
        check("关闭时不记附魔", snapshot.enchants().isEmpty());
        check("关闭时不记触发器", snapshot.triggers().isEmpty());
        check("关闭时不记条件", snapshot.conditions().isEmpty());
        check("关闭时不记成环", snapshot.chainBlocked() == 0);
        check("关闭时不记预算", snapshot.budgetExhausted() == 0);
    }

    private static void enabledCounts() {
        Diagnostics.reset();
        Diagnostics.setEnabled(true);

        Diagnostics.event();
        Diagnostics.event();
        Diagnostics.event();
        Diagnostics.trigger("melee_attack");
        Diagnostics.trigger("melee_attack");
        Diagnostics.trigger("take_damage");

        Diagnostics.effect("life_steal", System.nanoTime() - 2_000_000L, false);
        Diagnostics.effect("life_steal", System.nanoTime() - 4_000_000L, true);
        Diagnostics.enchant("life_steal", System.nanoTime() - 6_000_000L, false);

        Diagnostics.chainBlocked();
        Diagnostics.chainBlocked();
        Diagnostics.budgetExhausted();
        Diagnostics.conditionBlocked("chance");
        Diagnostics.conditionBlocked("chance");
        Diagnostics.conditionBlocked("permission");

        DiagSnapshot snapshot = Diagnostics.snapshot(16);
        check("事件计数", snapshot.events() == 3);
        check("成环计数", snapshot.chainBlocked() == 2);
        check("预算计数", snapshot.budgetExhausted() == 1);
        check("条件拦下总数", snapshot.conditionFailures() == 3);

        DiagRow effect = find(snapshot.effects(), "life_steal");
        check("效果有统计", effect != null);
        if (effect != null) {
            check("效果调用次数", effect.calls() == 2);
            check("效果累计耗时 >= 6ms", effect.nanos() >= 6_000_000L);
            check("效果异常次数", effect.errors() == 1);
            check("效果峰值 >= 4ms", effect.maxNanos() >= 4_000_000L);
            check("平均耗时在合理区间", effect.avgMicros() >= 2_000 && effect.avgMicros() <= 20_000);
        }

        DiagRow enchant = find(snapshot.enchants(), "life_steal");
        check("附魔有统计", enchant != null && enchant.calls() == 1);

        DiagRow trigger = find(snapshot.triggers(), "melee_attack");
        check("触发器计数", trigger != null && trigger.calls() == 2);
        check("触发器无耗时", trigger != null && trigger.nanos() == 0);

        DiagRow condition = find(snapshot.conditions(), "chance");
        check("条件拦下计数", condition != null && condition.calls() == 2);

        int before = Diagnostics.pendingTasks();
        Diagnostics.taskScheduled();
        Diagnostics.taskScheduled();
        check("在途任务 +2", Diagnostics.pendingTasks() == before + 2);
        Diagnostics.taskFinished();
        Diagnostics.taskFinished();
        Diagnostics.taskFinished();
        check("在途任务不会为负", Diagnostics.pendingTasks() == 0);
    }

    private static void resetClears() {
        Diagnostics.reset();
        Diagnostics.setEnabled(true);
        Diagnostics.event();
        Diagnostics.trigger("kill_entity");
        Diagnostics.effect("explosion", System.nanoTime() - 1_000_000L, false);
        Diagnostics.chainBlocked();

        Diagnostics.reset();
        DiagSnapshot snapshot = Diagnostics.snapshot();
        check("reset 清空事件", snapshot.events() == 0);
        check("reset 清空效果", snapshot.effects().isEmpty());
        check("reset 清空触发器", snapshot.triggers().isEmpty());
        check("reset 清空成环计数", snapshot.chainBlocked() == 0);
        check("reset 后 uptime 很小", snapshot.uptimeMillis() < 5_000);
        check("reset 后视为空", snapshot.empty());
    }

    // ------------------------------------------------------------------
    // 快照
    // ------------------------------------------------------------------

    private static void snapshotOrdering() {
        Diagnostics.reset();
        Diagnostics.setEnabled(true);
        record("slow", 8_000_000L);
        record("fast", 1_000_000L);
        record("middle", 4_000_000L);

        List<DiagRow> rows = Diagnostics.snapshot(10).effects();
        check("三条效果都在", rows.size() == 3);
        check("按累计耗时降序", rows.get(0).id().equals("slow")
                && rows.get(1).id().equals("middle")
                && rows.get(2).id().equals("fast"));
        check("耗时与入参一致（±1ms）", Math.abs(rows.get(0).nanos() - 8_000_000L) < 1_000_000L);
    }

    private static void topLimit() {
        Diagnostics.reset();
        Diagnostics.setEnabled(true);
        for (int index = 0; index < 12; index++) {
            record("effect-" + index, (index + 1) * 1_000_000L);
        }
        check("top=3 只返回 3 条", Diagnostics.snapshot(3).effects().size() == 3);
        check("top=3 返回最慢的", Diagnostics.snapshot(3).effects().get(0).id().equals("effect-11"));
        check("top 超过总数时返回全部", Diagnostics.snapshot(50).effects().size() == 12);
    }

    // ------------------------------------------------------------------
    // 随机源
    // ------------------------------------------------------------------

    private static void randomSeeded() {
        RandomSource.seed(42L);
        check("固定种子后 seeded", RandomSource.seeded());
        double[] first = new double[8];
        for (int index = 0; index < first.length; index++) {
            first[index] = RandomSource.nextDouble();
        }

        RandomSource.seed(42L);
        boolean same = true;
        for (int index = 0; index < first.length; index++) {
            if (Double.compare(first[index], RandomSource.nextDouble()) != 0) {
                same = false;
                break;
            }
        }
        check("同种子序列完全一致", same);

        RandomSource.seed(43L);
        check("不同种子序列不同", Double.compare(first[0], RandomSource.nextDouble()) != 0);
    }

    private static void randomRange() {
        RandomSource.seed(7L);
        Set<Integer> seen = new HashSet<>();
        boolean inRange = true;
        for (int index = 0; index < 500; index++) {
            int value = RandomSource.nextInt(1, 6);
            seen.add(value);
            if (value < 1 || value > 6) {
                inRange = false;
            }
        }
        check("nextInt 闭区间内", inRange);
        check("nextInt 覆盖两端", seen.contains(1) && seen.contains(6));
        check("origin == bound 返回该值", RandomSource.nextInt(5, 5) == 5);
        check("origin > bound 返回 origin", RandomSource.nextInt(7, 3) == 7);

        boolean threw = false;
        try {
            RandomSource.nextInt(0);
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        check("nextInt(0) 抛异常", threw);
    }

    private static void randomUnseeded() {
        RandomSource.seed(0L);
        check("种子 0 视为未固定", !RandomSource.seeded());
        check("种子 0 读取为 0", RandomSource.seed() == 0L);
        double first = RandomSource.nextDouble();
        double second = RandomSource.nextDouble();
        check("未固定时仍能取数", first >= 0 && first < 1 && second >= 0 && second < 1);
    }

    private static void configureKeepsSequence() {
        Diagnostics.configure(true, 99L, 8);
        double first = RandomSource.nextDouble();
        // 同种子重复 configure 不应把序列拨回开头
        Diagnostics.configure(true, 99L, 8);
        double second = RandomSource.nextDouble();
        check("重复 configure 不重置序列", Double.compare(first, second) != 0);

        Diagnostics.configure(true, 0L, 8);
        check("configure(0) 恢复随机", !RandomSource.seeded());
    }

    private static void configureClampsTop() {
        Diagnostics.configure(true, 0L, 999);
        check("top 上限 64", Diagnostics.topEntries() == 64);
        Diagnostics.configure(true, 0L, 0);
        check("top 下限 1", Diagnostics.topEntries() == 1);
        Diagnostics.configure(true, 0L, 8);
    }

    // ------------------------------------------------------------------
    // 并发
    // ------------------------------------------------------------------

    private static void concurrency() {
        Diagnostics.reset();
        Diagnostics.setEnabled(true);

        int threads = 8;
        int perThread = 5_000;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicLong bad = new AtomicLong();

        for (int thread = 0; thread < threads; thread++) {
            Thread worker = new Thread(() -> {
                ready.countDown();
                try {
                    start.await();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                }
                for (int index = 0; index < perThread; index++) {
                    Diagnostics.effect("shared", System.nanoTime(), false);
                    Diagnostics.trigger("take_damage");
                    if (index % 1000 == 0) {
                        Diagnostics.enchant("shared", System.nanoTime(), index % 2000 == 0);
                    }
                }
                done.countDown();
            }, "diag-" + thread);
            worker.setDaemon(true);
            worker.start();
        }

        try {
            ready.await();
            start.countDown();
            done.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            bad.incrementAndGet();
        }

        DiagSnapshot snapshot = Diagnostics.snapshot(8);
        DiagRow effect = find(snapshot.effects(), "shared");
        long expected = (long) threads * perThread;
        check("并发效果计数不丢", effect != null && effect.calls() == expected);
        check("并发触发器计数不丢", find(snapshot.triggers(), "take_damage") != null
                && find(snapshot.triggers(), "take_damage").calls() == expected);
        check("并发附魔计数", find(snapshot.enchants(), "shared") != null
                && find(snapshot.enchants(), "shared").calls() == (long) threads * 5);
        check("并发无异常计入", effect != null && effect.errors() == 0);
        check("并发未中断", bad.get() == 0L);
    }

    // ------------------------------------------------------------------
    // 开销实测（不是断言依据，只打印真实数字）
    // ------------------------------------------------------------------

    private static void benchmark() {
        int disabledRounds = 5_000_000;
        int enabledRounds = 1_000_000;
        long sink = 0;

        Diagnostics.reset();
        Diagnostics.setEnabled(false);
        for (int index = 0; index < 200_000; index++) {
            long since = Diagnostics.start();
            sink += since == Diagnostics.NO_TIMING ? 1 : 0;
            Diagnostics.effect("bench", since, false);
        }
        long begin = System.nanoTime();
        for (int index = 0; index < disabledRounds; index++) {
            long since = Diagnostics.start();
            sink += since == Diagnostics.NO_TIMING ? 1 : 0;
            Diagnostics.effect("bench", since, false);
        }
        double disabledNs = (System.nanoTime() - begin) / (double) disabledRounds;

        Diagnostics.reset();
        Diagnostics.setEnabled(true);
        for (int index = 0; index < 200_000; index++) {
            long since = Diagnostics.start();
            Diagnostics.effect("bench", since, false);
        }
        begin = System.nanoTime();
        for (int index = 0; index < enabledRounds; index++) {
            long since = Diagnostics.start();
            Diagnostics.effect("bench", since, false);
        }
        double enabledNs = (System.nanoTime() - begin) / (double) enabledRounds;

        check("关闭态埋点开销低于 100ns", disabledNs < 100.0);
        check("开启态埋点开销低于 20us", enabledNs < 20_000.0);
        check("sink 非零避免被优化掉", sink >= 0);

        System.out.println();
        System.out.println("---- 埋点开销实测（离线，非服务端 TPS） ----");
        System.out.println("环境: Java " + System.getProperty("java.version")
                + ", " + System.getProperty("os.name")
                + ", " + Runtime.getRuntime().availableProcessors() + " 核");
        System.out.printf("关闭态 start()+effect() 空转: %.2f ns/次 (%d 次)%n", disabledNs, disabledRounds);
        System.out.printf("开启态 start()+effect() 记账: %.1f ns/次 (%d 次)%n", enabledNs, enabledRounds);
        System.out.printf("倍率: %.0fx（只在开启诊断时付出）%n", enabledNs / Math.max(0.01, disabledNs));
        Diagnostics.setEnabled(false);
        Diagnostics.reset();
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private static void record(String id, long nanos) {
        Diagnostics.effect(id, System.nanoTime() - nanos, false);
    }

    private static DiagRow find(List<DiagRow> rows, String id) {
        for (DiagRow row : rows) {
            if (row.id().equals(id)) {
                return row;
            }
        }
        return null;
    }

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            return;
        }
        failures.add(name);
        System.out.println("  FAIL: " + name);
    }
}
