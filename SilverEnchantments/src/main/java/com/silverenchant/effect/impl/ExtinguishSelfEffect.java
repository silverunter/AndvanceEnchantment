package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;

public final class ExtinguishSelfEffect implements EnchantEffect {
    @Override public String id() { return "extinguish_self"; }

    @Override public void execute(EffectContext context, Args args) {
        if (context.player() != null && context.player().getFireTicks() > 0) context.player().setFireTicks(0);
    }
}
