package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.Bukkit;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;

public final class HarvestGatherEffect implements EnchantEffect {
    @Override public String id() { return "harvest_gather"; }

    @Override public void execute(EffectContext context, Args args) {
        if (!(context.event() instanceof BlockDropItemEvent event)) return;
        var types = args.list("materials");
        var candidates = event.getItems().stream().filter(item -> types.stream().anyMatch(name ->
                item.getItemStack().getType().name().equalsIgnoreCase(name.trim()))).toList();
        if (candidates.isEmpty()) return;
        var player = event.getPlayer();
        var world = event.getBlock().getWorld();
        Bukkit.getScheduler().runTask(context.plugin(), () -> {
            if (event.isCancelled() || !player.isOnline() || !player.getWorld().equals(world)) return;
            for (var item : candidates) {
                if (!item.isValid() || !event.getItems().contains(item)
                        || (item.getOwner() != null && !player.getUniqueId().equals(item.getOwner()))) continue;
                var original = item.getItemStack();
                if (types.stream().noneMatch(name -> original.getType().name().equalsIgnoreCase(name.trim()))) continue;
                int leftover = player.getInventory().addItem(original.clone()).values().stream()
                        .mapToInt(ItemStack::getAmount).sum();
                if (leftover <= 0) item.remove();
                else if (leftover < original.getAmount()) {
                    var reduced = original.clone();
                    reduced.setAmount(leftover);
                    item.setItemStack(reduced);
                }
            }
        });
    }
}
