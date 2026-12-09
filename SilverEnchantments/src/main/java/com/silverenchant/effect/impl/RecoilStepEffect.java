package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;

public final class RecoilStepEffect implements EnchantEffect {
    @Override public String id() { return "recoil_step"; }
    @Override public void execute(EffectContext context, Args args) {
        var actor = context.player();
        if (actor == null || actor.isDead()) return;
        var backwards = actor.getLocation().getDirection().setY(0);
        if (backwards.lengthSquared() < 1.0e-5) return;
        double strength = Math.clamp(args.number("strength", 0.2), 0, 0.35);
        var result = actor.getVelocity().add(backwards.normalize().multiply(-strength));
        if (result.lengthSquared() <= 1.5 * 1.5) actor.setVelocity(result);
    }
}
