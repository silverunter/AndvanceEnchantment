package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/** Undo a bounded part of a settled nonlethal hit; never restores inventory or position. */
public final class RewindDamageEffect implements EnchantEffect {
    public static final String PENDING_KEY = "rewind_damage";
    @Override public String id() { return PENDING_KEY; }

    @Override public void execute(EffectContext context, Args args) {
        var player=context.player();
        if (!(context.event() instanceof EntityDamageByEntityEvent event) ||
                !event.getEntity().equals(player) || event.isCancelled() || player.isDead()) return;
        double before=player.getHealth();
        double cap=args.number("max-health", 2);
        if (!Double.isFinite(before) || before <= 0 || !Double.isFinite(cap) || cap <= 0 ||
                !(event.getFinalDamage()>0 && event.getFinalDamage()<before)) return;
        var plugin=context.plugin();
        var world=player.getWorld().getUID();
        var snapshot=plugin.enchants().snapshot();
        plugin.pendingEffects().submitUnique(player.getUniqueId(), PENDING_KEY, 1, () -> {
            if (event.isCancelled() || !player.isOnline() || !player.isValid() || player.isDead() ||
                    !world.equals(player.getWorld().getUID()) || snapshot!=plugin.enchants().snapshot() ||
                    !plugin.config().allowsEffects(player) || !plugin.allowsEnchant(player,context.enchant().id())) return;
            double amount=event.getFinalDamage();
            double actual=player.getHealth();
            // If health has not settled exactly as expected, do not overwrite a different result.
            if (!(amount>0 && amount<before && actual>0) ||
                    Math.abs(actual-(before-amount))>1.0E-4) return;
            context.heal(Math.min(cap,before-actual));
        });
    }
}
