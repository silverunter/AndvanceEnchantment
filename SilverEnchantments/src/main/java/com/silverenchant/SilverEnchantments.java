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
import com.silverenchant.effect.PendingEffects;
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
            "weaken.yml",
            "deep_momentum.yml",
            "echo_counter.yml",
            "ore_lantern.yml",
            "tempered_pick.yml",
            "last_stride.yml",
            "emberweave.yml",
            "windstep_bolt.yml",
            "foragers_bounty.yml",
            "harvest_rest.yml",
            "ore_memory.yml",
            "kelp_breath.yml",
            "web_leaper.yml",
            "landing_brace.yml",
            "tracer_bolt.yml",
            "pinpoint_switch.yml",
            "missile_retort.yml",
            "guard_exchange.yml",
            "rush_vault.yml",
            "rally_salute.yml",
            "frost_shatter.yml",
            "field_dressing.yml",
            "tideline_knowledge.yml",
            "patient_net.yml",
            "waterside_camp.yml",
            "undead_forge.yml",
            "tide_reserve.yml",
            "heat_sink.yml",
            "venom_sieve.yml",
            "waking_yield.yml",
            "seed_satchel.yml",
            "glider_chute.yml",
            "storm_scout.yml",
            "menders_caliper.yml",
            "trail_rations.yml",
            "honey_antidote.yml",
            "riptide_coast.yml",
            "canteen_quench.yml",
            "forge_rhythm.yml",
            "dusk_recon.yml",
            "butchers_cut.yml",
            "salvage_line.yml",
            "full_draw.yml",
            "retreat_snap.yml",
            "spectral_relay.yml",
            "rebuff_guard.yml",
            "venom_smoke.yml",
            "longshot.yml",
            "fleece_harvest.yml",
            "gentle_shears.yml",
            "shield_readiness.yml",
            "last_chute.yml",
            "last_beacon.yml",
            "wither_shell.yml",
            "nether_arrival.yml",
            "end_entry.yml",
            "dive_lantern.yml",
            "quarry_anchor.yml",
            "signal_torch.yml",
            "scaffold_safety.yml",
            "restfit.yml",
            "runner_efficiency.yml",
            "clearwater_filter.yml",
            "cave_gleam.yml",
            "berry_share.yml",
            "frozen_footing.yml",
            "shield_temper.yml",
            "pearl_guard.yml",
            "shelter_rest.yml",
            "fractured_buckler.yml",
            "echo_dampener.yml",
            "blast_signal.yml"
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
    private PendingEffects pendingEffects;
    private com.silverenchant.api.MatchRules matchRules;

    public PendingEffects pendingEffects() { return pendingEffects; }

    public com.silverenchant.api.MatchRules matchRules() { return matchRules; }

    public boolean allowsEnchant(org.bukkit.entity.Player player, String id) {
        return config.allowsEnchant(player, id) && (matchRules == null || matchRules.allows(player.getUniqueId(), id));
    }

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
        com.silverenchant.enchant.HtmlConfig.extractStarter(this, "enchantments.html");
        List<Issue> mainIssues = new ArrayList<>();
        var preparedConfig = PluginConfig.prepare(new File(getDataFolder(), "config.yml"), mainIssues);
        if (preparedConfig == null || new ValidationReport(mainIssues).hasErrors()) {
            mainIssues.forEach(issue -> getLogger().severe(issue.format()));
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        config = new PluginConfig(this, preparedConfig);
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

        File rarityFile = new File(getDataFolder(), "rarities.yml");
        if (java.nio.file.Files.notExists(rarityFile.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            saveResource("rarities.yml", false);
        }
        List<Issue> issues = new ArrayList<>();
        RarityRegistry.Snapshot rarities = RarityRegistry.read(rarityFile, issues);
        if (rarities == null) {
            getLogger().severe("rarities.yml 无法解析，本次启动使用内置默认稀有度");
            rarities = RarityRegistry.defaults();
        }
        RarityRegistry.apply(rarities);
        enchants.log(new ValidationReport(issues));
        enchants.load(rarities.values(), rarities.fallback());
        List<Issue> profileIssues = new ArrayList<>();
        PluginConfig.validateMatchProfiles(preparedConfig, id -> {
            var definition = enchants.get(id);
            return definition != null && definition.id().equals(id);
        }, profileIssues);
        if (!profileIssues.isEmpty()) {
            profileIssues.forEach(issue -> getLogger().severe(issue.format()));
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        service = new EnchantService(this);
        customTradesKey = new NamespacedKey(this, "custom_trades");

        pendingEffects = new PendingEffects((ticks, callback) -> getServer().getScheduler()
                .runTaskLater(this, callback, ticks)::cancel);
        pendingEffects.configure(config.delayLimits());
        matchRules = new com.silverenchant.api.MatchRules(pendingEffects::cancelOwner, states.store()::clearPartition);
        hologram = new com.silverenchant.gui.HologramCatalog(this);
        registerListeners();
        registerCommands();
        states.start();

        triggerListener.refreshPeriodic(this);
        SilverEnchantsAPI.init(this);

        getLogger().info("SilverEnchantments 已启用："
                + enchants.size() + " 个附魔，"
                + EffectRegistry.ids().size() + " 种效果，"
                + ConditionRegistry.ids().size() + " 种条件");
    }

    @Override
    public void onDisable() {
        if (hologram != null) hologram.closeAll();
        if (triggerListener != null) { triggerListener.stopPeriodic(); triggerListener.resetLanding(); triggerListener.resetCombat(); }
        SilverEnchantsAPI.init(null);
        com.silverenchant.api.OwnedExtensions.clear();
        if (matchRules != null) matchRules.clear();
        if (pendingEffects != null) pendingEffects.cancelAll();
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
        var preparedConfig = PluginConfig.prepare(new File(getDataFolder(), "config.yml"), issues);
        if (preparedConfig == null || new ValidationReport(issues).hasErrors()) return reject(new ValidationReport(issues));
        RarityRegistry.Snapshot rarities = RarityRegistry.read(new File(getDataFolder(), "rarities.yml"), issues);
        if (rarities == null) {
            ValidationReport report = new ValidationReport(issues);
            return reject(report);
        }

        LoadResult enchantsResult = enchants.prepare(rarities.values(), rarities.fallback());
        issues.addAll(enchantsResult.report().issues());
        PluginConfig.validateMatchProfiles(preparedConfig, enchantsResult.snapshot().byId()::containsKey, issues);
        ValidationReport report = new ValidationReport(issues);
        if (report.hasErrors()) {
            return reject(report);
        }

        RarityRegistry.apply(rarities);
        if (pendingEffects != null) pendingEffects.cancelAll();
        enchants.commit(enchantsResult);
        if (hologram != null) hologram.closeAll();
        // Keep Bukkit's raw config view in sync; effect code uses only the validated candidate.
        reloadConfig();
        config.apply(preparedConfig);
        if (pendingEffects != null) pendingEffects.configure(config.delayLimits());
        applyDiagnostics();
        messages.load();
        states.reload();
        if (triggerListener != null) { triggerListener.refreshPeriodic(this); triggerListener.resetCombat(); }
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

    private ReloadOutcome reject(ValidationReport report) {
        enchants.log(report);
        getLogger().severe("配置重载被拒绝：" + report.summary()
                + "，运行中的配置保持不变（" + enchants.size() + " 个附魔）");
        return new ReloadOutcome(false, report, enchants.size());
    }

    /**
     * 干跑：只解析与校验，不改变任何运行状态。
     */
    public ValidationReport validateConfig() {
        List<Issue> issues = new ArrayList<>();
        var prepared = PluginConfig.prepare(new File(getDataFolder(), "config.yml"), issues);
        RarityRegistry.Snapshot rarities = RarityRegistry.read(new File(getDataFolder(), "rarities.yml"), issues);
        if (rarities == null) {
            return new ValidationReport(issues);
        }
        var candidate = enchants.prepare(rarities.values(), rarities.fallback());
        issues.addAll(candidate.report().issues());
        if (prepared != null) PluginConfig.validateMatchProfiles(prepared, candidate.snapshot().byId()::containsKey, issues);
        return new ValidationReport(issues);
    }

    private TriggerListener triggerListener;

    public TriggerListener triggerListener() { return triggerListener; }

    private void registerListeners() {
        triggerListener = new TriggerListener();
        registerListener(triggerListener);
        registerListener(new org.bukkit.event.Listener() {
            @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.LOWEST)
            public void onLeaveWorld(org.bukkit.event.player.PlayerChangedWorldEvent event) {
                matchRules.release(event.getPlayer().getUniqueId());
                pendingEffects.cancelOwner(event.getPlayer().getUniqueId());
            }

            @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
            public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
                matchRules.release(event.getPlayer().getUniqueId());
                pendingEffects.cancelOwner(event.getPlayer().getUniqueId());
            }

            @org.bukkit.event.EventHandler
            public void onDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
                pendingEffects.cancelOwner(event.getEntity().getUniqueId());
            }

            @org.bukkit.event.EventHandler
            public void onIntegrationDisabled(org.bukkit.event.server.PluginDisableEvent event) {
                com.silverenchant.api.OwnedExtensions.releaseOwner(event.getPlugin());
                matchRules.releaseOwner(event.getPlugin());
            }
        });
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

    private com.silverenchant.gui.HologramCatalog hologram;

    public com.silverenchant.gui.HologramCatalog hologram() { return hologram; }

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
