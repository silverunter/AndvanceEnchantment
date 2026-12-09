package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;

public final class TargetDistanceCondition implements EnchantCondition {
    @Override public String id() { return "target-distance"; }
    @Override public boolean test(EffectContext context, Args args) {
        if (context.victim() == null || context.player() == null
                || !context.player().getWorld().equals(context.victim().getWorld())) return false;
        double min = Math.clamp(args.number("min", 0), 0, 128);
        double max = Math.clamp(args.number("max", 128), 0, 128);
        double distanceSq = context.player().getLocation().distanceSquared(context.victim().getLocation());
        return distanceSq >= min * min && distanceSq <= max * max;
    }
}
