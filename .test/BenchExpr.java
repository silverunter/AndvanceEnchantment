import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.expression.Expressions;

import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * R3 表达式热路径基准。
 *
 * <p>只测纯 Java 部分（变量表构建、表达式求值、参数读取的复合路径）。
 * Bukkit 的 ItemMeta / 事件派发不在离线范围内，实测口径写在 README。</p>
 *
 * <p>用法：.test/bench.sh（或直接 java -cp ... BenchExpr）</p>
 */
public final class BenchExpr {

    private static final com.sun.management.ThreadMXBean BEAN =
            (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    public static void main(String[] args) {
        warmup();

        EnchantDefinition explosion = EnchantDefinition.builder("explosion")
                .maxLevel(3)
                .placeholders(Map.of(
                        "chance", "12 * %level%",
                        "power", "0.5 + 0.5 * %level%",
                        "damage", "1.5 * %level%"))
                .build();

        EnchantDefinition plain = EnchantDefinition.builder("plain")
                .maxLevel(3)
                .build();

        System.out.println("== R3 表达式基准（单线程，JDK " + System.getProperty("java.version")
                + " / " + System.getProperty("os.name") + "） ==");
        System.out.println(pad("场景") + pad("ns/op") + pad("B/op"));
        System.out.println(repeat('-', 62));

        report("variables(level) 3 个占位符", 200_000, () -> explosion.variables(3));
        report("variables(level) 无占位符", 500_000, () -> plain.variables(3));

        Map<String, Double> cached = explosion.variables(3);
        report("evaluate 纯算术（复用变量表）", 1_000_000,
                () -> Expressions.evaluate("1 + 0.25 * %level%", cached));
        report("evaluate 含占位符（复用变量表）", 1_000_000,
                () -> Expressions.evaluate("%power% * 2", cached));

        // 一个效果的典型开销：power + damage 两个参数 + chance 条件各取一次变量表
        report("效果复合：2 参数 + 1 条件", 200_000, () -> {
            double sum = 0;
            for (int index = 0; index < 3; index++) {
                sum += Expressions.evaluate("%power%", explosion.variables(3));
            }
            return sum;
        });

        report("definition.evaluate（自建变量表）", 200_000,
                () -> explosion.evaluate("%power% * 1.5", 3));

        report("resolveText 折行文本", 100_000,
                () -> explosion.resolveText("造成 %damage% 点伤害，概率 %chance%%", 3));

        // 事件侧：每次原始事件建链 + 每个附魔 enter
        report("ExecutionChain.root", 500_000,
                () -> com.silverenchant.effect.chain.ExecutionChain.root(2, 128));
        com.silverenchant.effect.chain.ExecutionChain root =
                com.silverenchant.effect.chain.ExecutionChain.root(2, 128);
        report("ExecutionChain.enter", 500_000, () -> root.enter("life_steal@melee_attack"));
        report("一次事件：root + 2 enter", 300_000, () -> {
            com.silverenchant.effect.chain.ExecutionChain chain =
                    com.silverenchant.effect.chain.ExecutionChain.root(2, 128);
            com.silverenchant.effect.chain.ExecutionChain first = chain.enter("life_steal@melee_attack");
            return first.enter("explosion@melee_attack");
        });

        // 端到端近似：一次命中 = 建链 + 两个附魔入场 + 一个附魔的 3 次参数求值
        report("一次命中（链 + 1 个附魔）", 200_000, () -> {
            com.silverenchant.effect.chain.ExecutionChain chain =
                    com.silverenchant.effect.chain.ExecutionChain.root(2, 128);
            com.silverenchant.effect.chain.ExecutionChain first = chain.enter("life_steal@melee_attack");
            com.silverenchant.effect.chain.ExecutionChain second = first.enter("explosion@melee_attack");
            double sum = second.remainingBudget();
            for (int index = 0; index < 3; index++) {
                sum += Expressions.evaluate("%power%", explosion.variables(3));
            }
            return sum;
        });

        // 装备读取路径上被省掉的两个原语（离线无法造 ItemStack，只能测原语本身）
        report("new LinkedHashMap<>（空表）", 1_000_000,
                () -> new java.util.LinkedHashMap<String, Integer>());
        report("String.toLowerCase(Locale)", 1_000_000,
                () -> "SilverEnchantments".toLowerCase(java.util.Locale.ROOT));

        // dispatch 里真正遍历的东西：物品自带的附魔（通常 1-3 条），不是全部附魔
        Map<String, Integer> itemEnchants = Map.of("life_steal", 3, "explosion", 2);
        Map<String, EnchantDefinition> byId = Map.of(
                "life_steal", EnchantDefinition.builder("life_steal").maxLevel(3)
                        .effects(List.of(new com.silverenchant.enchant.EffectConfig("life_steal",
                                List.of(com.silverenchant.effect.Trigger.MELEE_ATTACK), List.of(), Map.of())))
                        .build(),
                "explosion", explosion);
        report("dispatch 遍历物品附魔（2 条）", 1_000_000, () -> {
            int hits = 0;
            for (Map.Entry<String, Integer> entry : itemEnchants.entrySet()) {
                EnchantDefinition definition = byId.get(entry.getKey());
                if (definition != null && definition.hasTrigger(
                        com.silverenchant.effect.Trigger.MELEE_ATTACK)) {
                    hits++;
                }
            }
            return hits;
        });

        System.out.println();
        System.out.println("说明：ns/op 为单次调用耗时，B/op 为单次调用在线程内分配的字节数。");
    }

    private static void warmup() {
        EnchantDefinition definition = EnchantDefinition.builder("warmup")
                .maxLevel(3)
                .placeholders(Map.of("a", "1 + %level%"))
                .build();
        for (int round = 0; round < 5; round++) {
            for (int index = 0; index < 50_000; index++) {
                definition.variables(3);
                Expressions.evaluate("%a% * 2", definition.variables(3));
            }
        }
    }

    private interface Body {
        Object run();
    }

    private static void report(String name, int iterations, Body body) {
        // 三轮取中位数，减少 JIT / GC 抖动
        double bestNs = Double.MAX_VALUE;
        long bestBytes = 0;
        for (int round = 0; round < 3; round++) {
            long bytesBefore = BEAN.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            for (int index = 0; index < iterations; index++) {
                body.run();
            }
            long elapsed = System.nanoTime() - start;
            long bytes = BEAN.getCurrentThreadAllocatedBytes() - bytesBefore;
            double ns = (double) elapsed / iterations;
            if (ns < bestNs) {
                bestNs = ns;
                bestBytes = bytes / iterations;
            }
        }
        System.out.println(pad(name) + pad(String.format("%.1f", bestNs)) + pad(String.valueOf(bestBytes)));
    }

    private static String pad(String text) {
        StringBuilder builder = new StringBuilder(text);
        int width = 34;
        // 中文按 2 列宽估算，保证表格不错位
        int display = 0;
        for (int index = 0; index < text.length(); index++) {
            display += text.charAt(index) > 0x2E80 ? 2 : 1;
        }
        while (display < width) {
            builder.append(' ');
            display++;
        }
        return builder.toString();
    }

    private static String repeat(char c, int count) {
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < count; index++) {
            builder.append(c);
        }
        return builder.toString();
    }

    private BenchExpr() {
    }
}
