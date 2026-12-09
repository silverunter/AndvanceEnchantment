package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;

public final class DropMultiplierEffect implements EnchantEffect {

    @Override
    public String id() {
        return "drop_multiplier";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        double multiplier = Math.max(1, Math.min(8, args.number("multiplier", 1)));
        if (multiplier <= 1) return;
        if (context.event() instanceof org.bukkit.event.player.PlayerFishEvent event
                && event.getState() == org.bukkit.event.player.PlayerFishEvent.State.CAUGHT_FISH
                && event.getCaught() instanceof org.bukkit.entity.Item caught) {
            ItemStack stack = caught.getItemStack().clone();
            if (!stack.getType().isAir()) {
                stack.setAmount((int) Math.min(stack.getMaxStackSize(), Math.round(stack.getAmount() * multiplier)));
                caught.setItemStack(stack);
            }
            return;
        }
        if (context.event() instanceof org.bukkit.event.player.PlayerShearEntityEvent shear) {
            java.util.List<ItemStack> drops = new java.util.ArrayList<>(shear.getDrops().size());
            for (ItemStack original : shear.getDrops()) {
                if (original == null || original.getType().isAir()) continue;
                var copy = original.clone();
                copy.setAmount((int) Math.min(copy.getMaxStackSize(), Math.round(copy.getAmount() * multiplier)));
                drops.add(copy);
            }
            shear.setDrops(drops);
            return;
        }
        if (!(context.event() instanceof EntityDeathEvent event)) return;
        for (ItemStack drop : event.getDrops()) {
            if (drop == null || drop.getType().isAir()) {
                continue;
            }
            int amount = drop.getAmount();
            drop.setAmount((int) Math.min(drop.getMaxStackSize(), Math.round(amount * multiplier)));
        }
    }
}
