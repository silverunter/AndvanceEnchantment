package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

public final class ExplosionEffect implements EnchantEffect {

    @Override
    public String id() {
        return "explosion";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        Location center = context.location().clone();
        double power = Math.max(0.2, args.number("power", 1.0));
        double damage = args.number("damage", 0);
        double radius = Math.max(1.0, power * 2.0);

        context.world().spawnParticle(Particle.EXPLOSION_EMITTER, center, 1);
        context.world().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.0f);

        if (damage <= 0) {
            return;
        }

        for (Entity entity : context.world().getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity target) || entity.equals(context.player())) {
                continue;
            }
            if (entity instanceof Player player && player.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }

            double distance = Math.min(radius, entity.getLocation().distance(center));
            double factor = 1.0 - (distance / radius);
            double amount = damage * Math.max(0.15, factor);
            if (amount <= 0) {
                continue;
            }

            Vector push = target.getLocation().toVector().subtract(center.toVector());
            if (push.lengthSquared() > 1.0E-6) {
                push.normalize().multiply(0.3 * power).setY(0.25);
                target.setVelocity(target.getVelocity().add(push));
            }
            // 走衍生链路：目标身上的受击附魔可以正常联动，但不会无限回环
            context.damage(target, amount);
        }
    }
}
