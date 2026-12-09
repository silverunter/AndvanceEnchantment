package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;

/** Matches the biome at the effect anchor (victim, otherwise the player). */
public final class BiomeCondition implements EnchantCondition {
    @Override public String id() { return "biome"; }

    public static NamespacedKey key(String name) {
        return NamespacedKey.fromString(name.trim());
    }

    @Override public boolean test(EffectContext context, Args args) {
        var location = context.location();
        var world = location.getWorld();
        int x = location.getBlockX(), y = location.getBlockY(), z = location.getBlockZ();
        if (world == null || y < world.getMinHeight() || y >= world.getMaxHeight()
                || !world.isChunkLoaded(x >> 4, z >> 4)) {
            throw new IllegalStateException("Biome unavailable at effect anchor");
        }
        var current = Registry.BIOME.getKey(world.getBiome(x, y, z));
        if (current == null) throw new IllegalStateException("Unregistered biome at effect anchor");
        for (String name : args.list("biomes")) {
            if (current.equals(key(name))) return true;
        }
        return false;
    }
}
