package com.silverenchant.state;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;

/**
 * 效果与条件共用的参数解析。
 */
public final class StateArgs {

    private StateArgs() {
    }

    /**
     * 读取 {@code scope} 参数。
     *
     * <p>未知值在加载期就会被 {@code ArgSchemas} 拦下，这里只是运行时兜底：
     * 记一条警告并按 {@code player} 处理，避免一条写错的配置把整条效果链悄悄关掉。</p>
     */
    public static Scope scope(Args args, EffectContext context) {
        String raw = args.string("scope", "player");
        Scope parsed = Scope.parse(raw);
        if (parsed != null) {
            return parsed;
        }
        context.warn("未知作用域 '" + raw + "'，已按 player 处理");
        return Scope.PLAYER;
    }
}
