package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.event.entity.FoodLevelChangeEvent;

public final class FoodBonusEffect implements EnchantEffect {
    @Override public String id() { return "food_bonus"; }
    @Override public void execute(EffectContext context, Args args) {
        if (!(context.event() instanceof FoodLevelChangeEvent event) || event.getItem() == null
                || event.getFoodLevel() <= event.getEntity().getFoodLevel()) return;
        int bonus = Math.clamp(args.integer("amount", 0), 0, 3);
        event.setFoodLevel(Math.min(20, event.getFoodLevel() + bonus));
    }
}
