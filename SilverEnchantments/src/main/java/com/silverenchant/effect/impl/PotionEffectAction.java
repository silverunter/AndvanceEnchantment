package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EffectSupport;
import com.silverenchant.effect.EnchantEffect;
import com.silverenchant.targeting.TargetSpec;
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

        // 历史行为：没写 target 时作用于事件对方，对方不存在（例如挖掘）则作用于自己
        TargetSpec spec = TargetSpec.parse(args, TargetSpec.victimOrSelf());
        int duration = Math.max(1, args.integer("duration", 100));
        int amplifier = Math.max(0, args.integer("amplifier", 0));
        boolean ambient = args.bool("ambient", false);
        boolean particles = args.bool("particles", true);

        for (LivingEntity target : context.targets(spec)) {
            if (target.isDead()) {
                continue;
            }
            // 瞬间伤害类药水会直接产生伤害事件，放进衍生作用域，避免绕过链路保护
            context.runAsDerived("potion", () ->
                    target.addPotionEffect(new PotionEffect(type, duration, amplifier, ambient, particles)));
        }
    }
}
