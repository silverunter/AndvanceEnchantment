package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import com.silverenchant.targeting.TargetSpec;
import org.bukkit.entity.LivingEntity;

/**
 * 直接造成一次附魔伤害。
 *
 * <p>走 {@link EffectContext#damage} 的衍生链路：目标身上的受击附魔会正常联动，
 * 但受链深度与预算约束，不会无限回环。默认目标是事件对方，配合
 * {@code target: radius} 就是范围伤害。</p>
 */
public final class DamageEffect implements EnchantEffect {

    @Override
    public String id() {
        return "damage";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        double amount = args.number("amount", 0);
        if (amount <= 0) {
            return;
        }
        TargetSpec spec = TargetSpec.parse(args, TargetSpec.victim());
        for (LivingEntity target : context.targets(spec)) {
            context.damage(target, amount);
        }
    }
}
