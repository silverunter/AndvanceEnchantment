package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import com.silverenchant.effect.EffectSupport;

public final class CleanseSelfEffect implements EnchantEffect {
    @Override public String id() { return "cleanse_self"; }
    @Override public void execute(EffectContext context, Args args) {
        var type = EffectSupport.potion(args.string("effect", ""));
        if (type != null && context.player() != null && context.player().hasPotionEffect(type)) {
            context.player().removePotionEffect(type);
        }
    }
}
