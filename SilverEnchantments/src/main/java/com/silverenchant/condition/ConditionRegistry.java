package com.silverenchant.condition;

import com.silverenchant.condition.impl.BlockTypeCondition;
import com.silverenchant.condition.impl.ChanceCondition;
import com.silverenchant.condition.impl.FireCondition;
import com.silverenchant.condition.impl.FoodCondition;
import com.silverenchant.condition.impl.HealthCondition;
import com.silverenchant.condition.impl.PermissionCondition;
import com.silverenchant.condition.impl.PotionCondition;
import com.silverenchant.condition.impl.SneakingCondition;
import com.silverenchant.condition.impl.SprintingCondition;
import com.silverenchant.condition.impl.StateCondition;
import com.silverenchant.condition.impl.TargetTypeCondition;
import com.silverenchant.condition.impl.TimeCondition;
import com.silverenchant.condition.impl.WeatherCondition;
import com.silverenchant.condition.impl.WorldCondition;
import com.silverenchant.condition.impl.YLevelCondition;
import com.silverenchant.diagnostics.Diagnostics;
import com.silverenchant.enchant.ConditionConfig;
import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ConditionRegistry {

    private static final Map<String, EnchantCondition> CONDITIONS = new LinkedHashMap<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static boolean initialized;

    private ConditionRegistry() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        register(new ChanceCondition());
        register(new PermissionCondition());
        register(new WorldCondition());
        register(new TimeCondition());
        register(new WeatherCondition());
        register(new SneakingCondition());
        register(new SprintingCondition());
        register(new HealthCondition());
        register(new FoodCondition());
        register(new TargetTypeCondition());
        register(new PotionCondition());
        register(new FireCondition());
        register(new YLevelCondition());
        register(new BlockTypeCondition());
        register(new com.silverenchant.condition.impl.MatureCropCondition());
        register(new com.silverenchant.condition.impl.ProjectileDamageCondition());
        register(new com.silverenchant.condition.impl.ItemTypeCondition());
        register(new com.silverenchant.condition.impl.FishMaterialCondition());
        register(new com.silverenchant.condition.impl.ConsumeMaterialCondition());
        register(new com.silverenchant.condition.impl.WaterBottleCondition());
        register(new com.silverenchant.condition.impl.DrawForceCondition());
        register(new com.silverenchant.condition.impl.ShotAmmoCondition());
        register(new com.silverenchant.condition.impl.TargetDistanceCondition());
        register(new com.silverenchant.condition.impl.EnvironmentCondition());
        register(new com.silverenchant.condition.impl.BiomeCondition());
        register(new com.silverenchant.condition.impl.StandingOnCondition());
        register(new StateCondition());
    }

    public static void register(EnchantCondition condition) {
        CONDITIONS.put(condition.id().toLowerCase(Locale.ROOT), condition);
    }

    public static EnchantCondition get(String id) {
        init();
        return lookup(id);
    }

    private static EnchantCondition lookup(String id) {
        if (id == null) return null;
        String key = id.toLowerCase(Locale.ROOT);
        EnchantCondition builtin = CONDITIONS.get(key);
        return builtin != null ? builtin : com.silverenchant.api.OwnedExtensions.condition(key);
    }

    public static Set<String> ids() {
        init();
        var ids = new java.util.HashSet<>(CONDITIONS.keySet());
        ids.addAll(com.silverenchant.api.OwnedExtensions.conditionIds());
        return Set.copyOf(ids);
    }

    /**
     * 全部条件通过才返回 true。
     */
    public static boolean testAll(List<ConditionConfig> conditions, EffectContext context) {
        if (conditions == null || conditions.isEmpty()) {
            return true;
        }
        init();
        for (ConditionConfig config : conditions) {
            if (evaluate(config, context) != Result.PASS) {
                Diagnostics.conditionBlocked(config.id());
                return false;
            }
        }
        return true;
    }

    // A broken leaf is not a false proposition: NOT must never turn an error into PASS.
    private enum Result { PASS, FAIL, INVALID }

    private static Result evaluate(ConditionConfig config, EffectContext context) {
        if (ConditionConfig.isGroup(config.id())) {
            if (config.children().isEmpty()
                    || ("not".equals(config.id()) && config.children().size() != 1)) {
                return Result.INVALID;
            }
            for (ConditionConfig child : config.children()) {
                Result result = evaluate(child, context);
                if (result == Result.INVALID) return Result.INVALID;
                if ("not".equals(config.id())) return result == Result.PASS ? Result.FAIL : Result.PASS;
                if ("any".equals(config.id()) && result == Result.PASS) return Result.PASS;
                if ("all".equals(config.id()) && result == Result.FAIL) return Result.FAIL;
            }
            return "all".equals(config.id()) ? Result.PASS : Result.FAIL;
        }
        EnchantCondition condition = lookup(config.id());
        if (condition == null) {
            Diagnostics.conditionBlocked(config.id());
            if (WARNED.add(config.id())) {
                context.warn("未知条件: " + config.id());
            }
            return Result.INVALID;
        }

        boolean result;
        try {
            result = condition.test(context, new Args(config.args(), context));
        } catch (RuntimeException exception) {
            Diagnostics.conditionBlocked(config.id());
            if (WARNED.add(config.id())) {
                context.warn("条件 " + config.id() + " 求值失败: " + exception.getMessage());
            }
            return Result.INVALID;
        }

        if (config.inverted()) {
            result = !result;
        }
        return result ? Result.PASS : Result.FAIL;
    }
}
