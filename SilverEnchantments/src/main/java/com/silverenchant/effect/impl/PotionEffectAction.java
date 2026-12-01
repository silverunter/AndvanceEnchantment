package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EffectSupport;
import com.silverenchant.effect.EnchantEffect;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class PotionEffectAction implements EnchantEffect {

    @Override
    public String id() {
        return "potion_effect";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        PotionEffectType type = EffectSupport.potion(args.string("effect", ""));
        if (type == null) {
            context.warn("未知药水效果: " + args.string("effect", ""));
            return;
        }

        String targetName = args.string("target", "victim");
        LivingEntity target = "self".equalsIgnoreCase(targetName) ? context.player() : context.victim();
        LivingEntity recipient = target == null ? context.player() : target;
        if (recipient.isDead()) {
            return;
        }

        int duration = Math.max(1, args.integer("duration", 100));
        int amplifier = Math.max(0, args.integer("amplifier", 0));
        boolean ambient = args.bool("ambient", false);
        boolean particles = args.bool("particles", true);
        // 瞬间伤害类药水会直接产生伤害事件，放进衍生作用域，避免绕过链路保护
        context.runAsDerived("potion", () ->
                recipient.addPotionEffect(new PotionEffect(type, duration, amplifier, ambient, particles)));
    }
}
