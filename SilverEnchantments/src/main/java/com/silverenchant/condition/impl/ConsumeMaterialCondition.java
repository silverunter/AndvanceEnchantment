package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;

public final class ConsumeMaterialCondition implements EnchantCondition {
    @Override public String id() { return "consume-material"; }
    @Override public boolean test(EffectContext context, Args args) {
        ItemStack item = switch (context.event()) {
            case FoodLevelChangeEvent event -> event.getItem();
            case PlayerItemConsumeEvent event -> event.getItem();
            case null, default -> null;
        };
        return item != null && args.list("materials").stream().anyMatch(
                name -> item.getType().name().equalsIgnoreCase(name.trim()));
    }
}
