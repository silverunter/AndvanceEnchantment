package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import org.bukkit.event.entity.EntityDamageEvent;

public final class ProjectileDamageCondition implements EnchantCondition {
    @Override public String id() { return "projectile-damage"; }

    @Override public boolean test(EffectContext context, Args args) {
        EntityDamageEvent event = context.damageEvent();
        return event != null && event.getCause() == EntityDamageEvent.DamageCause.PROJECTILE;
    }
}
