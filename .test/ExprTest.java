import com.silverenchant.diagnostics.RandomSource;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.expression.ExpressionException;
import com.silverenchant.expression.Expressions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * R3 离线回归测试：表达式语义与变量表缓存。
 *
 * <p>不依赖 Paper 服务端。重点是「优化后结果与原实现完全一致」这件事要有断言背书，
 * 而不是只有一句口头承诺；除零 / NaN / Infinity 的约定也在这里固定下来。</p>
 *
 * 运行：.test/run-tests.sh
 */
public final class ExprTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<>();

    public static void main(String[] args) {
        arithmetic();
        functions();
        placeholders();
        nonFiniteConvention();
        formatting();
        variablesCache();
        randomBinding();
        resolveTextConsistency();
        shippedExpressions();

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
    }

    // ------------------------------------------------------------------
    // 算术与优先级
    // ------------------------------------------------------------------

    private static void arithmetic() {
        System.out.println("[算术]");
        Map<String, Double> none = Map.of();

        check("加减乘除优先级", value("1 + 2 * 3", none) == 7);
        check("括号优先", value("(1 + 2) * 3", none) == 9);
        check("减号为左结合", value("10 - 3 - 2", none) == 5);
        check("除号为左结合", value("100 / 5 / 2", none) == 10);
        check("一元负号", value("-3 + 1", none) == -2);
        check("连续一元负号", value("--3", none) == 3);
        check("幂为右结合", value("2 ^ 3 ^ 2", none) == 512);
        check("幂优先于乘", value("2 * 3 ^ 2", none) == 18);
        check("取模", value("7 % 3", none) == 1);
        check("小数运算", close(value("0.1 + 0.2", none), 0.3));
        check("空白不影响结果", value("  1   +\t2  ", none) == 3);
    }

    private static void functions() {
        System.out.println("[函数]");
        Map<String, Double> none = Map.of();

        check("abs", value("abs(-2.5)", none) == 2.5);
        check("floor", value("floor(2.9)", none) == 2);
        check("ceil", value("ceil(2.1)", none) == 3);
        check("round 半值向上", value("round(2.5)", none) == 3);
        check("sqrt", value("sqrt(9)", none) == 3);
        check("pow", value("pow(2, 10)", none) == 1024);
        check("min 双参数", value("min(3, 5)", none) == 3);
        check("max 双参数", value("max(3, 5)", none) == 5);
        check("min 三参数", value("min(4, 2, 9)", none) == 2);
        check("max 三参数", value("max(4, 2, 9)", none) == 9);
        check("min 与表达式参数", value("min(1 + 1, 3 * 1)", none) == 2);
        check("clamp 下界", value("clamp(-5, 0, 10)", none) == 0);
        check("clamp 上界", value("clamp(50, 0, 10)", none) == 10);
        check("clamp 区间内", value("clamp(5, 0, 10)", none) == 5);
        check("常量 pi", close(value("pi", none), Math.PI));
        check("常量 e", close(value("e", none), Math.E));
        check("函数名大小写不敏感", value("ABS(-1)", none) == 1);

        check("min() 空参数被拒绝", throwsExpression(() -> value("min()", none)));
        check("未知函数被拒绝", throwsExpression(() -> value("nope(1)", none)));
        check("缺右括号被拒绝", throwsExpression(() -> value("max(1, 2", none)));
        check("多余字符被拒绝", throwsExpression(() -> value("1 +", none)));
    }

    // ------------------------------------------------------------------
    // 占位符
    // ------------------------------------------------------------------

    private static void placeholders() {
        System.out.println("[占位符]");
        EnchantDefinition definition = definition("life_steal", 3,
                Map.of("percent", "5 * %level%"));

        check("内置 level", close(definition.evaluate("%level% * 2", 3), 6));
        check("内置 max_level", close(definition.evaluate("%max_level%", 3), 3));
        check("自定义占位符", close(definition.evaluate("%percent%", 3), 15));
        check("占位符参与运算", close(definition.evaluate("%percent% / 100", 3), 0.15));
        check("不同等级得到不同占位符",
                !close(definition.evaluate("%percent%", 1), definition.evaluate("%percent%", 2)));

        EnchantDefinition nested = definition("nested", 5,
                Map.of("base", "2 * %level%", "total", "%base% + 1"));
        check("占位符引用占位符", close(nested.evaluate("%total%", 4), 9));

        check("未知占位符抛异常", throwsExpression(() -> definition.evaluate("%nope%", 1)));
        check("单个百分号按取模处理", close(value("10 % 3", Map.of()), 1));
    }

    // ------------------------------------------------------------------
    // 非有限数约定
    // ------------------------------------------------------------------

    private static void nonFiniteConvention() {
        System.out.println("[非有限数]");
        Map<String, Double> none = Map.of();

        double positiveInfinity = value("1 / 0", none);
        check("正数除零得到 +Infinity", Double.isInfinite(positiveInfinity) && positiveInfinity > 0);
        double negativeInfinity = value("-1 / 0", none);
        check("负数除零得到 -Infinity", Double.isInfinite(negativeInfinity) && negativeInfinity < 0);
        check("零除零得到 NaN", Double.isNaN(value("0 / 0", none)));
        check("对零取模得到 NaN", Double.isNaN(value("5 % 0", none)));
        check("负数开方得到 NaN", Double.isNaN(value("sqrt(-1)", none)));

        // 运行期口径：非有限值一律按兜底值处理，不把 Infinity 带进伤害计算
        check("finite 保留正常值", Expressions.finite(2.5, 0) == 2.5);
        check("finite 替换 Infinity", Expressions.finite(positiveInfinity, 0) == 0);
        check("finite 替换 -Infinity", Expressions.finite(negativeInfinity, 7) == 7);
        check("finite 替换 NaN", Expressions.finite(Double.NaN, 7) == 7);
        check("finite 兜底值可以是小数", Expressions.finite(Double.NaN, 0.25) == 0.25);

        // 加载期口径：非有限的参数值会被 EnchantLoader 拒绝（见 LoadTest 的 nonFiniteExpressionRejected）
        check("校验入口仍能看到原始非有限值",
                !Double.isFinite(definition("probe", 3, Map.of()).evaluate("1 / 0", 1)));
    }

    private static void formatting() {
        System.out.println("[格式化]");
        check("整数不带小数点", "3".equals(Expressions.format(3.0)));
        check("保留小数", "2.5".equals(Expressions.format(2.5)));
        check("最多三位小数", "0.333".equals(Expressions.format(1.0 / 3.0)));
        check("去掉末尾零", "1.5".equals(Expressions.format(1.5000)));
        check("Infinity 输出 0", "0".equals(Expressions.format(Double.POSITIVE_INFINITY)));
        check("NaN 输出 0", "0".equals(Expressions.format(Double.NaN)));
        check("负零视为整数", "0".equals(Expressions.format(-0.0)));
    }

    // ------------------------------------------------------------------
    // 变量表缓存
    // ------------------------------------------------------------------

    private static void variablesCache() {
        System.out.println("[变量表]");
        EnchantDefinition definition = definition("explosion", 3, Map.of(
                "chance", "12 * %level%",
                "power", "0.5 + 0.5 * %level%",
                "damage", "1.5 * %level%"));

        Map<String, Double> first = definition.variables(3);
        Map<String, Double> second = definition.variables(3);
        check("同等级重复调用值一致", first.get("power").equals(second.get("power"))
                && first.get("damage").equals(second.get("damage")));
        check("变量表含 level", first.get("level") == 3.0);
        check("变量表含 max_level", first.get("max_level") == 3.0);
        check("变量表含全部占位符", first.keySet().containsAll(List.of("chance", "power", "damage")));
        check("不同等级重新解析", definition.variables(1).get("damage") == 1.5
                && definition.variables(2).get("damage") == 3.0);

        EnchantDefinition override = definition("override", 3, Map.of("level", "99"));
        check("同名占位符覆盖内置 level", override.variables(1).get("level") == 99.0);

        EnchantDefinition broken = definition("broken", 3, Map.of(
                "good", "1 + %level%",
                "bad", "%missing% + 1"));
        Map<String, Double> values = broken.variables(2);
        check("坏占位符按 0 处理", values.get("bad") == 0.0);
        check("好占位符不受影响", values.get("good") == 3.0);

        EnchantDefinition plain = definition("plain", 2, Map.of());
        check("无占位符也能求值", plain.evaluate("1 + 1", 2) == 2);
        check("越界等级仍可求值", plain.variables(9).get("level") == 9.0);
    }

    private static void randomBinding() {
        System.out.println("[随机绑定]");
        EnchantDefinition plain = definition("plain", 3, Map.of("num", "1 + %level%"));

        RandomSource.seed(4242);
        double expected = RandomSource.nextDouble();

        RandomSource.seed(4242);
        plain.variables(1);
        check("未引用 random 时不消耗随机数", RandomSource.nextDouble() == expected);

        Map<String, Double> values = plain.variables(1);
        double firstSample = values.get("random");
        double secondSample = values.get("random");
        check("同一变量表内 random 稳定", firstSample == secondSample);
        check("random 落在 [0,1)", firstSample >= 0 && firstSample < 1);
        check("不同变量表重新取样", plain.variables(1).get("random") != firstSample);

        EnchantDefinition bound = definition("bound", 3, Map.of("roll", "%random% * 100"));
        check("占位符可用 random", bound.evaluate("%roll%", 2) >= 0
                && bound.evaluate("%roll%", 2) < 100);
        RandomSource.seed(0);
    }

    private static void resolveTextConsistency() {
        System.out.println("[文本]");
        EnchantDefinition definition = definition("life_steal", 3,
                Map.of("percent", "5 * %level%"));

        String text = definition.resolveText("造成 %percent%% 的伤害，等级 %level%/%max_level%", 2);
        check("占位符被替换", text.contains("10%"));
        check("等级被替换", text.contains("等级 2/3"));
        check("文本与变量表取值一致",
                definition.resolveText("%percent%", 2).equals(
                        Expressions.format(definition.variables(2).get("percent"))));
        check("转义百分号", definition.resolveText("100%%", 1).equals("100%"));
    }

    // ------------------------------------------------------------------
    // 随包配置的表达式结果
    // ------------------------------------------------------------------

    private static void shippedExpressions() {
        System.out.println("[随包表达式]");
        EnchantDefinition explosion = definition("explosion", 3, Map.of(
                "chance", "12 * %level%",
                "power", "0.5 + 0.5 * %level%",
                "damage", "1.5 * %level%"));

        check("1 级爆炸伤害", explosion.evaluate("%damage%", 1) == 1.5);
        check("3 级爆炸伤害", explosion.evaluate("%damage%", 3) == 4.5);
        check("3 级爆炸范围", explosion.evaluate("%power%", 3) == 2.0);
        check("3 级触发概率", explosion.evaluate("%chance% / 100", 3) == 0.36);
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private static EnchantDefinition definition(String id, int maxLevel, Map<String, String> placeholders) {
        return EnchantDefinition.builder(id)
                .maxLevel(maxLevel)
                .placeholders(new LinkedHashMap<>(placeholders))
                .build();
    }

    private static double value(String source, Map<String, Double> variables) {
        return Expressions.evaluate(source, variables);
    }

    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) < 1.0E-9;
    }

    private static boolean throwsExpression(Runnable action) {
        try {
            action.run();
            return false;
        } catch (ExpressionException exception) {
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("  ok   " + name);
        } else {
            failures.add(name);
            System.out.println("  FAIL " + name);
        }
    }

    private ExprTest() {
    }
}
