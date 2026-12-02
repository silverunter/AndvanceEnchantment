package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import com.silverenchant.targeting.TargetSpec;
import org.bukkit.entity.LivingEntity;

public final class IgniteEffect implements EnchantEffect {

    @Override
    public String id() {
        return "ignite";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        TargetSpec spec = TargetSpec.parse(args, TargetSpec.victim());
        int ticks = Math.max(1, args.integer("ticks", 60));
        for (LivingEntity target : context.targets(spec)) {
            if (target.isDead()) {
                continue;
            }
            target.setFireTicks(Math.max(target.getFireTicks(), ticks));
        }
    }
}
