package com.silverenchant.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Locale;

/**
 * config.yml 的类型化封装。所有值都在 {@link #load()} 中一次性读取，
 * 战斗热路径上不再访问 FileConfiguration。
 */
public final class PluginConfig {

    private final JavaPlugin plugin;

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
    private int anvilMaxRepairCost;
    private int anvilEnchantLimit;

    private boolean dragDropEnabled;
    private int dragDropCostLevels;

    private int chainMaxDepth;
    private int chainEffectBudget;
    private boolean chainAllowDerivedTriggers;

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

    public void load() {
        plugin.reloadConfig();
        FileConfiguration config = plugin.getConfig();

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
        anvilMaxRepairCost = config.getInt("anvil.max-repair-cost", 40);
        anvilEnchantLimit = config.getInt("anvil.enchant-limit", -1);

        dragDropEnabled = config.getBoolean("drag-and-drop.enabled", false);
        dragDropCostLevels = Math.max(0, config.getInt("drag-and-drop.cost-levels", 1));

        chainMaxDepth = clampInt(config.getInt("chain.max-depth", 2), 0, 8);
        chainEffectBudget = clampInt(config.getInt("chain.effect-budget", 128), 1, 4096);
        chainAllowDerivedTriggers = config.getBoolean("chain.allow-derived-triggers", true);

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
