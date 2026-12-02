package com.silverenchant;

import com.silverenchant.acquisition.AnvilListener;
import com.silverenchant.acquisition.LootListener;
import com.silverenchant.acquisition.TableListener;
import com.silverenchant.acquisition.VillagerListener;
import com.silverenchant.api.SilverEnchantsAPI;
import com.silverenchant.command.SilverCommand;
import com.silverenchant.condition.ConditionRegistry;
import com.silverenchant.config.Messages;
import com.silverenchant.config.PluginConfig;
import com.silverenchant.diagnostics.Diagnostics;
import com.silverenchant.effect.EffectRegistry;
import com.silverenchant.enchant.EnchantManager;
import com.silverenchant.enchant.EnchantService;
import com.silverenchant.enchant.LoadResult;
import com.silverenchant.enchant.RarityRegistry;
import com.silverenchant.gui.GuiListener;
import com.silverenchant.listener.DisplayListener;
import com.silverenchant.listener.DragDropListener;
import com.silverenchant.listener.TriggerListener;
import com.silverenchant.state.StateListener;
import com.silverenchant.state.StateService;
import com.silverenchant.validation.Issue;
import com.silverenchant.validation.ValidationReport;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class SilverEnchantments extends JavaPlugin {

    /** 首次启动时释放到 enchants/ 的默认附魔文件。 */
    public static final List<String> DEFAULT_ENCHANTS = List.of(
            "lightning.yml",
            "life_steal.yml",
            "venom_aspect.yml",
            "freeze.yml",
            "explosion.yml",
            "shadow_strike.yml",
            "soul_harvest.yml",
            "shield.yml",
            "weaken.yml"
    );

    /**
     * 一次重载的结果。
     *
     * @param accepted     是否整体通过校验并已生效
     * @param report       完整问题清单（含稀有度与附魔两部分）
     * @param enchantCount 重载后实际生效的附魔数量（失败时是旧快照的数量）
     */
    public record ReloadOutcome(boolean accepted, ValidationReport report, int enchantCount) {
    }

    private static SilverEnchantments instance;

    private PluginConfig config;
    private Messages messages;
    private EnchantManager enchants;
    private EnchantService service;
    private DisplayListener displayListener;
    private StateService states;
    private NamespacedKey customTradesKey;

    @Override
    public void onEnable() {
        instance = this;

        saveDefaultConfig();
        config = new PluginConfig(this);
        applyDiagnostics();
        messages = new Messages(this);
        states = new StateService(this);

        EffectRegistry.init();
        ConditionRegistry.init();

        enchants = new EnchantManager(this.getLogger(),
                new File(getDataFolder(), "enchants"),
                name -> saveResource("enchants/" + name, false));
        enchants.ensureDefaults(DEFAULT_ENCHANTS);
        enchants.warnLegacy(getDataFolder());

        List<Issue> issues = new ArrayList<>();
        RarityRegistry.Snapshot rarities = RarityRegistry.read(new File(getDataFolder(), "rarities.yml"), issues);
        if (rarities == null) {
            getLogger().severe("rarities.yml 无法解析，本次启动使用内置默认稀有度");
            rarities = RarityRegistry.defaults();
        }
        RarityRegistry.apply(rarities);
        enchants.log(new ValidationReport(issues));
        enchants.load(rarities.values(), rarities.fallback());

        service = new EnchantService(this);
        customTradesKey = new NamespacedKey(this, "custom_trades");

        registerListeners();
        registerCommands();
        states.start();

        SilverEnchantsAPI.init(this);

        getLogger().info("SilverEnchantments 已启用："
                + enchants.size() + " 个附魔，"
                + EffectRegistry.ids().size() + " 种效果，"
                + ConditionRegistry.ids().size() + " 种条件");
    }

    @Override
    public void onDisable() {
        if (states != null) {
            states.stop();
        }
        instance = null;
    }

    /**
     * 全量重载：先把 rarities.yml 与 enchants/ 全部读成候选快照并校验，
     * 任何一处有错误都不动运行中的配置；全部通过才一次性替换。
     */
    public ReloadOutcome reload() {
        List<Issue> issues = new ArrayList<>();
        RarityRegistry.Snapshot rarities = RarityRegistry.read(new File(getDataFolder(), "rarities.yml"), issues);
        if (rarities == null) {
            ValidationReport report = new ValidationReport(issues);
            return reject(report);
        }

        LoadResult enchantsResult = enchants.prepare(rarities.values(), rarities.fallback());
        issues.addAll(enchantsResult.report().issues());
        ValidationReport report = new ValidationReport(issues);
        if (report.hasErrors()) {
            return reject(report);
        }

        RarityRegistry.apply(rarities);
        enchants.commit(enchantsResult);
        config.load();
        applyDiagnostics();
        messages.load();
        states.reload();
        enchants.log(report);
        if (displayListener != null) {
            displayListener.refreshAll();
        }
        return new ReloadOutcome(true, report, enchants.size());
    }

    /**
     * 把 config.yml 的诊断开关 / 随机种子 / 报表条数应用到 {@link Diagnostics}。
     * 启动与每次成功 reload 后都走这里，保证配置与实际行为一致。
     */
    private void applyDiagnostics() {
        Diagnostics.configure(config.diagnosticsEnabled(),
                config.diagnosticsRandomSeed(), config.diagnosticsTopEntries());
    }

    private ReloadOutcome reject(ValidationReport report) {        enchants.log(report);
        getLogger().severe("配置重载被拒绝：" + report.summary()
                + "，运行中的配置保持不变（" + enchants.size() + " 个附魔）");
        return new ReloadOutcome(false, report, enchants.size());
    }

    /**
     * 干跑：只解析与校验，不改变任何运行状态。
     */
    public ValidationReport validateConfig() {
        List<Issue> issues = new ArrayList<>();
        RarityRegistry.Snapshot rarities = RarityRegistry.read(new File(getDataFolder(), "rarities.yml"), issues);
        if (rarities == null) {
            return new ValidationReport(issues);
        }
        issues.addAll(enchants.prepare(rarities.values(), rarities.fallback()).report().issues());
        return new ValidationReport(issues);
    }

    private void registerListeners() {
        registerListener(new TriggerListener());
        registerListener(new StateListener(states));
        registerListener(new TableListener(this));
        registerListener(new VillagerListener(this));
        registerListener(new LootListener(this));
        registerListener(new AnvilListener(this));
        registerListener(new DragDropListener(this));
        displayListener = new DisplayListener(this);
        registerListener(displayListener);
        registerListener(new GuiListener());
    }

    private void registerCommands() {
        SilverCommand executor = new SilverCommand(this);
        for (String name : List.of("silverenchant", "enchantbook", "enchanthelp")) {
            PluginCommand command = getCommand(name);
            if (command == null) {
                getLogger().warning("plugin.yml 中缺少命令: " + name);
                continue;
            }
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
    }

    private void registerListener(Listener listener) {
        getServer().getPluginManager().registerEvents(listener, this);
    }

    public static SilverEnchantments get() {
        return instance;
    }

    public PluginConfig config() {
        return config;
    }

    public Messages messages() {
        return messages;
    }

    public EnchantManager enchants() {
        return enchants;
    }

    public EnchantService service() {
        return service;
    }

    public StateService states() {
        return states;
    }

    public NamespacedKey customTradesKey() {
        return customTradesKey;
    }
}
