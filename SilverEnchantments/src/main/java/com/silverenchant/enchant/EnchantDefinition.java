package com.silverenchant.enchant;

import com.silverenchant.diagnostics.RandomSource;
import com.silverenchant.effect.Trigger;
import com.silverenchant.expression.ExpressionException;
import com.silverenchant.expression.Expressions;
import com.silverenchant.text.Text;
import com.silverenchant.util.RomanNumerals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 一个附魔的完整定义，全部来自 {@code enchants/**.yml}，代码中不再硬编码任何数值。
 */
public final class EnchantDefinition {

    public enum Type {
        NORMAL, SPECIAL, CURSE;

        public static Type parse(String raw) {
            if (raw == null) {
                return NORMAL;
            }
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "special" -> SPECIAL;
                case "curse" -> CURSE;
                default -> NORMAL;
            };
        }
    }

    /** 单一获取渠道的配置。price 仅村民交易使用。 */
    public record Source(boolean enabled, double weight, int minLevel, int maxLevel, int price) {

        public static Source disabled() {
            return new Source(false, 0, 1, 1, 0);
        }
    }

    public record Acquisition(Source table, Source villager, Source loot, boolean anvil, boolean book) {

        public static Acquisition defaults() {
            return new Acquisition(Source.disabled(), Source.disabled(), Source.disabled(), true, true);
        }
    }

    private final String id;
    private final String displayName;
    private final List<String> description;
    private final int maxLevel;
    private final boolean enabled;
    private final Rarity rarity;
    private final Type type;
    private final Set<org.bukkit.Material> targets;
    private final Set<String> conflicts;
    private final Map<String, String> placeholders;
    private final Acquisition acquisition;
    private final List<EffectConfig> effects;
    private final List<ConditionConfig> conditions;
    private final ResonanceConfig resonance;
    private final Set<String> optionalEffects;
    private final Set<String> optionalConditions;
    private final Set<String> externalTriggers;
    private final Set<Trigger> triggers;
    private final String sourceFile;

    public boolean hasOptionalExtensions() { return !optionalEffects.isEmpty() || !optionalConditions.isEmpty() || !externalTriggers.isEmpty(); }

    /** Missing optional plugins make this entire definition inert rather than running half a sequence. */
    public boolean optionalExtensionsAvailable() {
        for (String id : optionalEffects) if (com.silverenchant.api.OwnedExtensions.effect(id) == null) return false;
        for (String id : optionalConditions) if (com.silverenchant.api.OwnedExtensions.condition(id) == null) return false;
        return true;
    }

    private final String displayNamePlain;

    /**
     * 是否有占位符引用了 {@code random}。这类附魔的变量表不能按等级缓存
     * （每次求值都要重新抽样），退回旧的惰性求值路径。
     */
    private final boolean randomBound;

    /** 按等级缓存的占位符解析结果，下标即等级。惰性填充，值是纯函数，并发写入无害。 */
    private volatile Map<String, Double>[] levelCache;

    private EnchantDefinition(Builder builder) {
        this.id = builder.id;
        this.displayName = builder.displayName;
        this.description = List.copyOf(builder.description);
        this.maxLevel = builder.maxLevel;
        this.enabled = builder.enabled;
        this.rarity = builder.rarity;
        this.type = builder.type;
        this.targets = Collections.unmodifiableSet(builder.targets.isEmpty()
                ? EnumSet.noneOf(org.bukkit.Material.class)
                : EnumSet.copyOf(builder.targets));
        this.conflicts = Collections.unmodifiableSet(new java.util.HashSet<>(builder.conflicts));
        this.placeholders = Collections.unmodifiableMap(new LinkedHashMap<>(builder.placeholders));
        this.acquisition = builder.acquisition;
        this.effects = List.copyOf(builder.effects);
        this.conditions = List.copyOf(builder.conditions);
        this.resonance = builder.resonance;
        var externalEffects = new java.util.HashSet<String>();
        var externalConditions = new java.util.HashSet<String>();
        java.util.function.Predicate<ConditionConfig> collect = leaf -> {
            if (leaf.id().indexOf(':') >= 0) externalConditions.add(leaf.id());
            return false; // visit all leaves
        };
        var actions = new java.util.ArrayList<>(effects);
        if (resonance != null && resonance.effect() != null) actions.add(resonance.effect());
        conditions.forEach(condition -> condition.anyMatching(collect));
        for (EffectConfig effect : actions) {
            if (effect.id().indexOf(':') >= 0) externalEffects.add(effect.id());
            effect.conditions().forEach(condition -> condition.anyMatching(collect));
        }
        var customIds = new java.util.HashSet<String>();
        effects.forEach(effect -> customIds.addAll(effect.externalTriggers()));
        this.externalTriggers = Set.copyOf(customIds);
        this.optionalEffects = Set.copyOf(externalEffects);
        this.optionalConditions = Set.copyOf(externalConditions);
        EnumSet<Trigger> collected = EnumSet.noneOf(Trigger.class);
        for (EffectConfig effect : builder.effects) {
            collected.addAll(effect.triggers());
        }
        this.triggers = Collections.unmodifiableSet(collected);
        this.sourceFile = builder.sourceFile;
        this.displayNamePlain = Text.plain(displayName);
        this.randomBound = referencesRandom(builder.placeholders);
    }

    private static boolean referencesRandom(Map<String, String> placeholders) {
        // 名为 random 的占位符会覆盖内置随机值，这种极端写法同样退回逐次求值
        if (placeholders.containsKey("random")) {
            return true;
        }
        for (String expression : placeholders.values()) {
            if (expression != null && expression.toLowerCase(Locale.ROOT).contains("random")) {
                return true;
            }
        }
        return false;
    }

    public static Builder builder(String id) {
        return new Builder(id);
    }

    // ------------------------------------------------------------------
    // 基础访问器
    // ------------------------------------------------------------------

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String displayNamePlain() {
        return displayNamePlain;
    }

    public List<String> description() {
        return description;
    }

    public int maxLevel() {
        return maxLevel;
    }

    public boolean enabled() {
        return enabled;
    }

    public Rarity rarity() {
        return rarity;
    }

    public Type type() {
        return type;
    }

    public Set<org.bukkit.Material> targets() {
        return targets;
    }

    public Set<String> conflicts() {
        return conflicts;
    }

    public Map<String, String> placeholders() {
        return placeholders;
    }

    public Acquisition acquisition() {
        return acquisition;
    }

    public List<EffectConfig> effects() {
        return effects;
    }

    public List<ConditionConfig> conditions() {
        return conditions;
    }

    public ResonanceConfig resonance() { return resonance; }

    public Set<Trigger> triggers() {
        return triggers;
    }

    public String sourceFile() {
        return sourceFile;
    }

    // ------------------------------------------------------------------
    // 便捷判断
    // ------------------------------------------------------------------

    public boolean applicableTo(org.bukkit.Material material) {
        return targets.contains(material);
    }

    public boolean hasExternalTrigger(String id) { return externalTriggers.contains(id); }

    public boolean hasTrigger(Trigger trigger) {
        return triggers.contains(trigger);
    }

    public boolean supportsBook() {
        return acquisition.book();
    }

    public String levelLabel(int level) {
        return RomanNumerals.toRoman(level);
    }

    public List<String> descriptionAt(int level) {
        List<String> lines = new ArrayList<>(description.size());
        for (String line : description) {
            lines.add(resolveText(line, level));
        }
        return lines;
    }

    // ------------------------------------------------------------------
    // 表达式与占位符
    // ------------------------------------------------------------------

    /**
     * 构建求值上下文：level / max_level / random + 该附魔自定义的 placeholder。
     *
     * <p>占位符只跟等级有关，按等级解析一次后缓存；每次调用只返回一个只读视图。
     * 只有占位符引用了 {@code random} 时，才退回每次重新求值的旧路径。</p>
     */
    public Map<String, Double> variables(int level) {
        Map<String, Double> resolved = cachedPlaceholders(level);
        if (resolved == null) {
            return liveVariables(level);
        }
        return new Variables(resolved);
    }

    /**
     * 旧的逐次求值路径：占位符依赖 {@code random}，或等级超出 {@code 1..maxLevel} 时使用。
     */
    private Map<String, Double> liveVariables(int level) {
        Map<String, Double> memo = new HashMap<>();
        Set<String> resolving = new HashSet<>();
        Map<String, Double> lazy = lazyVariables(level, memo, resolving);

        Map<String, Double> variables = new HashMap<>(8 + placeholders.size() * 2);
        variables.put("level", (double) level);
        variables.put("max_level", (double) maxLevel);
        variables.put("random", lazy.get("random"));

        for (String key : placeholders.keySet()) {
            try {
                variables.put(key, resolvePlaceholder(key, level, memo, resolving));
            } catch (RuntimeException exception) {
                variables.put(key, 0.0);
            }
        }
        return variables;
    }

    /**
     * 某个等级下全部占位符的解析结果，{@code null} 表示该附魔不能缓存。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Double> cachedPlaceholders(int level) {
        if (randomBound || level < 1 || level > maxLevel) {
            return null;
        }
        Map<String, Double>[] table = levelCache;
        if (table == null) {
            synchronized (this) {
                table = levelCache;
                if (table == null) {
                    table = (Map<String, Double>[]) new Map<?, ?>[maxLevel + 1];
                    levelCache = table;
                }
            }
        }
        Map<String, Double> cached = table[level];
        if (cached != null) {
            return cached;
        }

        Map<String, Double> memo = new HashMap<>();
        Set<String> resolving = new HashSet<>();
        Map<String, Double> built = new HashMap<>(8 + placeholders.size() * 2);
        // 先放内置变量，再放占位符：与旧实现一致，同名占位符可以覆盖内置值
        built.put("level", (double) level);
        built.put("max_level", (double) maxLevel);
        for (String key : placeholders.keySet()) {
            try {
                built.put(key, resolvePlaceholder(key, level, memo, resolving));
            } catch (RuntimeException exception) {
                built.put(key, 0.0);
            }
        }
        cached = Collections.unmodifiableMap(built);
        table[level] = cached;
        return cached;
    }

    public double evaluate(String expression, int level) {
        return Expressions.evaluate(expression, variables(level));
    }

    /**
     * 计算单个自定义变量的值，异常（未定义、语法错误、循环引用）直接抛出。
     *
     * <p>{@link #variables(int)} 会把失败静默记成 0（战斗期不能让一个坏变量炸掉整条链路），
     * 加载期校验需要真实原因，所以单独开这个入口。</p>
     */
    public double placeholderValue(String key, int level) {
        String name = key == null ? "" : key.toLowerCase(Locale.ROOT);
        if (!placeholders.containsKey(name)) {
            throw new ExpressionException("未知占位符: %" + name + "%");
        }
        return resolvePlaceholder(name, level, new HashMap<>(), new HashSet<>());
    }

    public boolean hasPlaceholder(String key) {
        return placeholders.containsKey(key == null ? "" : key.toLowerCase(Locale.ROOT));
    }

    /**
     * 惰性变量表：只有表达式真正引用到的占位符才会被求值，
     * 避免互相引用时无条件递归（旧实现会因此把数值全部算成 0）。
     */
    private Map<String, Double> lazyVariables(int level, Map<String, Double> memo, Set<String> resolving) {
        return new java.util.AbstractMap<>() {
            @Override
            public Double get(Object key) {
                String name = String.valueOf(key);
                return switch (name) {
                    case "level" -> (double) level;
                    case "max_level" -> (double) maxLevel;
                    case "random" -> RandomSource.nextDouble();
                    default -> {
                        if (!placeholders.containsKey(name)) {
                            yield null;
                        }
                        yield resolvePlaceholder(name, level, memo, resolving);
                    }
                };
            }

            @Override
            public boolean containsKey(Object key) {
                return get(key) != null;
            }

            @Override
            public Set<Entry<String, Double>> entrySet() {
                return Collections.emptySet();
            }
        };
    }

    private double resolvePlaceholder(String key, int level, Map<String, Double> memo, Set<String> resolving) {
        Double cached = memo.get(key);
        if (cached != null) {
            return cached;
        }
        String expression = placeholders.get(key);
        if (expression == null) {
            throw new ExpressionException("未知占位符: %" + key + "%");
        }
        if (!resolving.add(key)) {
            throw new ExpressionException("占位符存在循环引用: %" + key + "%");
        }

        try {
            double value = Expressions.evaluate(expression, lazyVariables(level, memo, resolving));
            memo.put(key, value);
            return value;
        } finally {
            resolving.remove(key);
        }
    }

    /**
     * 替换描述文本中的占位符。数值占位符保留整数/最多三位小数。
     */
    public String resolveText(String raw, int level) {
        if (raw == null) {
            return "";
        }
        String text = raw;
        if (!placeholders.isEmpty()) {
            // 能缓存时直接取该等级的结果，不再为了显示文本重新求值一遍全部占位符
            Map<String, Double> cached = cachedPlaceholders(level);
            Map<String, Double> memo = cached == null ? new HashMap<>() : null;
            Set<String> resolving = cached == null ? new HashSet<>() : null;
            for (String key : placeholders.keySet()) {
                String token = "%" + key + "%";
                if (!text.contains(token)) {
                    continue;
                }
                String value;
                if (cached != null) {
                    value = Expressions.format(cached.getOrDefault(key, 0.0));
                } else {
                    try {
                        value = Expressions.format(resolvePlaceholder(key, level, memo, resolving));
                    } catch (RuntimeException exception) {
                        value = "0";
                    }
                }
                text = text.replace(token, value);
            }
        }
        text = text.replace("%level%", String.valueOf(level))
                .replace("%max_level%", String.valueOf(maxLevel))
                .replace("%name%", displayNamePlain)
                .replace("%rarity%", rarity.displayName())
                .replace("%id%", id);
        return text.replace("%%", "%");
    }

    // ------------------------------------------------------------------
    // Builder
    // ------------------------------------------------------------------

    public static final class Builder {

        private final String id;
        private String displayName;
        private List<String> description = List.of();
        private int maxLevel = 1;
        private boolean enabled = true;
        private Rarity rarity = Rarity.fallback();
        private Type type = Type.NORMAL;
        private Set<org.bukkit.Material> targets = EnumSet.noneOf(org.bukkit.Material.class);
        private Set<String> conflicts = new java.util.HashSet<>();
        private Map<String, String> placeholders = new LinkedHashMap<>();
        private Acquisition acquisition = Acquisition.defaults();
        private List<EffectConfig> effects = List.of();
        private List<ConditionConfig> conditions = List.of();
        private ResonanceConfig resonance;
        private String sourceFile = "";

        private Builder(String id) {
            this.id = id.toLowerCase(Locale.ROOT);
            this.displayName = id;
        }

        public Builder displayName(String value) {
            this.displayName = value;
            return this;
        }

        public Builder description(List<String> value) {
            this.description = value == null ? List.of() : value;
            return this;
        }

        public Builder maxLevel(int value) {
            this.maxLevel = Math.max(1, value);
            return this;
        }

        public Builder enabled(boolean value) {
            this.enabled = value;
            return this;
        }

        public Builder rarity(Rarity value) {
            this.rarity = value == null ? Rarity.fallback() : value;
            return this;
        }

        public Builder type(Type value) {
            this.type = value == null ? Type.NORMAL : value;
            return this;
        }

        public Builder targets(Set<org.bukkit.Material> value) {
            this.targets = value == null ? EnumSet.noneOf(org.bukkit.Material.class) : value;
            return this;
        }

        public Builder conflicts(Set<String> value) {
            this.conflicts = value == null ? new java.util.HashSet<>() : new java.util.HashSet<>(value);
            return this;
        }

        public Builder placeholders(Map<String, String> value) {
            this.placeholders = value == null ? new LinkedHashMap<>() : new LinkedHashMap<>(value);
            return this;
        }

        public Builder acquisition(Acquisition value) {
            this.acquisition = value == null ? Acquisition.defaults() : value;
            return this;
        }

        public Builder effects(List<EffectConfig> value) {
            this.effects = value == null ? List.of() : value;
            return this;
        }

        public Builder conditions(List<ConditionConfig> value) {
            this.conditions = value == null ? List.of() : value;
            return this;
        }

        public Builder resonance(ResonanceConfig value) {
            this.resonance = value;
            return this;
        }

        public Builder sourceFile(String value) {
            this.sourceFile = value == null ? "" : value;
            return this;
        }

        public EnchantDefinition build() {
            return new EnchantDefinition(this);
        }
    }
}
