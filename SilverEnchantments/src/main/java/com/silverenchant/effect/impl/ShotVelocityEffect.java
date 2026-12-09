package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityShootBowEvent;

public final class ShotVelocityEffect implements EnchantEffect {
    @Override public String id() { return "shot_velocity"; }
    @Override public void execute(EffectContext context, Args args) {
        if (!(context.event() instanceof EntityShootBowEvent event)
                || !(event.getProjectile() instanceof Projectile projectile)) return;
        var base = projectile.getVelocity();
        double factor = Math.clamp(args.number("multiplier", 1), 0.7, 1.25);
        if (base.lengthSquared() > 0 && base.lengthSquared() < 25) {
            projectile.setVelocity(base.multiply(factor));
        }
    }
}
