package com.silverenchant.effect;

import com.silverenchant.expression.Expressions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 效果/条件参数读取器：数值参数既可以直接写数字，也可以写表达式（支持 {@code %level%}）。
 */
public final class Args {

    /**
     * 非有限结果（除零得到 Infinity、0/0 得到 NaN）只提示一次，
     * 避免一个坏参数在每次命中时刷屏。
     */
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private final Map<String, Object> values;
    private final EffectContext context;

    public Args(Map<String, Object> values, EffectContext context) {
        this.values = values;
        this.context = context;
    }

    /** 参数所属的上下文，供参数解析器做告警与表达式求值。 */
    public EffectContext context() {
        return context;
    }

    public double number(String key, double fallback) {
        Object value = values.get(key.toLowerCase(Locale.ROOT));
        if (value == null) {
            return fallback;
        }
        if (value instanceof Number number) {
            return Expressions.finite(number.doubleValue(), fallback);
        }
        String raw = String.valueOf(value).trim();
        if (raw.isEmpty()) {
            return fallback;
        }
        try {
            double result = Expressions.evaluate(raw, context.variables());
            // 除零得到 Infinity、0/0 得到 NaN，直接参与伤害计算会污染整条效果链
            return Double.isFinite(result) ? result : nonFinite(key, raw, fallback);
        } catch (RuntimeException exception) {
            context.warn("参数 " + key + " 的表达式无效: " + raw + " (" + exception.getMessage() + ")");
            return fallback;
        }
    }

    private double nonFinite(String key, String raw, double fallback) {
        if (WARNED.add(context.enchant().id() + "/" + key)) {
            context.warn("参数 " + key + " 的结果不是有限数（" + raw + "），按 " + fallback + " 处理");
        }
        return fallback;
    }

    private static final java.util.regex.Pattern LOCAL_REFERENCE =
            java.util.regex.Pattern.compile("%local_([a-z][a-z0-9_]{0,47})%");

    public static String localReference(Object value) {
        if (!(value instanceof String text)) return null;
        var match = LOCAL_REFERENCE.matcher(text.trim());
        return match.matches() ? match.group(1) : null;
    }

    public double numberOrLocal(String key, double fallback) {
        String name = localReference(values.get(key.toLowerCase(Locale.ROOT)));
        if (name == null) return number(key, fallback);
        Double assigned = context.local(name);
        if (assigned != null) return assigned;
        if (context.enchant() != null && context.variables().containsKey("local_" + name)) {
            return number(key, fallback);
        }
        if (context.enchant() != null && WARNED.add(context.enchant().id() + "/missing-local/" + name)) {
            context.warn("Skipped effect: unassigned local variable " + name);
        }
        return Double.NaN;
    }

    public double number(String key) {
        return number(key, 0);
    }

    public int integer(String key, int fallback) {
        return (int) Math.floor(number(key, fallback));
    }

    public int integer(String key) {
        return integer(key, 0);
    }

    public String string(String key, String fallback) {
        Object value = values.get(key.toLowerCase(Locale.ROOT));
        return value == null ? fallback : String.valueOf(value);
    }

    public boolean bool(String key, boolean fallback) {
        Object value = values.get(key.toLowerCase(Locale.ROOT));
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        return Boolean.parseBoolean(String.valueOf(value));
    }

    public boolean bool(String key) {
        return bool(key, false);
    }

    public List<String> list(String key) {
        Object value = values.get(key.toLowerCase(Locale.ROOT));
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            List<String> result = new ArrayList<>(list.size());
            for (Object element : list) {
                result.add(String.valueOf(element));
            }
            return result;
        }
        String raw = String.valueOf(value);
        if (raw.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String part : raw.split(",")) {
            if (!part.isBlank()) {
                result.add(part.trim());
            }
        }
        return result;
    }

    public boolean has(String key) {
        return values.containsKey(key.toLowerCase(Locale.ROOT));
    }
}
