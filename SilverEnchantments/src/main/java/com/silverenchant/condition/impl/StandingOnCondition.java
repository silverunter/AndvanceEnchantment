package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import org.bukkit.Material;

/** Tests the block underneath the effect anchor, without requiring an original block event. */
public final class StandingOnCondition implements EnchantCondition {
    @Override public String id() { return "standing_on"; }

    public static Material block(String input) {
        if (input == null || input.isBlank()) return null;
        Material material = Material.matchMaterial(input.strip());
        return material != null && material.isBlock() && !material.isAir() ? material : null;
    }

    @Override public boolean test(EffectContext context, Args args) {
        var at = context.location();
        var world = at.getWorld();
        int x = at.getBlockX(), y = at.getBlockY() - 1, z = at.getBlockZ();
        if (world == null || y < world.getMinHeight() || y >= world.getMaxHeight()
                || !world.isChunkLoaded(x >> 4, z >> 4)) {
            throw new IllegalStateException("Block underneath the anchor is unavailable");
        }
        Material floor = world.getBlockAt(x, y, z).getType();
        return args.list("blocks").stream().anyMatch(name -> floor == block(name));
    }
}
