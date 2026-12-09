package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EffectSupport;
import com.silverenchant.effect.EnchantEffect;

/** Remove precisely one configured potion effect from the event victim. */
public final class RemovePotionEffect implements EnchantEffect {
    @Override public String id() { return "remove_potion"; }

    @Override public void execute(EffectContext context, Args args) {
        var victim = context.victim();
        if (victim == null || victim.equals(context.player()) || victim.isDead()) return;
        var type = EffectSupport.potion(args.string("effect", ""));
        if (type != null && victim.hasPotionEffect(type)) {
            victim.removePotionEffect(type);
        }
    }
}
