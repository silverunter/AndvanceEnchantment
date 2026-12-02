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
        register(new StateCondition());
    }

    public static void register(EnchantCondition condition) {
        CONDITIONS.put(condition.id().toLowerCase(Locale.ROOT), condition);
    }

    public static EnchantCondition get(String id) {
        init();
        return id == null ? null : CONDITIONS.get(id.toLowerCase(Locale.ROOT));
    }

    public static Set<String> ids() {
        init();
        return CONDITIONS.keySet();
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
            EnchantCondition condition = CONDITIONS.get(config.id());
            if (condition == null) {
                Diagnostics.conditionBlocked(config.id());
                if (WARNED.add(config.id())) {
                    context.warn("未知条件: " + config.id());
                }
                return false;
            }

            boolean result;
            try {
                result = condition.test(context, new Args(config.args(), context));
            } catch (RuntimeException exception) {
                Diagnostics.conditionBlocked(config.id());
                if (WARNED.add(config.id())) {
                    context.warn("条件 " + config.id() + " 求值失败: " + exception.getMessage());
                }
                return false;
            }

            if (config.inverted()) {
                result = !result;
            }
            if (!result) {
                Diagnostics.conditionBlocked(config.id());
                return false;
            }
        }
        return true;
    }
}
