package com.silverenchant.config;

import com.silverenchant.validation.Issue;
import com.silverenchant.effect.PendingEffects;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.function.Predicate;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.entity.Player;

/**
 * config.yml 的类型化封装。所有值都在 {@link #load()} 中一次性读取，
 * 战斗热路径上不再访问 FileConfiguration。
 */
public final class PluginConfig {

    private final JavaPlugin plugin;

    private Set<String> effectsDisabledWorlds = Set.of();
    private static final String WORLD_ENCHANT_RULES = "settings.world-enchant-rules";
    private java.util.Map<String, Set<String>> worldEnchantRules = java.util.Map.of();
    private static final String MATCH_RULES = "settings.match-enchant-profiles";
    private java.util.Map<String, Set<String>> matchProfiles = java.util.Map.of();
    private boolean debug;
    private int maxEnchantsPerItem;

    private boolean displayEnabled;
    private String displayFormat;
    private boolean displayDescription;
    private int displayDescriptionThreshold;
    private String displayDescriptionPrefix;
    private boolean displayNumerals;
    private int displayNumeralThreshold;
    private boolean displayGlow;

    private boolean tableEnabled;
    private double tableBaseChance;
    private int tableMaxEnchants;
    private double tableChanceReduction;
    private double tableBookMultiplier;
    private double tableLevelCurve;
    private int tableMaxLevel;

    private boolean villagerEnabled;
    private double villagerPassThroughChance;
    private int villagerMaxTrades;

    private boolean lootEnabled;
    private double lootChance;
    private int lootMaxEnchants;
    private List<String> lootFilters;

    private boolean anvilEnabled;
    private double anvilBaseCost;
    private double anvilCostPerLevel;
    private java.util.Map<String, Double> anvilRarityMultipliers;
    private static final String ANVIL_RARITY_MULTIPLIERS = "anvil.rarity-cost-multipliers";
    private int anvilMaxRepairCost;
    private int anvilEnchantLimit;

    private boolean dragDropEnabled;
    private int dragDropCostLevels;

    private int chainMaxDepth;
    private int chainEffectBudget;
    private boolean chainAllowDerivedTriggers;
    private PendingEffects.Limits delayLimits = PendingEffects.Limits.DEFAULT;

    public PendingEffects.Limits delayLimits() { return delayLimits; }

    private boolean diagnosticsEnabled;
    private long diagnosticsRandomSeed;
    private int diagnosticsTopEntries;

    private boolean stateEnabled;
    private int stateMaxEntries;
    private int stateSweepInterval;
    private int stateDefaultDuration;

