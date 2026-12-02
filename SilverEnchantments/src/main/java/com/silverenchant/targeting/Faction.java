package com.silverenchant.targeting;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 阵营过滤：只对「空间选择」生效（显式指定 victim / self 时不套用任何过滤）。
 *
 * <p>「同阵营」的判定是同一条计分板队伍；没有队伍的一律算敌人。</p>
 */
public enum Faction {

    ANY("any"),
    ALLY("ally"),
    ENEMY("enemy");

    private final String id;

    Faction(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static Faction parse(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "any", "all", "*" -> ANY;
            case "ally", "allies", "team", "friendly" -> ALLY;
            case "enemy", "enemies", "hostile", "other" -> ENEMY;
            default -> null;
        };
    }

    public static Set<String> names() {
        Set<String> names = new LinkedHashSet<>();
        for (Faction faction : values()) {
            names.add(faction.id);
        }
        return names;
    }
}
