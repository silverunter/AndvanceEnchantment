package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerFishEvent;

public final class XpEffect implements EnchantEffect {

    @Override
    public String id() {
        return "xp";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        if (context.event() instanceof EntityDeathEvent event) {
            event.setDroppedExp(adjustedExperience(event.getDroppedExp(), args.number("multiplier", 1),
                    args.integer("amount", 0), false));
        } else if (context.event() instanceof BlockBreakEvent event && event.getExpToDrop() > 0) {
            event.setExpToDrop(adjustedExperience(event.getExpToDrop(), args.number("multiplier", 1),
                    args.integer("amount", 0), true));
        } else if (context.event() instanceof PlayerFishEvent event && event.getState() == PlayerFishEvent.State.CAUGHT_FISH
                && event.getExpToDrop() > 0) {
            event.setExpToDrop(adjustedExperience(event.getExpToDrop(), args.number("multiplier", 1),
                    args.integer("amount", 0), true));
        }
    }

    public static int adjustedExperience(int original, double multiplier, int amount, boolean requireExisting) {
        if (requireExisting && original <= 0) return 0;
        long scaled = Math.round(original * Math.max(0, multiplier));
        if (scaled > (long) Integer.MAX_VALUE - amount) return Integer.MAX_VALUE;
        return (int) Math.max(0, scaled + amount);
    }
}
