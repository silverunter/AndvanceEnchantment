package com.silverenchant.state;

import java.util.Locale;
import java.util.UUID;

/**
 * 一条状态的唯一键：附魔 + 状态名 + 作用域 + 作用域对应的归属者。
 *
 * <p>四种作用域只用得到一部分字段，其余为 {@code null}：</p>
 * <pre>
 * PLAYER  { enchant, name, owner=玩家 }
 * ITEM    { enchant, name, item=物品身份 }
 * TARGET  { enchant, name, target=目标 }
 * PAIR    { enchant, name, owner=玩家, target=目标 }
 * </pre>
 *
 * <p>附魔 ID 与状态名在构造时统一成小写，避免配置里大小写不一致导致同一状态被拆成两条。
 * 该对象不可变，可直接作为 {@link java.util.concurrent.ConcurrentHashMap} 的键。</p>
 */
public record StateKey(String enchant, String name, Scope scope, UUID owner, UUID target, UUID item, UUID partition) {

    public StateKey(String enchant, String name, Scope scope, UUID owner, UUID target, UUID item) {
        this(enchant, name, scope, owner, target, item, null);
    }

    public StateKey inPartition(UUID id) {
        return id == null ? this : new StateKey(enchant, name, scope, owner, target, item, id);
    }

    public StateKey {
        if (enchant == null || name == null || scope == null
                || enchant.isBlank() || name.isBlank()) {
            throw new IllegalArgumentException("状态键缺少附魔 ID、状态名或作用域");
        }
    }

    public static StateKey player(String enchant, String name, UUID owner) {
        return new StateKey(lower(enchant), lower(name), Scope.PLAYER, owner, null, null);
    }

    public static StateKey item(String enchant, String name, UUID item) {
        return new StateKey(lower(enchant), lower(name), Scope.ITEM, null, null, item);
    }

    public static StateKey target(String enchant, String name, UUID target) {
        return new StateKey(lower(enchant), lower(name), Scope.TARGET, null, target, null);
    }

    public static StateKey pair(String enchant, String name, UUID owner, UUID target) {
        return new StateKey(lower(enchant), lower(name), Scope.PAIR, owner, target, null);
    }

    private static String lower(String value) {
        if (value == null) {
            throw new IllegalArgumentException("状态键缺少附魔 ID 或状态名");
        }
        String text = value.trim();
        for (int index = 0; index < text.length(); index++) {
            if (Character.isUpperCase(text.charAt(index))) {
                return text.toLowerCase(Locale.ROOT);
            }
        }
        return text;
    }

    /** 日志用的一行描述，不参与 equals/hashCode。 */
    public String display() {
        StringBuilder builder = new StringBuilder(48);
        builder.append(enchant).append('/').append(name).append('@').append(scope.id());
        if (owner != null) {
            builder.append(" owner=").append(shortId(owner));
        }
        if (target != null) {
            builder.append(" target=").append(shortId(target));
        }
        if (item != null) {
            builder.append(" item=").append(shortId(item));
        }
        return builder.toString();
    }

    private static String shortId(UUID id) {
        String text = id.toString();
        return text.length() <= 8 ? text : text.substring(0, 8);
    }
}
