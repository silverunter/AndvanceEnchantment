package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;

public final class SetLocalEffect implements EnchantEffect {
    @Override public String id() { return "set_local"; }

    @Override public void execute(EffectContext context, Args args) {
        String name = args.string("name", "");
        double value = args.number("value", Double.NaN);
        if (!name.isEmpty() && Double.isFinite(value)) context.setLocal(name, value);
    }
}
