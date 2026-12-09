package com.silverenchant.validation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 效果 / 条件的参数签名表。
 *
 * <p>只用于加载期校验：数值型参数可以是数字或表达式（会尝试编译并求值），
 * 文本型参数不能是列表/映射，未知参数只报警告（保留前向兼容）。
 * 新增效果或条件时必须在这里登记，否则启动时会在控制台提示漏登记。</p>
 */
public final class ArgSchemas {

    public enum Kind {
        /** 数字或表达式。 */
        NUMBER,
        /** 枚举名、ID、音效/粒子名之类的纯文本。 */
        TEXT,
        /** 布尔值。 */
        BOOL,
        /** 字符串列表，也接受逗号分隔的单个字符串。 */
        LIST,
        /** 作用域枚举：player / item / target / pair。 */
        SCOPE,
        /** 目标选择枚举：self / victim / attacker / nearest / radius。 */
        SELECTOR,
        /** 阵营过滤：any / ally / enemy。 */
        FACTION,
        /** 空间选择的排序：nearest / farthest / health / health-desc。 */
        SORT,
        /** 实体类型名列表（必须是已存在的 EntityType）。 */
        ENTITY_TYPES
    }

    /**
     * 所有「实体类」效果共用的目标参数。
     *
     * <p>只登记在真正会选目标的效果上：像 {@code damage_add} 这种改事件数值的效果
     * 写 {@code target} 是没意义的，会被当成未知参数报出来。</p>
     */
    public static final Map<String, Kind> TARGET_ARGS = Map.of(
            "target", Kind.SELECTOR,
            "radius", Kind.NUMBER,
            "limit", Kind.NUMBER,
            "types", Kind.ENTITY_TYPES,
            "faction", Kind.FACTION,
            "line-of-sight", Kind.BOOL,
            "include-self", Kind.BOOL,
            "sort", Kind.SORT);

    private static final Map<String, Map<String, Kind>> EFFECTS = new LinkedHashMap<>();
    private static final Map<String, Map<String, Kind>> CONDITIONS = new LinkedHashMap<>();

