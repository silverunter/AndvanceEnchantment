package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;

public final class WarmSelfEffect implements EnchantEffect {
    @Override public String id() { return "warm_self"; }
    @Override public void execute(EffectContext context, Args args) {
        var player = context.player();
        if (player == null || player.getFreezeTicks() <= 0) return;
        int ticks = Math.clamp(args.integer("ticks", 0), 0, 100);
        player.setFreezeTicks(Math.max(0, player.getFreezeTicks() - ticks));
    }
}
