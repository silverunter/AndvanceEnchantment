package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import org.bukkit.event.entity.EntityShootBowEvent;

public final class ShotAmmoCondition implements EnchantCondition {
    @Override public String id() { return "shot-ammo"; }
    @Override public boolean test(EffectContext context, Args args) {
        if (!(context.event() instanceof EntityShootBowEvent event) || event.getConsumable() == null) return false;
        String id = event.getConsumable().getType().name();
        return args.list("materials").stream().anyMatch(type -> id.equalsIgnoreCase(type.trim()));
    }
}
