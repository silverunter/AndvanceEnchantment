import com.silverenchant.state.StateKey;
import com.silverenchant.state.StateStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * R4 离线回归测试：通用状态与冷却。
 *
 * 不依赖 Paper（state 包除 StateService 外无 Bukkit 依赖），覆盖：
 * 累积 / 上限 / 过期 / 清除 / 切换目标隔离 / 冷却隔离 / 容量拒绝 / 重载保留 / 并发，
 * 并在最后打印一次读写的实测开销。
 *
 * 运行：.test/run-tests.sh
 */
public final class StateTest {

    private static final double EPSILON = 1.0e-9;

    private static int passed;
    private static final List<String> failures = new ArrayList<>();

    private static final UUID ALICE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID BOB = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID ZOMBIE = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID SKELETON = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID SWORD = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID AXE = UUID.fromString("66666666-6666-6666-6666-666666666666");

    public static void main(String[] args) {
        keysNormalize();
        addAccumulates();
        capEnforced();
        negativeRemoves();
        setReplaces();
        expiry();
        expiryRestartsAccumulation();
        stateSeparatedByScope();
        cooldownGate();
        cooldownIsolation();
        cooldownZeroIsFree();
        cooldownRace();
        clearPlayerIsolation();
        clearTarget();
        clearItem();
        sweepRemovesExpired();
        overflowRejected();
        retainEnchants();
        clearAll();
        snapshotNumbers();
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
    // 键
    // ------------------------------------------------------------------

    private static void keysNormalize() {
        check("附魔 ID 与状态名大小写不敏感",
                StateKey.player("Combo", "Stack", ALICE).equals(StateKey.player("combo", "stack", ALICE)));
        check("不同作用域是不同的键",
                !StateKey.player("combo", "stack", ALICE).equals(StateKey.target("combo", "stack", ALICE)));
        check("PAIR 按目标区分",
                !StateKey.pair("combo", "stack", ALICE, ZOMBIE)
                        .equals(StateKey.pair("combo", "stack", ALICE, SKELETON)));
        check("PAIR 与 PLAYER 不同",
                !StateKey.pair("combo", "stack", ALICE, ZOMBIE)
                        .equals(StateKey.player("combo", "stack", ALICE)));
        check("ITEM 只由物品身份决定",
                StateKey.item("charge", "stack", SWORD).equals(StateKey.item("charge", "stack", SWORD)));

        boolean threw = false;
        try {
            StateKey.player("combo", null, ALICE);
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        check("缺状态名时构造失败", threw);
    }

    // ------------------------------------------------------------------
    // 数值
    // ------------------------------------------------------------------

    private static void addAccumulates() {
        StateStore store = new StateStore(64);
        StateKey key = StateKey.pair("combo", "stack", ALICE, ZOMBIE);
        check("首次累加为 1", near(store.add(key, 1, 0, 0, 0), 1));
        check("连续攻击累积到 2", near(store.add(key, 1, 0, 0, 1), 2));
        check("连续攻击累积到 3", near(store.add(key, 1, 0, 0, 2), 3));
        check("读取返回值一致", near(store.value(key, 3), 3));
        check("只有一个条目", store.stateCount() == 1);
        check("没有冷却条目", store.cooldownCount() == 0);
    }

    private static void capEnforced() {
        StateStore store = new StateStore(64);
        StateKey key = StateKey.player("combo", "stack", ALICE);
        store.add(key, 3, 5, 0, 0);
        check("上限内正常累加", near(store.add(key, 3, 5, 0, 1), 5));
        check("超过上限被截断", near(store.add(key, 10, 5, 0, 2), 5));
        check("cap=0 表示不限制", near(store.add(key, 100, 0, 0, 3), 105));
    }

    private static void negativeRemoves() {
        StateStore store = new StateStore(64);
        StateKey key = StateKey.pair("combo", "stack", ALICE, ZOMBIE);
        store.add(key, 2, 0, 0, 0);
        check("负增量可以扣层", near(store.add(key, -1, 0, 0, 1), 1));
        check("扣到 0 时条目被删除", near(store.add(key, -5, 0, 0, 2), 0));
        check("删除后计数归零", store.stateCount() == 0);
        check("再读为 0", near(store.value(key, 3), 0));
    }

    private static void setReplaces() {
        StateStore store = new StateStore(64);
        StateKey key = StateKey.player("charge", "value", ALICE);
        check("set 直接写入", near(store.set(key, 4, 0, 0), 4));
        check("set 覆盖旧值", near(store.set(key, 2, 0, 1), 2));
        check("set 0 等于删除", near(store.set(key, 0, 0, 2), 0));
        check("set 0 后计数归零", store.stateCount() == 0);
    }

    // ------------------------------------------------------------------
    // 过期
    // ------------------------------------------------------------------

    private static void expiry() {
        StateStore store = new StateStore(64);
        StateKey key = StateKey.player("combo", "stack", ALICE);
        store.add(key, 3, 0, 100, 1_000);

        check("到期前仍可读", near(store.value(key, 1_099), 3));
        check("到期时刻视为过期", near(store.value(key, 1_100), 0));
        check("过期条目被顺手删除", store.stateCount() == 0);
    }

    private static void expiryRestartsAccumulation() {
        StateStore store = new StateStore(64);
        StateKey key = StateKey.player("combo", "stack", ALICE);
        store.add(key, 3, 0, 100, 0);
        // 不读、直接写：写入路径也必须识别过期条目，否则会从 3 继续加
        check("过期后重新累积从 0 开始", near(store.add(key, 1, 0, 100, 500), 1));
        check("过期重写不增加条目数", store.stateCount() == 1);
    }

    private static void stateSeparatedByScope() {
        StateStore store = new StateStore(64);
        StateKey player = StateKey.player("combo", "stack", ALICE);
        StateKey pair = StateKey.pair("combo", "stack", ALICE, ZOMBIE);
        store.add(player, 5, 0, 0, 0);
        check("同附魔同名字的 PAIR 不受 PLAYER 影响", near(store.value(pair, 0), 0));
        store.add(pair, 1, 0, 0, 0);
        check("PLAYER 值保持独立", near(store.value(player, 0), 5));
        check("两个作用域两条记录", store.stateCount() == 2);

        StateKey otherTarget = StateKey.pair("combo", "stack", ALICE, SKELETON);
        check("切换目标后从 0 开始", near(store.value(otherTarget, 0), 0));
        check("切换目标不覆盖原目标", near(store.value(pair, 0), 1));
    }

    // ------------------------------------------------------------------
    // 冷却
    // ------------------------------------------------------------------

    private static void cooldownGate() {
        StateStore store = new StateStore(64);
        StateKey key = StateKey.player("burst", "cd:0:damage_add", ALICE);
        check("首次可用", store.tryCooldown(key, 100, 1_000));
        check("冷却中剩余 50 tick", store.remaining(key, 1_050) == 50);
        check("冷却中拒绝", !store.tryCooldown(key, 100, 1_050));
        check("冷却中读剩余不变", store.remaining(key, 1_060) == 40);
        check("冷却结束可用", store.tryCooldown(key, 100, 1_100));
        check("重新开始冷却", store.remaining(key, 1_150) == 50);
        check("冷却与数值状态分开计数", store.stateCount() == 0 && store.cooldownCount() == 1);
    }

    private static void cooldownIsolation() {
        StateStore store = new StateStore(64);
        StateKey player = StateKey.player("burst", "cd", ALICE);
        StateKey pairZombie = StateKey.pair("burst", "cd", ALICE, ZOMBIE);
        StateKey pairSkeleton = StateKey.pair("burst", "cd", ALICE, SKELETON);
        StateKey sword = StateKey.item("burst", "cd", SWORD);
        StateKey axe = StateKey.item("burst", "cd", AXE);

        store.tryCooldown(player, 100, 0);
        check("PLAYER 冷却不拦 PAIR", store.tryCooldown(pairZombie, 100, 0));
        check("PAIR 冷却不拦另一个目标", store.tryCooldown(pairSkeleton, 100, 0));
        check("PLAYER 冷却仍拦自己", !store.tryCooldown(player, 100, 0));

        store.tryCooldown(sword, 100, 0);
        check("物品冷却拦同一物品", !store.tryCooldown(sword, 100, 0));
        check("物品冷却不拦另一件物品", store.tryCooldown(axe, 100, 0));
    }

    private static void cooldownZeroIsFree() {
        StateStore store = new StateStore(64);
        StateKey key = StateKey.player("burst", "cd", ALICE);
        check("0 tick 冷却永远放行", store.tryCooldown(key, 0, 0) && store.tryCooldown(key, 0, 0));
        check("0 tick 冷却不建条目", store.cooldownCount() == 0);
        check("负数冷却同样放行", store.tryCooldown(key, -5, 0));
    }

    private static void cooldownRace() {
        StateStore store = new StateStore(64);
        StateKey key = StateKey.player("burst", "cd", ALICE);
        int threads = 8;
        AtomicInteger fired = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        for (int index = 0; index < threads; index++) {
            Thread thread = new Thread(() -> {
                try {
                    start.await();
                    if (store.tryCooldown(key, 200, 0)) {
                        fired.incrementAndGet();
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
            thread.start();
        }
        start.countDown();
        try {
            done.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        check("并发抢占冷却只有一次成功", fired.get() == 1);
    }

    // ------------------------------------------------------------------
    // 清理
    // ------------------------------------------------------------------

    private static void clearPlayerIsolation() {
        StateStore store = new StateStore(64);
        store.add(StateKey.player("combo", "stack", ALICE), 1, 0, 0, 0);
        store.add(StateKey.pair("combo", "stack", ALICE, ZOMBIE), 1, 0, 0, 0);
        store.add(StateKey.target("combo", "stack", ZOMBIE), 1, 0, 0, 0);
        store.add(StateKey.item("charge", "value", SWORD), 1, 0, 0, 0);
        store.add(StateKey.player("combo", "stack", BOB), 1, 0, 0, 0);

        check("退出时清掉 PLAYER + PAIR 两条", store.clearPlayer(ALICE) == 2);
        check("目标状态不受退出影响", near(store.value(StateKey.target("combo", "stack", ZOMBIE), 0), 1));
        check("物品状态不受退出影响", near(store.value(StateKey.item("charge", "value", SWORD), 0), 1));
        check("其他玩家不受影响", near(store.value(StateKey.player("combo", "stack", BOB), 0), 1));
        check("幸存条目数正确", store.stateCount() == 3);
    }

    private static void clearTarget() {
        StateStore store = new StateStore(64);
        store.add(StateKey.pair("combo", "stack", ALICE, ZOMBIE), 1, 0, 0, 0);
        store.add(StateKey.pair("combo", "stack", BOB, ZOMBIE), 1, 0, 0, 0);
        store.add(StateKey.target("combo", "stack", ZOMBIE), 1, 0, 0, 0);
        store.add(StateKey.target("combo", "stack", SKELETON), 1, 0, 0, 0);

        check("实体死亡清掉所有以它为目标的条目", store.clearTarget(ZOMBIE) == 3);
        check("另一个目标仍在", near(store.value(StateKey.target("combo", "stack", SKELETON), 0), 1));
        check("清理后只剩 1 条", store.stateCount() == 1);
    }

    private static void clearItem() {
        StateStore store = new StateStore(64);
        store.add(StateKey.item("charge", "value", SWORD), 3, 0, 0, 0);
        store.add(StateKey.item("charge", "value", AXE), 3, 0, 0, 0);
        check("按物品清除", store.clearItem(SWORD) == 1);
        check("另一件物品仍在", near(store.value(StateKey.item("charge", "value", AXE), 0), 3));
    }

    private static void sweepRemovesExpired() {
        StateStore store = new StateStore(64);
        store.add(StateKey.player("combo", "stack", ALICE), 1, 0, 50, 0);
        store.add(StateKey.player("charge", "value", ALICE), 1, 0, 0, 0);
        store.tryCooldown(StateKey.player("burst", "cd", ALICE), 50, 0);

        check("未到期时不清扫", store.sweep(40) == 0);
        check("到期后清扫两条", store.sweep(60) == 2);
        check("永久条目保留", store.stateCount() == 1);
        check("清扫计数累计", store.snapshot().swept() == 2);
        check("清扫后冷却计数归零", store.cooldownCount() == 0);
    }

    private static void overflowRejected() {
        StateStore store = new StateStore(2);
        check("第 1 条写入成功", near(store.add(StateKey.player("a", "x", ALICE), 1, 0, 0, 0), 1));
        check("第 2 条写入成功", near(store.add(StateKey.player("a", "y", ALICE), 1, 0, 0, 0), 1));
        check("第 3 条被拒绝", near(store.add(StateKey.player("a", "z", ALICE), 1, 0, 0, 0), 0));
        check("容量没有被突破", store.stateCount() == 2);
        check("拒绝次数被记录", store.snapshot().rejected() == 1);
        check("已有条目仍可继续累加", near(store.add(StateKey.player("a", "x", ALICE), 1, 0, 0, 0), 2));

        StateStore cooldowns = new StateStore(1);
        check("冷却首条可用", cooldowns.tryCooldown(StateKey.player("b", "x", ALICE), 100, 0));
        check("冷却超限仍放行（不静默拦玩法）", cooldowns.tryCooldown(StateKey.player("b", "y", ALICE), 100, 0));
        check("冷却超限被计数", cooldowns.snapshot().rejected() == 1);
    }

    private static void retainEnchants() {
        StateStore store = new StateStore(64);
        store.add(StateKey.player("combo", "stack", ALICE), 1, 0, 0, 0);
        store.add(StateKey.player("burst", "stack", ALICE), 1, 0, 0, 0);
        store.tryCooldown(StateKey.player("burst", "cd", ALICE), 100, 0);

        check("重载只保留现存附魔", store.retainEnchants(Set.of("combo")) == 2);
        check("现存附魔的条目保留", near(store.value(StateKey.player("combo", "stack", ALICE), 0), 1));
        check("被删除附魔的冷却一并清掉", store.cooldownCount() == 0);
    }

    private static void clearAll() {
        StateStore store = new StateStore(64);
        store.add(StateKey.player("combo", "stack", ALICE), 1, 0, 0, 0);
        store.tryCooldown(StateKey.player("burst", "cd", ALICE), 100, 0);
        check("清空返回条目总数", store.clearAll() == 2);
        check("清空后状态归零", store.stateCount() == 0 && store.cooldownCount() == 0);
        check("清空计入 cleared", store.snapshot().cleared() == 2);
    }

    private static void snapshotNumbers() {
        StateStore store = new StateStore(128);
        store.add(StateKey.player("combo", "stack", ALICE), 1, 0, 0, 0);
        store.tryCooldown(StateKey.player("burst", "cd", ALICE), 100, 0);
        StateStore.Snapshot snapshot = store.snapshot();
        check("快照记录状态数", snapshot.entries() == 1);
        check("快照记录冷却数", snapshot.cooldowns() == 1);
        check("快照记录容量", snapshot.capacity() == 128);
        check("快照初始拒绝为 0", snapshot.rejected() == 0);
    }

    // ------------------------------------------------------------------
    // 并发
    // ------------------------------------------------------------------

    private static void concurrency() {
        StateStore store = new StateStore(16);
        StateKey key = StateKey.player("combo", "stack", ALICE);
        int threads = 4;
        int perThread = 500;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        for (int index = 0; index < threads; index++) {
            Thread thread = new Thread(() -> {
                try {
                    start.await();
                    for (int round = 0; round < perThread; round++) {
                        store.add(key, 1, 1_000, 0, 0);
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
            thread.start();
        }
        start.countDown();
        try {
            done.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        check("并发累加不丢计数（cap=1000 打满）", near(store.value(key, 0), 1_000));
        check("并发写只产生一条记录", store.stateCount() == 1);
        check("并发写没有触发容量拒绝", store.snapshot().rejected() == 0);
    }

    // ------------------------------------------------------------------
    // 开销
    // ------------------------------------------------------------------

    private static void benchmark() {
        StateStore store = new StateStore(4_096);
        StateKey hit = StateKey.pair("combo", "stack", ALICE, ZOMBIE);
        StateKey miss = StateKey.pair("combo", "stack", ALICE, SKELETON);
        StateKey cooldown = StateKey.player("burst", "cd", ALICE);

        int warmup = 100_000;
        int rounds = 1_000_000;
        for (int index = 0; index < warmup; index++) {
            store.add(hit, 1, 5, 200, index);
            store.value(hit, index);
            store.tryCooldown(cooldown, 1, index);
        }

        long begin = System.nanoTime();
        double sink = 0;
        for (int index = 0; index < rounds; index++) {
            sink += store.add(hit, 1, 5, 200, index);
        }
        double addHit = (System.nanoTime() - begin) / (double) rounds;

        begin = System.nanoTime();
        for (int index = 0; index < rounds; index++) {
            sink += store.value(hit, index);
        }
        double readHit = (System.nanoTime() - begin) / (double) rounds;

        begin = System.nanoTime();
        for (int index = 0; index < rounds; index++) {
            store.tryCooldown(cooldown, 1, index);
            sink += store.remaining(cooldown, index);
        }
        double cooldownNs = (System.nanoTime() - begin) / (double) rounds;

        begin = System.nanoTime();
        for (int index = 0; index < rounds; index++) {
            sink += store.value(miss, index);
        }
        double readMiss = (System.nanoTime() - begin) / (double) rounds;

        check("状态读写在百纳秒级", addHit < 1_000 && readHit < 1_000 && cooldownNs < 2_000);
        check("benchmark sink 非零", sink != 0);

        System.out.println();
        System.out.println("---- 状态读写开销实测（单线程，离线） ----");
        System.out.println("环境: Java " + System.getProperty("java.version")
                + ", " + System.getProperty("os.name")
                + ", " + Runtime.getRuntime().availableProcessors() + " 核");
        System.out.printf("add() 命中（含键比较与计数）: %.1f ns/次 (%d 次)%n", addHit, rounds);
        System.out.printf("value() 命中:                %.1f ns/次%n", readHit);
        System.out.printf("value() 未命中:              %.1f ns/次%n", readMiss);
        System.out.printf("tryCooldown()+remaining():   %.1f ns/次%n", cooldownNs);
        store.clearAll();
    }

    // ------------------------------------------------------------------

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) <= EPSILON;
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