    public PluginConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        load();
    }

    /** Read and validate without changing the plugin's live config or pending task queue. */
    public static YamlConfiguration prepare(File file, List<Issue> issues) {
        YamlConfiguration candidate = new YamlConfiguration();
        try {
            candidate.load(file);
        } catch (IOException | InvalidConfigurationException exception) {
            issues.add(Issue.error("config.yml", null, "无法读取有效 YAML：" + exception.getMessage()));
            return null;
        }
        expect(candidate, issues, value -> value instanceof ConfigurationSection, "应为配置段",
                "settings", "chain", "delay", "state", "diagnostics", "display", "enchanting-table",
                "villager", "loot", "anvil", "drag-and-drop");
        expect(candidate, issues, value -> value instanceof Boolean, "应为布尔值 true/false",
                "settings.debug", "chain.allow-derived-triggers", "state.enabled", "diagnostics.enabled",
                "display.enabled", "display.description", "display.numerals", "display.glow",
                "enchanting-table.enabled", "villager.enabled", "loot.enabled", "anvil.enabled", "drag-and-drop.enabled");
        expect(candidate, issues, value -> value instanceof Integer, "应为整数",
                "settings.max-enchants-per-item", "chain.max-depth", "chain.effect-budget", "state.max-entries",
                "state.sweep-interval", "state.default-duration", "diagnostics.top-entries", "display.description-threshold",
                "display.numeral-threshold", "enchanting-table.max-enchants", "enchanting-table.max-level",
                "villager.max-trades", "loot.max-enchants", "anvil.max-repair-cost", "anvil.enchant-limit", "drag-and-drop.cost-levels");
        expect(candidate, issues, value -> value instanceof Integer || value instanceof Long, "应为 64 位整数",
                "diagnostics.random-seed");
        expect(candidate, issues, value -> value instanceof Number number && Double.isFinite(number.doubleValue()), "应为有限数值",
                "enchanting-table.base-chance", "enchanting-table.chance-reduction", "enchanting-table.book-multiplier",
                "enchanting-table.level-curve", "villager.pass-through-chance", "loot.chance", "anvil.base-cost", "anvil.cost-per-level");
        expect(candidate, issues, value -> value instanceof String, "应为字符串", "display.format", "display.description-prefix");
        expect(candidate, issues, value -> value instanceof List<?> list
                        && list.stream().allMatch(item -> item instanceof String s && !s.isBlank()),
                "应为非空白字符串组成的列表（可为空）", "settings.effects-disabled-worlds", "loot.filters");
        readWorldEnchantRules(candidate.get(WORLD_ENCHANT_RULES), issues);
        readMatchProfiles(candidate.get(MATCH_RULES), issues);
        var pricing = candidate.get(ANVIL_RARITY_MULTIPLIERS);
        if (pricing instanceof ConfigurationSection section) {
            for (var entry : section.getValues(false).entrySet()) {
                if (!validRarityMultiplier(entry.getKey(), entry.getValue())) {
                    issues.add(Issue.error("config.yml", ANVIL_RARITY_MULTIPLIERS + "." + entry.getKey(),
                            "稀有度 ID 应为小写字母、数字、下划线或连字符，倍率须在 0.25–10 之间"));
                }
            }
        } else if (pricing != null) {
            issues.add(Issue.error("config.yml", ANVIL_RARITY_MULTIPLIERS, "应为稀有度与价格倍率的映射"));
        }
        limit(candidate, issues, "delay.max-ticks", PendingEffects.MAX_DELAY_TICKS);
        limit(candidate, issues, "delay.max-pending", PendingEffects.MAX_PENDING);
        limit(candidate, issues, "delay.max-per-player", PendingEffects.MAX_PER_PLAYER);
        return candidate;
    }

    private static java.util.Map<String, Set<String>> readWorldEnchantRules(Object raw, List<Issue> issues) {
        if (raw == null) return java.util.Map.of();
        if (!(raw instanceof List<?> rules) || rules.size() > 128) {
            issues.add(Issue.error("config.yml", WORLD_ENCHANT_RULES, "应为最多 128 项的世界规则列表"));
            return java.util.Map.of();
        }
        var result = new java.util.HashMap<String, Set<String>>();
        for (int i = 0; i < rules.size(); i++) {
            String path = WORLD_ENCHANT_RULES + "[" + i + "]";
            if (!(rules.get(i) instanceof java.util.Map<?, ?> rule) || rule.size() != 2
                    || !(rule.get("world") instanceof String world) || world.isBlank()
                    || !world.equals(world.strip())
                    || !(rule.get("disabled-enchants") instanceof List<?> names) || names.isEmpty() || names.size() > 128
                    || names.stream().anyMatch(item -> !(item instanceof String id) || !id.matches("[a-z0-9_\\-]{1,64}"))) {
                issues.add(Issue.error("config.yml", path, "应包含精确世界名 world 与 1–128 个小写附魔 ID：disabled-enchants"));
                continue;
            }
            var ids = new java.util.HashSet<String>();
            for (var name : names) ids.add((String)name);
            if (result.putIfAbsent(world, Set.copyOf(ids)) != null) {
                issues.add(Issue.error("config.yml", path + ".world", "同一世界不能重复配置"));
            }
        }
        return java.util.Map.copyOf(result);
    }

    private static java.util.Map<String, Set<String>> readMatchProfiles(Object raw, List<Issue> issues) {
        if (raw == null) return java.util.Map.of();
        if (!(raw instanceof ConfigurationSection section) || section.getKeys(false).size() > 128) {
            issues.add(Issue.error("config.yml", MATCH_RULES, "Expected a mapping of up to 128 match profiles"));
            return java.util.Map.of();
        }
        var result = new java.util.HashMap<String, Set<String>>();
        for (var entry : section.getValues(false).entrySet()) {
            if (!entry.getKey().matches("[a-z0-9_-]{1,64}") || !(entry.getValue() instanceof List<?> ids)
                    || ids.isEmpty() || ids.size() > 128
                    || ids.stream().anyMatch(value -> !(value instanceof String id) || !id.matches("[a-z0-9_-]{1,64}"))) {
                issues.add(Issue.error("config.yml", MATCH_RULES + "." + entry.getKey(),
                        "Expected a lowercase profile ID mapped to 1-128 canonical enchantment IDs"));
                continue;
            }
            var disabled = new java.util.HashSet<String>();
            for (Object id : ids) disabled.add((String) id);
            result.put(entry.getKey(), Set.copyOf(disabled));
        }
        return java.util.Map.copyOf(result);
    }

    public static void validateMatchProfiles(FileConfiguration source, java.util.function.Predicate<String> known,
                                             List<Issue> issues) {
        readMatchProfiles(source.get(MATCH_RULES), new java.util.ArrayList<>()).forEach((profile, disabled) -> {
            for (String id : disabled) if (!known.test(id)) {
                issues.add(Issue.error("config.yml", MATCH_RULES + "." + profile, "Unknown canonical enchantment: " + id));
            }
        });
    }

    public Set<String> matchProfile(String profile) {
        if (profile == null) throw new IllegalArgumentException("Missing match profile");
        Set<String> disabled = matchProfiles.get(profile);
        if (disabled == null) throw new IllegalArgumentException("Unknown match profile: " + profile);
        return disabled;
    }

    private static boolean validRarityMultiplier(String id, Object value) {
        return id.matches("[a-z0-9_-]{1,48}") && value instanceof Number n
                && n.doubleValue() >= 0.25 && n.doubleValue() <= 10;
    }

    private static void limit(YamlConfiguration config, List<Issue> issues, String key, int max) {
        Object value = config.get(key);
        if (value != null && (!(value instanceof Integer n) || n < 1 || n > max)) {
            issues.add(Issue.error("config.yml", key, "应为 1–" + max + " 之间的整数"));
        }
    }

    private static void expect(YamlConfiguration config, List<Issue> issues,
                               Predicate<Object> valid, String hint, String... keys) {
        for (String key : keys) {
            Object value = config.get(key);
            if (value != null && !valid.test(value)) issues.add(Issue.error("config.yml", key, hint));
        }
    }

    public PluginConfig(JavaPlugin plugin, FileConfiguration prepared) {
        this.plugin = plugin;
        apply(prepared);
    }

    public void load() {
        plugin.reloadConfig();
        apply(plugin.getConfig());
    }

    public void apply(FileConfiguration config) {
        effectsDisabledWorlds = Set.copyOf(config.getStringList("settings.effects-disabled-worlds").stream()
                .map(String::trim).filter(name -> !name.isEmpty()).toList());
        worldEnchantRules = readWorldEnchantRules(config.get(WORLD_ENCHANT_RULES), new java.util.ArrayList<>());
        matchProfiles = readMatchProfiles(config.get(MATCH_RULES), new java.util.ArrayList<>());
        debug = config.getBoolean("settings.debug", false);
        maxEnchantsPerItem = Math.max(0, config.getInt("settings.max-enchants-per-item", 6));

        displayEnabled = config.getBoolean("display.enabled", true);
        displayFormat = config.getString("display.format", "<rarity>%name% %level%");
        displayDescription = config.getBoolean("display.description", true);
        displayDescriptionThreshold = config.getInt("display.description-threshold", 6);
        displayDescriptionPrefix = config.getString("display.description-prefix", "<dark_gray>  ");
        displayNumerals = config.getBoolean("display.numerals", true);
        displayNumeralThreshold = config.getInt("display.numeral-threshold", 10);
        displayGlow = config.getBoolean("display.glow", true);

        tableEnabled = config.getBoolean("enchanting-table.enabled", true);
        tableBaseChance = clamp(config.getDouble("enchanting-table.base-chance", 0.55), 0, 1);
        tableMaxEnchants = Math.max(1, config.getInt("enchanting-table.max-enchants", 3));
        tableChanceReduction = Math.max(1.0, config.getDouble("enchanting-table.chance-reduction", 2.5));
        tableBookMultiplier = clamp(config.getDouble("enchanting-table.book-multiplier", 0.5), 0, 5);
        tableLevelCurve = Math.max(1.0, config.getDouble("enchanting-table.level-curve", 1.6));
        tableMaxLevel = Math.max(1, config.getInt("enchanting-table.max-level", 30));

        villagerEnabled = config.getBoolean("villager.enabled", true);
        villagerPassThroughChance = clamp(config.getDouble("villager.pass-through-chance", 0.25), 0, 1);
        villagerMaxTrades = Math.max(0, config.getInt("villager.max-trades", 2));

        lootEnabled = config.getBoolean("loot.enabled", true);
        lootChance = clamp(config.getDouble("loot.chance", 0.18), 0, 1);
        lootMaxEnchants = Math.max(1, config.getInt("loot.max-enchants", 2));
        lootFilters = config.getStringList("loot.filters").stream()
                .map(filter -> filter.toLowerCase(Locale.ROOT))
                .toList();

        anvilEnabled = config.getBoolean("anvil.enabled", true);
        anvilBaseCost = Math.max(0, config.getDouble("anvil.base-cost", 4));
        anvilCostPerLevel = Math.max(0, config.getDouble("anvil.cost-per-level", 2));
        var pricing = config.getConfigurationSection(ANVIL_RARITY_MULTIPLIERS);
        var multipliers = new java.util.HashMap<String, Double>();
        if (pricing != null) pricing.getValues(false).forEach((id, value) -> {
            if (validRarityMultiplier(id, value)) multipliers.put(id, ((Number) value).doubleValue());
        });
        anvilRarityMultipliers = java.util.Map.copyOf(multipliers);
        anvilMaxRepairCost = config.getInt("anvil.max-repair-cost", 40);
        anvilEnchantLimit = config.getInt("anvil.enchant-limit", -1);

        dragDropEnabled = config.getBoolean("drag-and-drop.enabled", false);
        dragDropCostLevels = Math.max(0, config.getInt("drag-and-drop.cost-levels", 1));

        chainMaxDepth = clampInt(config.getInt("chain.max-depth", 2), 0, 8);
        chainEffectBudget = clampInt(config.getInt("chain.effect-budget", 128), 1, 4096);
        chainAllowDerivedTriggers = config.getBoolean("chain.allow-derived-triggers", true);
        delayLimits = new PendingEffects.Limits(
                clampInt(config.getInt("delay.max-ticks", PendingEffects.MAX_DELAY_TICKS), 1, PendingEffects.MAX_DELAY_TICKS),
                clampInt(config.getInt("delay.max-pending", PendingEffects.MAX_PENDING), 1, PendingEffects.MAX_PENDING),
                clampInt(config.getInt("delay.max-per-player", PendingEffects.MAX_PER_PLAYER), 1, PendingEffects.MAX_PER_PLAYER));

        diagnosticsEnabled = config.getBoolean("diagnostics.enabled", false);
        diagnosticsRandomSeed = config.getLong("diagnostics.random-seed", 0L);
        diagnosticsTopEntries = clampInt(config.getInt("diagnostics.top-entries", 8), 1, 64);

        stateEnabled = config.getBoolean("state.enabled", true);
        stateMaxEntries = clampInt(config.getInt("state.max-entries", 4096), 64, 262_144);
        stateSweepInterval = clampInt(config.getInt("state.sweep-interval", 100), 20, 72_000);
        stateDefaultDuration = clampInt(config.getInt("state.default-duration", 8), 1, 3_600);
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public JavaPlugin plugin() {
        return plugin;
    }

    /** An empty deny list preserves existing behavior. Entries are exact Bukkit world names. */
    public boolean allowsEffects(Player player) {
        return effectsDisabledWorlds.isEmpty() || allowsEffects(player.getWorld().getName());
    }

    public boolean allowsEffects(String worldName) {
        return !effectsDisabledWorlds.contains(worldName);
    }

    /** Supplement the all-effects world switch without changing the equipment or stored enchantments. */
    public boolean allowsEnchant(Player player, String id) {
        if (worldEnchantRules.isEmpty()) return true;
        return allowsEnchant(player.getWorld().getName(), id);
    }

    public boolean allowsEnchant(String worldName, String id) {
        Set<String> disabled = worldEnchantRules.get(worldName);
        return disabled == null || !disabled.contains(id);
    }

    public boolean debug() {
        return debug;
    }

    public int maxEnchantsPerItem() {
        return maxEnchantsPerItem;
    }

    public boolean displayEnabled() {
        return displayEnabled;
    }

    public String displayFormat() {
        return displayFormat;
    }

    public boolean displayDescription() {
        return displayDescription;
    }

    public int displayDescriptionThreshold() {
        return displayDescriptionThreshold;
    }

    public String displayDescriptionPrefix() {
        return displayDescriptionPrefix;
    }

    public boolean displayNumerals() {
        return displayNumerals;
    }

    public int displayNumeralThreshold() {
        return displayNumeralThreshold;
    }

    public boolean displayGlow() {
        return displayGlow;
    }

    public boolean tableEnabled() {
        return tableEnabled;
    }

    public double tableBaseChance() {
        return tableBaseChance;
    }

    public int tableMaxEnchants() {
        return tableMaxEnchants;
    }

    public double tableChanceReduction() {
        return tableChanceReduction;
    }

    public double tableBookMultiplier() {
        return tableBookMultiplier;
    }

    public double tableLevelCurve() {
        return tableLevelCurve;
    }

    public int tableMaxLevel() {
        return tableMaxLevel;
    }

    public boolean villagerEnabled() {
        return villagerEnabled;
    }

    public double villagerPassThroughChance() {
        return villagerPassThroughChance;
    }

    public int villagerMaxTrades() {
        return villagerMaxTrades;
    }

    public boolean lootEnabled() {
        return lootEnabled;
    }

    public double lootChance() {
        return lootChance;
    }

    public int lootMaxEnchants() {
        return lootMaxEnchants;
    }

    public List<String> lootFilters() {
        return lootFilters;
    }

    public boolean anvilEnabled() {
        return anvilEnabled;
    }

    public double anvilBaseCost() {
        return anvilBaseCost;
    }

    public double anvilCostPerLevel() {
        return anvilCostPerLevel;
    }

    public double anvilCost(String rarity, int level) {
        return (anvilBaseCost + anvilCostPerLevel * level) * anvilRarityMultipliers.getOrDefault(rarity, 1.0);
    }

    public int anvilMaxRepairCost() {
        return anvilMaxRepairCost;
    }

    public int anvilEnchantLimit() {
        return anvilEnchantLimit;
    }

    public boolean dragDropEnabled() {
        return dragDropEnabled;
    }

    public int dragDropCostLevels() {
        return dragDropCostLevels;
    }

    /** 衍生事件的深度上限：0 = 附魔不能造成二次触发，1 = 只允许一层衍生。 */
    public int chainMaxDepth() {
        return chainMaxDepth;
    }

    /** 单条触发链最多执行多少次效果，兜住宽链表。 */
    public int chainEffectBudget() {
        return chainEffectBudget;
    }

    /** 附魔造成的伤害是否还能触发附魔。 */
    public boolean chainAllowDerivedTriggers() {
        return chainAllowDerivedTriggers;
    }

    /** 是否开启诊断统计；关闭时埋点只做一次 volatile 读。 */
    public boolean diagnosticsEnabled() {
        return diagnosticsEnabled;
    }

    /** 随机种子，0 = 系统随机（不可复现）。 */
    public long diagnosticsRandomSeed() {
        return diagnosticsRandomSeed;
    }

    /** /se diag 每类统计展示的条数。 */
    public int diagnosticsTopEntries() {
        return diagnosticsTopEntries;
    }

    /** 是否启用通用状态与冷却。 */
    public boolean stateEnabled() {
        return stateEnabled;
    }

    /** 状态条目上限（状态与冷却各自计算）。 */
    public int stateMaxEntries() {
        return stateMaxEntries;
    }

    /** 过期状态清扫间隔（tick）。 */
    public int stateSweepInterval() {
        return stateSweepInterval;
    }

    /** TARGET / PAIR 作用域没写 duration 时使用的默认持续时间（秒）。 */
    public int stateDefaultDuration() {
        return stateDefaultDuration;
    }
}
