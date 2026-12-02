package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import com.silverenchant.targeting.TargetSpec;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

public final class KnockbackEffect implements EnchantEffect {

    @Override
    public String id() {
        return "knockback";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        double strength = Math.max(0, args.number("strength", 0.4));
        double vertical = args.number("vertical", 0.25);
        if (strength <= 0) {
            return;
        }

        TargetSpec spec = TargetSpec.parse(args, TargetSpec.victim());
        Vector origin = context.player().getLocation().toVector();
        for (LivingEntity target : context.targets(spec)) {
            if (target.isDead()) {
                continue;
            }
            // 每个目标各自「从玩家位置往外推」，多目标时不会挤向同一个方向
            Vector direction = target.getLocation().toVector().subtract(origin);
            direction.setY(0);
            if (direction.lengthSquared() < 1.0E-6) {
                direction = context.player().getLocation().getDirection().setY(0);
            }
            if (direction.lengthSquared() < 1.0E-6) {
                continue;
            }
            direction.normalize().multiply(strength).setY(vertical);
            target.setVelocity(target.getVelocity().add(direction));
        }
    }
}
