package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import org.bukkit.entity.Item;
import org.bukkit.event.player.PlayerFishEvent;

public final class FishMaterialCondition implements EnchantCondition {
    @Override public String id() { return "fish-material"; }
    @Override public boolean test(EffectContext context, Args args) {
        if (!(context.event() instanceof PlayerFishEvent event) || event.getState() != PlayerFishEvent.State.CAUGHT_FISH
                || !(event.getCaught() instanceof Item caught)) return false;
        var material = caught.getItemStack().getType().name();
        return args.list("materials").stream().anyMatch(type -> material.equalsIgnoreCase(type.trim()));
    }
}
