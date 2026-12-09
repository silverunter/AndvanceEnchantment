package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.event.block.BlockDropItemEvent;

public final class HarvestBonusEffect implements EnchantEffect {
    @Override public String id() { return "harvest_bonus"; }
    @Override public void execute(EffectContext context, Args args) {
        if (!(context.event() instanceof BlockDropItemEvent event)) return;
        int amount = Math.clamp(args.integer("amount", 0), 0, 4);
        if (amount == 0) return;
        var allowed = args.list("materials");
        for (var entity : event.getItems()) {
            var stack = entity.getItemStack();
            var type = stack.getType();
            if (allowed.stream().noneMatch(name -> type.name().equalsIgnoreCase(name.trim()))) continue;
            if (stack.getAmount() >= stack.getMaxStackSize()) continue;
            stack = stack.clone();
            stack.setAmount(Math.min(stack.getMaxStackSize(), stack.getAmount() + amount));
            entity.setItemStack(stack);
            return;
        }
    }
}
