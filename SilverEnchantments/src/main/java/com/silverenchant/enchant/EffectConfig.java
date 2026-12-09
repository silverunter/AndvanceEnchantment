package com.silverenchant.enchant;

import com.silverenchant.effect.Trigger;
import com.silverenchant.state.Scope;

import java.util.List;
import java.util.Map;

/**
 * 一条效果配置，例如：
 * <pre>
 * - id: damage_multiplier
 *   triggers: [melee_attack]
 *   multiplier: "1 + 0.25 * %level%"
 *   # 可选：冷却（秒，支持表达式）与冷却的隔离范围
 *   cooldown: "2.5 - 0.25 * %level%"
 *   cooldown-scope: pair
 *   conditions:
 *     - id: chance
 *       chance: "0.2"
 * </pre>
 *
 * <p>{@code cooldown} 为 {@code null} 表示没有冷却。单位为秒，按 20 tick/秒换算；
 * 计时用服务端 tick，因此低 TPS 时实际秒数会变长（与原版冷却一致）。</p>
 */
public record EffectConfig(
        String id,
        List<Trigger> triggers,
        List<ConditionConfig> conditions,
        Map<String, Object> args,
        String cooldown,
        Scope cooldownScope,
        int delayTicks,
        List<String> externalTriggers
) {

    /** 兼容旧调用点（测试与内部构造）：没有冷却。 */
    public EffectConfig(String id, List<Trigger> triggers, List<ConditionConfig> conditions,
                        Map<String, Object> args) {
        this(id, triggers, conditions, args, null, Scope.PLAYER, 0);
    }

    public EffectConfig(String id, List<Trigger> triggers, List<ConditionConfig> conditions,
                        Map<String, Object> args, String cooldown, Scope cooldownScope) {
        this(id, triggers, conditions, args, cooldown, cooldownScope, 0);
    }

    public EffectConfig(String id, List<Trigger> triggers, List<ConditionConfig> conditions,
                        Map<String, Object> args, String cooldown, Scope cooldownScope, int delayTicks) {
        this(id, triggers, conditions, args, cooldown, cooldownScope, delayTicks, List.of());
    }

    public EffectConfig {
        externalTriggers = List.copyOf(externalTriggers);
        cooldownScope = cooldownScope == null ? Scope.PLAYER : cooldownScope;
        if (cooldown != null) {
            String trimmed = cooldown.trim();
            cooldown = trimmed.isEmpty() ? null : trimmed;
        }
    }

    public boolean hasCooldown() {
        return cooldown != null;
    }

    public boolean runsOn(Trigger trigger) {
        return trigger != null && ((triggers.isEmpty() && externalTriggers.isEmpty()) || triggers.contains(trigger));
    }

    public boolean runsOnExternal(String id) {
        return externalTriggers.contains(id);
    }
}
