package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.event.entity.EntityRegainHealthEvent;

public final class NaturalHealBonusEffect implements EnchantEffect {
    @Override public String id() { return "natural_heal_bonus"; }
    @Override public void execute(EffectContext context, Args args) {
        if (!(context.event() instanceof EntityRegainHealthEvent event)
                || event.getRegainReason() != EntityRegainHealthEvent.RegainReason.SATIATED
                || event.getAmount() <= 0 || context.player() == null) return;
        double bonus = Math.clamp(args.number("amount", 0), 0, 1.5);
        var max = context.player().getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        double remaining = (max == null ? 20 : max.getValue()) - context.player().getHealth();
        if (bonus > 0 && remaining > event.getAmount()) {
            event.setAmount(Math.min(remaining, event.getAmount() + bonus));
        }
    }
}
