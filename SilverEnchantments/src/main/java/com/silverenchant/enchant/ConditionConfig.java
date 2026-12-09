package com.silverenchant.enchant;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 一条条件配置，例如：
 * <pre>
 * - id: chance
 *   chance: "0.1 * %level%"
 * </pre>
 */
public record ConditionConfig(String id, boolean inverted, Map<String, Object> args,
                              List<ConditionConfig> children) {

    public ConditionConfig {
        args = Map.copyOf(args);
        children = List.copyOf(children);
    }

    public ConditionConfig(String id, boolean inverted, Map<String, Object> args) {
        this(id, inverted, args, List.of());
    }

    public static boolean isGroup(String id) {
        return "all".equals(id) || "any".equals(id) || "not".equals(id);
    }

    public boolean containsAny(java.util.Set<String> ids) {
        return anyMatching(node -> ids.contains(node.id()));
    }

    /** Includes this node; used for planning before deferred conditions can execute. */
    public boolean anyMatching(java.util.function.Predicate<ConditionConfig> predicate) {
        if (predicate.test(this)) return true;
        for (ConditionConfig child : children) {
            if (child.anyMatching(predicate)) return true;
        }
        return false;
    }

    public static ConditionConfig of(Map<?, ?> raw) {
        String id = asString(raw.get("id"), "");
        boolean inverted = asBoolean(raw.get("invert"), false);
        Map<String, Object> args = new java.util.HashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            String key = String.valueOf(entry.getKey());
            if (key.equals("id") || key.equals("invert")) {
                continue;
            }
            args.put(key.toLowerCase(Locale.ROOT), entry.getValue());
        }
        return new ConditionConfig(id.toLowerCase(Locale.ROOT), inverted, Map.copyOf(args));
    }

    /**
     * 兼容 {@code conditions: [chance]} 这种只写 id 的简写。
     */
    public static ConditionConfig of(String id) {
        return new ConditionConfig(id.toLowerCase(Locale.ROOT), false, Map.of());
    }

    public static List<ConditionConfig> parseList(Object raw) {
        List<ConditionConfig> result = new java.util.ArrayList<>();
        if (!(raw instanceof List<?> list)) {
            return result;
        }
        for (Object element : list) {
            if (element instanceof Map<?, ?> map) {
                result.add(of(map));
            } else if (element instanceof String text) {
                result.add(of(text));
            }
        }
        return result;
    }

    private static String asString(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private static boolean asBoolean(Object value, boolean fallback) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String text) {
            return Boolean.parseBoolean(text);
        }
        return fallback;
    }
}
