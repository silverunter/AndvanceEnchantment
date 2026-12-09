package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.event.entity.EntityExhaustionEvent;

public final class SprintExhaustionEffect implements EnchantEffect {
    @Override public String id() { return "sprint_exhaustion"; }
    @Override public void execute(EffectContext context, Args args) {
        if (context.event() instanceof EntityExhaustionEvent event
                && event.getExhaustionReason() == EntityExhaustionEvent.ExhaustionReason.SPRINT
                && event.getExhaustion() > 0) {
            event.setExhaustion((float) (event.getExhaustion() * Math.clamp(args.number("multiplier", 1), 0.65, 1)));
        }
    }
}
