package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;

public final class ItemTypeCondition implements EnchantCondition {
    @Override public String id() { return "item-type"; }
    @Override public boolean test(EffectContext context, Args args) {
        var item = context.item();
        return item != null && args.list("materials").stream().anyMatch(
                material -> item.getType().name().equalsIgnoreCase(material.trim()));
    }
}