    static {
        effect("damage_multiplier", Map.of("multiplier", Kind.NUMBER));
        effect("damage_add", Map.of("amount", Kind.NUMBER));
        effect("damage_reduction", Map.of("percent", Kind.NUMBER));
        effect("absorb", Map.of("amount", Kind.NUMBER, "max-percent", Kind.NUMBER));
        effectWithTarget("potion_effect", Map.of(
                "effect", Kind.TEXT,
                "duration", Kind.NUMBER,
                "amplifier", Kind.NUMBER,
                "ambient", Kind.BOOL,
                "particles", Kind.BOOL));
        effectWithTarget("ignite", Map.of("ticks", Kind.NUMBER));
        effectWithTarget("lightning", Map.of("effect-only", Kind.BOOL, "damage", Kind.NUMBER));
        effectWithTarget("explosion", Map.of("power", Kind.NUMBER, "damage", Kind.NUMBER));
        effectWithTarget("damage", Map.of("amount", Kind.NUMBER));
        effect("life_steal", Map.of("percent", Kind.NUMBER));
        effectWithTarget("heal", Map.of("amount", Kind.NUMBER));
        effect("xp", Map.of("multiplier", Kind.NUMBER, "amount", Kind.NUMBER));
        effect("repair_item", Map.of("amount", Kind.NUMBER));
        effect("cleanse_self", Map.of("effect", Kind.TEXT));
        effect("remove_potion", Map.of("effect", Kind.TEXT));
        effect("rewind_damage", Map.of("max-health", Kind.NUMBER));
        effect("harvest_bonus", Map.of("materials", Kind.LIST, "amount", Kind.NUMBER));
        effect("harvest_gather", Map.of("materials", Kind.LIST));
        effect("mend_efficiency", Map.of("amount", Kind.NUMBER));
        effect("food_bonus", Map.of("amount", Kind.NUMBER));
        effect("extinguish_self", Map.of());
        effect("shot_velocity", Map.of("multiplier", Kind.NUMBER));
        effect("recoil_step", Map.of("strength", Kind.NUMBER));
        effect("natural_heal_bonus", Map.of("amount", Kind.NUMBER));
        effect("sprint_exhaustion", Map.of("multiplier", Kind.NUMBER));
        effect("warm_self", Map.of("ticks", Kind.NUMBER));
        effect("shield_disable_reduce", Map.of("ticks", Kind.NUMBER));
        effect("drop_multiplier", Map.of("multiplier", Kind.NUMBER));
        effectWithTarget("knockback", Map.of("strength", Kind.NUMBER, "vertical", Kind.NUMBER));
        effect("durability", Map.of("chance", Kind.NUMBER));
        effect("sound", Map.of("sound", Kind.TEXT, "volume", Kind.NUMBER, "pitch", Kind.NUMBER));
        effect("particle", Map.of(
                "particle", Kind.TEXT,
                "count", Kind.NUMBER,
                "offset", Kind.NUMBER,
                "extra", Kind.NUMBER));
        // 通用状态：连击层数、计数、充能、标记都走这三个
        effect("state_add", Map.of(
                "key", Kind.TEXT,
                "scope", Kind.SCOPE,
                "amount", Kind.NUMBER,
                "max", Kind.NUMBER,
                "duration", Kind.NUMBER));
        effect("set_local", Map.of("name", Kind.TEXT, "value", Kind.NUMBER));
        effect("state_set", Map.of(
                "key", Kind.TEXT,
                "scope", Kind.SCOPE,
                "value", Kind.NUMBER,
                "duration", Kind.NUMBER));
        effect("state_clear", Map.of(
                "key", Kind.TEXT,
                "scope", Kind.SCOPE));

        condition("chance", Map.of("chance", Kind.NUMBER));
        condition("permission", Map.of("permission", Kind.TEXT));
        condition("world", Map.of("worlds", Kind.LIST, "world", Kind.LIST));
        condition("time", Map.of("min", Kind.NUMBER, "max", Kind.NUMBER));
        condition("weather", Map.of("type", Kind.TEXT));
        condition("sneaking", Map.of("value", Kind.BOOL));
        condition("sprinting", Map.of("value", Kind.BOOL));
        condition("health", Map.of("above", Kind.NUMBER, "below", Kind.NUMBER));
        condition("food", Map.of("above", Kind.NUMBER, "below", Kind.NUMBER));
        condition("target-type", Map.of("types", Kind.LIST));
        condition("has-potion-effect", Map.of("effect", Kind.TEXT, "target", Kind.TEXT));
        condition("on-fire", Map.of("target", Kind.TEXT));
        condition("block-type", Map.of("blocks", Kind.LIST));
        condition("mature-crop", Map.of());
        condition("projectile-damage", Map.of());
        condition("item-type", Map.of("materials", Kind.LIST));
        condition("fish-material", Map.of("materials", Kind.LIST));
        condition("consume-material", Map.of("materials", Kind.LIST));
        condition("water-bottle", Map.of());
        condition("draw-force", Map.of("min", Kind.NUMBER, "max", Kind.NUMBER));
        condition("shot-ammo", Map.of("materials", Kind.LIST));
        condition("target-distance", Map.of("min", Kind.NUMBER, "max", Kind.NUMBER));
        condition("environment", Map.of("types", Kind.LIST));
        condition("biome", Map.of("biomes", Kind.LIST));
        condition("standing_on", Map.of("blocks", Kind.LIST));
        condition("y-level", Map.of("above", Kind.NUMBER, "below", Kind.NUMBER));
        condition("state", Map.of(
                "key", Kind.TEXT,
                "scope", Kind.SCOPE,
                "min", Kind.NUMBER,
                "max", Kind.NUMBER));
    }

    private ArgSchemas() {
    }

    /** 登记一个会选目标的效果：共用目标参数 + 自己的参数。 */
    private static void effectWithTarget(String id, Map<String, Kind> own) {
        Map<String, Kind> merged = new LinkedHashMap<>(TARGET_ARGS);
        merged.putAll(own);
        effect(id, merged);
    }

    private static void effect(String id, Map<String, Kind> args) {
        EFFECTS.put(id, Collections.unmodifiableMap(new LinkedHashMap<>(args)));
    }

    private static void condition(String id, Map<String, Kind> args) {
        CONDITIONS.put(id, Collections.unmodifiableMap(new LinkedHashMap<>(args)));
    }

    /** 返回该效果的参数签名，未知效果返回空表。 */
    public static Map<String, Kind> effect(String id) {
        if (id == null) {
            return Map.of();
        }
        return EFFECTS.getOrDefault(id.toLowerCase(Locale.ROOT), Map.of());
    }

    /** 返回该条件的参数签名，未知条件返回空表。 */
    public static Map<String, Kind> condition(String id) {
        if (id == null) {
            return Map.of();
        }
        return CONDITIONS.getOrDefault(id.toLowerCase(Locale.ROOT), Map.of());
    }

    public static boolean knowsEffect(String id) {
        return id != null && EFFECTS.containsKey(id.toLowerCase(Locale.ROOT));
    }

    public static boolean knowsCondition(String id) {
        return id != null && CONDITIONS.containsKey(id.toLowerCase(Locale.ROOT));
    }
}
