package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.meta.Damageable;

public final class RepairItemEffect implements EnchantEffect {
    @Override public String id() { return "repair_item"; }
    @Override public void execute(EffectContext context, Args args) {
        if (!(context.event() instanceof EntityDeathEvent)
                && !(context.event() instanceof org.bukkit.event.player.PlayerFishEvent event
                    && event.getState() == org.bukkit.event.player.PlayerFishEvent.State.CAUGHT_FISH)) return;
        var item = context.item();
        if (item == null || item.getType().getMaxDurability() <= 0 || !(item.getItemMeta() instanceof Damageable meta)) return;
        int repair = Math.clamp(args.integer("amount", 0), 0, 10);
        int wear = meta.getDamage();
        if (repair == 0 || wear <= 0) return;
        meta.setDamage(Math.max(0, wear - repair));
        item.setItemMeta(meta);
    }
}
