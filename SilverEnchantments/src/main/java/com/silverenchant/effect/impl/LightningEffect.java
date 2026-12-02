package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import com.silverenchant.targeting.TargetSpec;
import org.bukkit.entity.LivingEntity;

public final class LightningEffect implements EnchantEffect {

    @Override
    public String id() {
        return "lightning";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        boolean effectOnly = args.bool("effect-only", true);
        // 雷电落点始终是事件位置；target 只控制「额外伤害打谁」
        context.strikeLightning(!effectOnly);

        double damage = args.number("damage", 0);
        if (damage <= 0) {
            return;
        }
        TargetSpec spec = TargetSpec.parse(args, TargetSpec.victim());
        for (LivingEntity target : context.targets(spec)) {
            context.damage(target, damage);
        }
    }
}
