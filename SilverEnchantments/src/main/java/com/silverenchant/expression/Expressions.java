package com.silverenchant.expression;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Expressions {

    private static final Map<String, Expression> CACHE = new ConcurrentHashMap<>();

    private Expressions() {
    }

    public static double evaluate(String source, Map<String, Double> variables) {
        if (source == null || source.isBlank()) {
            throw new ExpressionException("表达式不能为空");
        }
        String key = source.trim();
        Expression expression = CACHE.computeIfAbsent(key, Expression::compile);
        return expression.evaluate(variables);
    }

    public static double evaluate(String source, Map<String, Double> variables, double fallback) {
        try {
            return evaluate(source, variables);
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    /**
     * 把非有限结果（{@code Infinity}、{@code NaN}）替换成兜底值。
     *
     * <p>除零在 IEEE-754 下会得到 {@code Infinity}（{@code 0/0} 得到 {@code NaN}），
     * 直接拿去算伤害会把整条效果链污染成无效数值。约定：
     * <ul>
     *   <li>加载期：非有限的参数值直接判为配置错误，拒绝加载；</li>
     *   <li>运行期：来自运行数据的表达式（例如占位符为 0）按兜底值处理，并只提示一次。</li>
     * </ul>
     */
    public static double finite(double value, double fallback) {
        return Double.isFinite(value) ? value : fallback;
    }

    /**
     * 数值格式化：整数不带小数点，其余最多保留三位小数，非有限值输出 0。
     */
    public static String format(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "0";
        }
        if (Math.abs(value - Math.rint(value)) < 1.0E-6) {
            return String.valueOf((long) Math.rint(value));
        }
        String text = String.format(Locale.ROOT, "%.3f", value);
        text = text.replaceAll("0+$", "");
        if (text.endsWith(".")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }
}
