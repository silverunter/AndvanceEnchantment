package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.Location;

public final class LightningEffect implements EnchantEffect {

    @Override
    public String id() {
        return "lightning";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        Location location = context.location();
        boolean effectOnly = args.bool("effect-only", true);
        // 真实闪电会伤及周围实体，必须走衍生链路；超限时自动降级为纯效果
        context.strikeLightning(!effectOnly);

        double damage = args.number("damage", 0);
        if (damage > 0) {
            context.damage(context.victim(), damage);
        }
    }
}
