package com.silverenchant.targeting;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 目标选择方式。
 *
 * <p>前三种是「单点」选择：直接取上下文里现成的实体，不做任何过滤，
 * 因此老配置（{@code target: victim} / {@code target: self}）的行为完全不变。
 * 后两种是「空间」选择：以事件发生位置为圆心扫描已加载区块内的实体。</p>
 */
public enum TargetKind {

    /** 附魔持有者自己。 */
    SELF("self"),
    /** 事件中的对方：近战/击杀是受害者，受击时是自己（保持 v2.0 的语义）。 */
    VICTIM("victim"),
    /** 造成这次事件的实体：近战时就是自己，受击时是攻击者。 */
    ATTACKER("attacker"),
    /** 半径内最近的目标。 */
    NEAREST("nearest"),
    /** 半径内全部符合条件的实体。 */
    RADIUS("radius");

    private final String id;

    TargetKind(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    /** 是否需要扫描周围实体。 */
    public boolean spatial() {
        return this == NEAREST || this == RADIUS;
    }

    /** 解析配置值，未知返回 {@code null}（别名：me→self，target/hit→victim，all/area→radius）。 */
    public static TargetKind parse(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "self", "me", "owner" -> SELF;
            case "victim", "target", "hit", "other" -> VICTIM;
            case "attacker", "source", "damager" -> ATTACKER;
            case "nearest", "closest" -> NEAREST;
            case "radius", "all", "area", "nearby" -> RADIUS;
            default -> null;
        };
    }

    public static Set<String> names() {
        Set<String> names = new LinkedHashSet<>();
        for (TargetKind kind : values()) {
            names.add(kind.id);
        }
        return names;
    }
}
