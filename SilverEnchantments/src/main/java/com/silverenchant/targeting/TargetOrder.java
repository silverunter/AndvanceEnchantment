package com.silverenchant.targeting;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 空间选择的排序规则。
 *
 * <p>每种规则最后都会再按实体 ID 兜底比较，保证同一批实体在任意遍历顺序下
 * 得到同样的结果（服务端返回实体的顺序并不固定）。</p>
 */
public enum TargetOrder {

    /** 由近到远。 */
    NEAREST("nearest"),
    /** 由远到近（用来做「优先打远处的」或反向筛选）。 */
    FARTHEST("farthest"),
    /** 血量由低到高（补刀）。 */
    HEALTH("health"),
    /** 血量由高到低（集火最硬的）。 */
    HEALTH_DESC("health-desc");

    private final String id;

    TargetOrder(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static TargetOrder parse(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "nearest", "distance", "closest", "near" -> NEAREST;
            case "farthest", "far" -> FARTHEST;
            case "health", "hp", "lowest-health" -> HEALTH;
            case "health-desc", "hp-desc", "highest-health" -> HEALTH_DESC;
            default -> null;
        };
    }

    public static Set<String> names() {
        Set<String> names = new LinkedHashSet<>();
        for (TargetOrder order : values()) {
            names.add(order.id);
        }
        return names;
    }
}
