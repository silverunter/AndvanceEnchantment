package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;

public final class EnvironmentCondition implements EnchantCondition {
    @Override public String id() { return "environment"; }

    @Override public boolean test(EffectContext context, Args args) {
        var environment = context.world().getEnvironment().name();
        return args.list("types").stream().anyMatch(name -> environment.equalsIgnoreCase(name.trim()));
    }
}
