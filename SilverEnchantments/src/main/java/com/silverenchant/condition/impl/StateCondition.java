package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.state.Scope;
import com.silverenchant.state.StateArgs;

/**
 * 判断某条状态是否落在区间内（含端点）。
 *
 * <pre>
 * conditions:
 *   - id: state
 *     key: combo
 *     scope: pair
 *     min: 3
 * </pre>
 *
 * <p>只写 {@code key} 时默认要求「至少 1 层」。状态关闭或条目不存在时值为 0，
 * 因此 {@code min: 1} 这类判断自然不成立。</p>
 */
public final class StateCondition implements EnchantCondition {

    @Override
    public String id() {
        return "state";
    }

    @Override
    public boolean test(EffectContext context, Args args) {
        String key = args.string("key", "").trim();
        if (key.isEmpty()) {
            return false;
        }
        Scope scope = StateArgs.scope(args, context);
        double value = context.state(scope, key);
        double min = args.number("min", 1);
        double max = args.number("max", Double.MAX_VALUE);
        return value >= min && value <= max;
    }
}
