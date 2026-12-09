package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import io.papermc.paper.event.player.PlayerShieldDisableEvent;

public final class ShieldDisableReduceEffect implements EnchantEffect {
    @Override public String id() { return "shield_disable_reduce"; }
    @Override public void execute(EffectContext context, Args args) {
        if (!(context.event() instanceof PlayerShieldDisableEvent event)) return;
        int current = event.getCooldown();
        int reduction = Math.clamp(args.integer("ticks", 0), 0, 40);
        if (current > 40 && reduction > 0) event.setCooldown(Math.max(40, current - reduction));
    }
}
