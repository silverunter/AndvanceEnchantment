package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import com.silverenchant.state.Scope;
import com.silverenchant.state.StateArgs;

/**
 * 直接把状态写成指定值（0 等价于清除）。用于「重置连击」「标记已触发」这类语义。
 */
public final class StateSetEffect implements EnchantEffect {

    @Override
    public String id() {
        return "state_set";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        String key = args.string("key", "").trim();
        if (key.isEmpty()) {
            context.warn("state_set 缺少 key");
            return;
        }
        Scope scope = StateArgs.scope(args, context);
        double value = args.number("value", 0);
        long duration = context.plugin().states().ticks(args.number("duration", 0));

        double stored = context.setState(scope, key, value, duration);
        if (context.plugin().config().debug()) {
            context.debug("状态 " + scope.id() + "/" + key + " = " + stored);
        }
    }
}
