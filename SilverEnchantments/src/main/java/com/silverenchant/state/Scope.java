package com.silverenchant.state;

import java.util.Locale;

/**
 * 状态的归属范围。
 *
 * <p>范围决定了一旦「谁」变了，状态要不要跟着换：</p>
 * <ul>
 *   <li>{@link #PLAYER}：跟着玩家走，换目标、换武器都不重置（连击层数、整体冷却）</li>
 *   <li>{@link #ITEM}：跟着物品走，换手不重置，但退出登录仍然保留（充能、物品标记）</li>
 *   <li>{@link #TARGET}：跟着被打的目标走（对某类目标的累计）</li>
 *   <li>{@link #PAIR}：玩家 + 目标，换目标即隔离（对每个目标的连击计数、处决窗口）</li>
 * </ul>
 */
public enum Scope {

    PLAYER,
    ITEM,
    TARGET,
    PAIR;

    /**
     * 解析配置里的作用域名，大小写不敏感。
     *
     * @return 未知名称返回 {@code null}，由调用方决定是报错还是回退
     */
    public static Scope parse(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "player" -> PLAYER;
            case "item" -> ITEM;
            case "target" -> TARGET;
            case "pair" -> PAIR;
            default -> null;
        };
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
