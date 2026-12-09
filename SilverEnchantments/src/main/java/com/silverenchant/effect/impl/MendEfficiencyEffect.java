package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.Bukkit;
import org.bukkit.event.player.PlayerItemMendEvent;
import org.bukkit.inventory.meta.Damageable;

public final class MendEfficiencyEffect implements EnchantEffect {
    @Override public String id() { return "mend_efficiency"; }

    @Override public void execute(EffectContext context, Args args) {
        if (!(context.event() instanceof PlayerItemMendEvent event)
                || !(event.getItem().getItemMeta() instanceof Damageable metadata)) return;
        int initialWear = metadata.getDamage();
        int bonus = Math.clamp(args.integer("amount", 0), 0, 4);
        if (event.getRepairAmount() <= 0 || initialWear <= 0 || bonus == 0) return;
        var item = event.getItem(); // Paper provides a live item mirror for this event.
        var owner = event.getPlayer();
        var world = owner.getWorld();
        Bukkit.getScheduler().runTask(context.plugin(), () -> {
            if (event.isCancelled() || !owner.isOnline() || !owner.getWorld().equals(world)) return;
            int amount = event.getRepairAmount();
            int expectedWear = initialWear - amount;
            if (amount <= 0 || expectedWear <= 0 || !(item.getItemMeta() instanceof Damageable after)
                    || after.getDamage() != expectedWear) return;
            after.setDamage(Math.max(0, expectedWear - bonus));
            item.setItemMeta(after);
        });
    }
}
