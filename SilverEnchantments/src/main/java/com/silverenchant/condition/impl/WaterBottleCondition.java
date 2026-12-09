package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import org.bukkit.Material;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

public final class WaterBottleCondition implements EnchantCondition {
    @Override public String id() { return "water-bottle"; }

    @Override public boolean test(EffectContext context, Args args) {
        if (!(context.event() instanceof PlayerItemConsumeEvent event)) return false;
        var item = event.getItem();
        return item.getType() == Material.POTION && item.getItemMeta() instanceof PotionMeta meta
                && meta.getBasePotionType() == PotionType.WATER && !meta.hasCustomEffects();
    }
}
