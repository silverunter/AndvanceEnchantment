package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import com.silverenchant.state.Scope;
import com.silverenchant.state.StateArgs;

/**
 * 累加状态数值：连击层数、计数、充能都走这一个效果。
 *
 * <pre>
 * - id: state_add
 *   triggers: [melee_attack]
 *   key: combo
 *   scope: pair
 *   amount: 1
 *   max: "2 + %level%"
 *   duration: 4
 * </pre>
 *
 * <p>{@code amount} 允许为负，减到 0 以下条目即被删除，因此「消耗层数」不需要额外效果。</p>
 */
public final class StateAddEffect implements EnchantEffect {

    @Override
    public String id() {
        return "state_add";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        String key = args.string("key", "").trim();
        if (key.isEmpty()) {
            context.warn("state_add 缺少 key");
            return;
        }
        Scope scope = StateArgs.scope(args, context);
        double amount = args.number("amount", 1);
        double max = args.number("max", 0);
        long duration = context.plugin().states().ticks(args.number("duration", 0));

        double value = context.addState(scope, key, amount, max, duration);
        if (context.plugin().config().debug()) {
            context.debug("状态 " + scope.id() + "/" + key + " + " + amount
                    + (max > 0 ? "（上限 " + max + "）" : "") + " → " + value);
        }
    }

}
