package com.silverenchant.condition.impl;

import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.targeting.TargetTypes;
import org.bukkit.Tag;
import org.bukkit.entity.EntityType;

public final class TargetTypeCondition implements EnchantCondition {
    @Override public String id() { return "target-type"; }

    @Override public boolean test(EffectContext context, Args args) {
        var victim = context.victim();
        if (victim == null) return false;
        var types = args.list("types");
        if (types.isEmpty()) return true;
        EntityType type = victim.getType();
        for (String raw : types) {
            String key = TargetTypes.normalize(raw);
            if (type.name().equals(key) || matchesGroup(key, type)) return true;
        }
        return false;
    }

    private static boolean matchesGroup(String group, EntityType type) {
        return switch (group) {
            case "UNDEAD" -> Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(type);
            case "ARTHROPOD" -> Tag.ENTITY_TYPES_ARTHROPOD.isTagged(type);
            case "ILLAGER" -> Tag.ENTITY_TYPES_ILLAGER.isTagged(type);
            case "WATER", "AQUATIC" -> Tag.ENTITY_TYPES_AQUATIC.isTagged(type);
            case "NONE" -> !(matchesGroup("UNDEAD", type) || matchesGroup("ARTHROPOD", type)
                    || matchesGroup("ILLAGER", type) || matchesGroup("WATER", type));
            default -> false;
        };
    }
}
