package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import org.bukkit.block.data.Ageable;
import org.bukkit.event.block.BlockBreakEvent;

public final class MatureCropCondition implements EnchantCondition {
    @Override public String id() { return "mature-crop"; }

    @Override
    public boolean test(EffectContext context, Args args) {
        org.bukkit.block.data.BlockData data = switch (context.event()) {
            case BlockBreakEvent event -> event.getBlock().getBlockData();
            case org.bukkit.event.block.BlockDropItemEvent event -> event.getBlockState().getBlockData();
            case null, default -> null;
        };
        return data instanceof Ageable crop && isMature(crop.getAge(), crop.getMaximumAge());
    }

    public static boolean isMature(int age, int maximumAge) {
        return maximumAge > 0 && age == maximumAge;
    }
}
