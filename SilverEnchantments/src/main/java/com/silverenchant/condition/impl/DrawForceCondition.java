package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import org.bukkit.event.entity.EntityShootBowEvent;

public final class DrawForceCondition implements EnchantCondition {
    @Override public String id() { return "draw-force"; }
    @Override public boolean test(EffectContext context, Args args) {
        if (!(context.event() instanceof EntityShootBowEvent event) || context.item() == null
                || context.item().getType() != org.bukkit.Material.BOW) return false;
        // Paper 1.21.4 passes the launch speed (up to 3.0 for a bow), not the 0..1 draw ratio.
        double draw = event.getForce() / 3.0;
        return draw >= args.number("min", 0) && draw <= args.number("max", 1);
    }
}
