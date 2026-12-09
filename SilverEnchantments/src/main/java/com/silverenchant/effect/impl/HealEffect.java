package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import com.silverenchant.targeting.TargetSpec;
import org.bukkit.entity.LivingEntity;

public final class HealEffect implements EnchantEffect {

    @Override
    public String id() {
        return "heal";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        double amount = args.numberOrLocal("amount", 2);
        if (!Double.isFinite(amount) || amount <= 0) {
            return;
        }
        // 默认还是治疗自己；写 target: nearest / radius 就变成群体治疗
        TargetSpec spec = TargetSpec.parse(args, TargetSpec.self());
        for (LivingEntity target : context.targets(spec)) {
            context.heal(target, amount);
        }
    }
}
