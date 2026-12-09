package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import org.bukkit.event.block.BlockBreakEvent;

import java.util.List;
import java.util.Locale;

public final class BlockTypeCondition implements EnchantCondition {

    @Override
    public String id() {
        return "block-type";
    }

    @Override
    public boolean test(EffectContext context, Args args) {
        org.bukkit.Material material = switch (context.event()) {
            case BlockBreakEvent event -> event.getBlock().getType();
            case org.bukkit.event.player.PlayerHarvestBlockEvent event -> event.getHarvestedBlock().getType();
            case org.bukkit.event.block.BlockPlaceEvent event -> event.getBlockPlaced().getType();
            case org.bukkit.event.block.BlockDropItemEvent event -> event.getBlockState().getType();
            case null, default -> null;
        };
        if (material == null) return false;
        List<String> blocks = args.list("blocks");
        if (blocks.isEmpty()) return true;
        String type = material.name();
        for (String block : blocks) {
            if (type.equalsIgnoreCase(block.trim())) {
                return true;
            }
        }
        return false;
    }
}
