import com.silverenchant.effect.chain.ChainContext;
import com.silverenchant.effect.chain.ExecutionChain;

import java.util.ArrayList;
import java.util.List;

/**
 * R2 离线回归测试：执行链语义。
 *
 * 不依赖 Paper 服务端（ExecutionChain / ChainContext 均无 Bukkit 依赖），
 * 只验证成环判定、深度上限、共享预算与线程上下文释放。
 * 运行：.test/run-tests.sh
 */
public final class ChainTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<>();

    public static void main(String[] args) {
        rootShape();
        enterBreaksCycle();
        deriveInheritsPath();
        depthLimit();
        sharedBudget();
        crossThreadBudget();
        contextScope();
        derivedScopeNesting();
        scopeReleasedOnException();
        rootClampsConfig();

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
    // 链结构
    // ------------------------------------------------------------------

    private static void rootShape() {
        ExecutionChain root = ExecutionChain.root(2, 128);
        check("根链深度为 0", root.depth() == 0);
        check("根链允许派生", root.canDerive());
        check("根链路径为空", root.path().isEmpty());
        check("根链 ID 为 8 位", root.id().length() == 8);
        check("根链指纹含深度", root.fingerprint().equals(root.id() + "#0"));
        check("根链来源为 root", root.origin().equals("root"));
        check("根链预算完整", root.remainingBudget() == 128);
        check("新链未过期", !root.expired(60_000));
        check("ttl=0 视为不过期", !root.expired(0));
    }

    private static void enterBreaksCycle() {
        ExecutionChain root = ExecutionChain.root(4, 128);

        ExecutionChain a = root.enter("a@melee_attack");
        check("进入节点返回新链", a != null);
        check("节点写入路径", a != null && a.path().contains("a@melee_attack"));
        check("父链不被修改", root.path().isEmpty());
        check("进入节点不增加深度", a != null && a.depth() == 0);
        check("同一节点不可重复进入", a.enter("a@melee_attack") == null);

        ExecutionChain b = a.enter("b@take_damage");
        check("不同节点可以继续进入", b != null);
        check("A→B 后回到 A 被拦截", b.enter("a@melee_attack") == null);

        ExecutionChain sibling = root.enter("b@take_damage");
        check("同层兄弟节点互不影响", sibling != null && !sibling.path().contains("a@melee_attack"));
        check("空节点名直接返回自身", root.enter(null) == root);
    }

    private static void deriveInheritsPath() {
        ExecutionChain root = ExecutionChain.root(3, 128);
        ExecutionChain a = root.enter("a@melee_attack");
        ExecutionChain derived = a.derive("a@melee_attack:damage");

        check("派生链深度 +1", derived != null && derived.depth() == 1);
        check("派生链继承祖先路径", derived != null && derived.path().contains("a@melee_attack"));
        check("派生链沿用链 ID", derived != null && derived.id().equals(root.id()));
        check("派生链里原节点成环", derived.enter("a@melee_attack") == null);
        check("派生链可以进入新节点", derived.enter("b@take_damage") != null);

        ExecutionChain second = derived.enter("b@take_damage").derive("b@take_damage:damage");
        check("二层派生深度为 2", second != null && second.depth() == 2);
        check("二层派生仍然成环拦截", second.enter("b@take_damage") == null);
        check("二层派生仍可进入新节点", second.enter("c@take_damage") != null);
    }

    private static void depthLimit() {
        ExecutionChain none = ExecutionChain.root(0, 128);
        check("max-depth=0 不允许派生", !none.canDerive() && none.derive("x") == null);

        ExecutionChain one = ExecutionChain.root(1, 128);
        ExecutionChain d1 = one.derive("x");
        check("max-depth=1 允许一层", d1 != null && d1.depth() == 1);
        check("max-depth=1 第二层被拦截", d1.derive("y") == null);

        ExecutionChain two = ExecutionChain.root(2, 128);
        ExecutionChain d2 = two.derive("x").derive("y");
        check("max-depth=2 允许两层", d2 != null && d2.depth() == 2);
        check("max-depth=2 第三层被拦截", d2.derive("z") == null);
    }

    // ------------------------------------------------------------------
    // 预算
    // ------------------------------------------------------------------

    private static void sharedBudget() {
        ExecutionChain root = ExecutionChain.root(2, 3);
        check("预算可扣到 0", root.consume() && root.consume() && root.consume());
        check("预算耗尽后拒绝", !root.consume());
        check("剩余预算归零", root.remainingBudget() == 0);

        ExecutionChain other = ExecutionChain.root(2, 2);
        ExecutionChain node = other.enter("a@melee_attack");
        ExecutionChain derived = node.derive("a@melee_attack:damage");
        check("子节点共享预算", node.consume());
        check("派生链共享预算", derived.consume());
        check("共享预算耗尽后一并拒绝", !derived.consume() && !node.consume());

        ExecutionChain independent = ExecutionChain.root(2, 2);
        check("不同链的预算互不影响", independent.consume());
    }

    private static void crossThreadBudget() throws RuntimeException {
        ExecutionChain root = ExecutionChain.root(2, 10);
        Thread worker = new Thread(() -> {
            for (int i = 0; i < 10; i++) {
                root.consume();
            }
        });
        worker.start();
        try {
            worker.join(5_000);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        check("跨线程扣减后预算为 0", root.remainingBudget() == 0);
        check("跨线程扣减后主线程同样被拒绝", !root.consume());
    }

    // ------------------------------------------------------------------
    // 线程上下文
    // ------------------------------------------------------------------

    private static void contextScope() {
        check("初始无当前链", ChainContext.current() == null);

        ExecutionChain root = ExecutionChain.root(2, 128);
        boolean[] inside = {false};
        Object marker = ChainContext.call(root, () -> {
            inside[0] = ChainContext.current() == root;
            return "value";
        });
        check("作用域内可见当前链", inside[0]);
        check("作用域可返回值", "value".equals(marker));
        check("作用域结束即释放", ChainContext.current() == null);

        ExecutionChain inner = root.enter("a@melee_attack");
        ChainContext.run(root, () -> ChainContext.run(inner, () -> {
            check("嵌套以最内层为准", ChainContext.current() == inner);
        }));
        check("嵌套结束后完全释放", ChainContext.current() == null);

        boolean[] restored = {false};
        ChainContext.run(root, () -> {
            ChainContext.run(inner, () -> {
            });
            restored[0] = ChainContext.current() == root;
        });
        check("内层结束后恢复外层", restored[0]);
    }

    private static void derivedScopeNesting() {
        ExecutionChain root = ExecutionChain.root(2, 128);
        ExecutionChain first = root.derive("first");
        ExecutionChain second = first.derive("second");

        check("初始无衍生标记", ChainContext.derived() == null);

        try (ChainContext.Scope ignored = ChainContext.derivedScope(first)) {
            check("衍生标记在作用域内可见", ChainContext.derived() == first);
            try (ChainContext.Scope nested = ChainContext.derivedScope(second)) {
                check("嵌套作用域取最内层", ChainContext.derived() == second);
            }
            check("内层关闭后回到外层", ChainContext.derived() == first);
        }
        check("作用域结束清理标记", ChainContext.derived() == null);

        try (ChainContext.Scope empty = ChainContext.derivedScope(null)) {
            check("空作用域不产生标记", ChainContext.derived() == null);
        }
        check("关闭空作用域不抛异常", true);
    }

    private static void scopeReleasedOnException() {
        ExecutionChain root = ExecutionChain.root(2, 128);

        try {
            ChainContext.run(root, () -> {
                throw new IllegalStateException("boom");
            });
        } catch (IllegalStateException expected) {
            // 预期
        }
        check("异常后当前链被释放", ChainContext.current() == null);

        try (ChainContext.Scope ignored = ChainContext.derivedScope(root.derive("x"))) {
            throw new IllegalStateException("boom");
        } catch (IllegalStateException expected) {
            // 预期
        }
        check("异常后衍生标记被释放", ChainContext.derived() == null);
    }

    // ------------------------------------------------------------------
    // 配置兜底
    // ------------------------------------------------------------------

    private static void rootClampsConfig() {
        ExecutionChain negative = ExecutionChain.root(-5, 0);
        check("负深度夹到 0", negative.maxDepth() == 0 && !negative.canDerive());
        check("预算至少为 1", negative.consume() && !negative.consume());

        ExecutionChain huge = ExecutionChain.root(999, 999_999);
        check("深度上限夹到 16", huge.maxDepth() == 16);
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("  ok   " + name);
        } else {
            failures.add(name);
            System.out.println("  FAIL " + name);
        }
    }
}
