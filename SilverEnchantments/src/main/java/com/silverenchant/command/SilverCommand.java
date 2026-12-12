package com.silverenchant.command;

import com.silverenchant.SilverEnchantments;
import com.silverenchant.diagnostics.DiagRow;
import com.silverenchant.effect.Trigger;
import com.silverenchant.diagnostics.DiagSnapshot;
import com.silverenchant.diagnostics.Diagnostics;
import com.silverenchant.diagnostics.RandomSource;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantService;
import com.silverenchant.enchant.EnchantSearch;
import com.silverenchant.enchant.EnchantStorage;
import com.silverenchant.enchant.EnchantTargets;
import com.silverenchant.enchant.RarityRegistry;
import com.silverenchant.gui.EnchantBrowserGui;
import com.silverenchant.gui.EquipmentGui;
import com.silverenchant.state.StateStore;
import com.silverenchant.text.Layout;
import com.silverenchant.util.ItemUtils;
import com.silverenchant.util.RomanNumerals;
import com.silverenchant.validation.ValidationReport;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public final class SilverCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS = List.of(
            "help", "list", "info", "apply", "remove", "give", "book", "holo", "holopack", "holoclose", "equipment", "reload", "validate", "export", "simulate", "diag", "state");

    /** 聊天栏里最多展示多少条配置问题，其余的写到控制台。 */
    private static final int MAX_ISSUES_IN_CHAT = 5;

    private final SilverEnchantments plugin;

    public SilverCommand(SilverEnchantments plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("enchantbook")) {
            return openBook(sender, String.join(" ", args));
        }
        if (name.equals("enchanthelp")) {
            sendHelp(sender);
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help" -> sendHelp(sender);
            case "list" -> list(sender, args);
            case "info" -> info(sender, args);
            case "apply" -> apply(sender, args);
            case "remove" -> remove(sender, args);
            case "give" -> give(sender, args);
            case "book" -> openBook(sender, String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
            case "holo", "holopack" -> openBook(sender,
                    String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)), sub.equals("holopack") ? 2 : 1);
            case "holoclose" -> {
                if (sender instanceof Player player) plugin.hologram().close(player);
                else plugin.messages().send(sender, "player-only");
            }
            case "equipment" -> openEquipment(sender);
            case "reload" -> reload(sender);
            case "validate" -> {
                if (args.length == 1) validate(sender);
                else if (args[1].equalsIgnoreCase("import")) previewImport(sender, args);
                else if (allowed(sender, "validate")) plugin.messages().send(sender, "usage", "usage",
                        consoleAdmin(sender) ? "/se validate | /se validate import <file.yml>" : "/se validate");
                else plugin.messages().send(sender, "no-permission");
            }
            case "export" -> exportEnchant(sender, args);
            case "simulate" -> simulate(sender, args);
            case "diag" -> diag(sender, args);
            case "state" -> state(sender, args);
            default -> plugin.messages().send(sender, "usage", "usage", "/se help");
        }
        return true;
    }

    // ------------------------------------------------------------------

    private void sendHelp(CommandSender sender) {
        plugin.messages().sendList(sender, "help-header");
        plugin.messages().sendList(sender, "help");
        if (consoleAdmin(sender)) {
            sender.sendMessage("/se validate import <file.yml> - 仅预检 imports/ 中的配置");
            sender.sendMessage("/se export <file.yml> - 导出校验过的根目录配置");
            sender.sendMessage("/se simulate <id> <trigger> [world] - 只读触发预演");
        }
        plugin.messages().sendRaw(sender, "help-footer", "count", plugin.enchants().size());
    }

    private void simulate(CommandSender sender, String[] args) {
        if (!consoleAdmin(sender)) {
            plugin.messages().send(sender, "no-permission");
            return;
        }
        if (args.length < 3 || args.length > 4) {
            plugin.messages().send(sender, "usage", "usage", "/se simulate <id> <trigger> [world]");
            return;
        }
        var definition = plugin.enchants().get(args[1]);
        var trigger = Trigger.parse(args[2]);
        if (definition == null || trigger == null) {
            sender.sendMessage(definition == null ? "未知附魔 ID。" : "未知触发器；可用 Tab 补全。");
            return;
        }
        String world = args.length == 4 ? args[3] : null;
        if (world != null && Bukkit.getWorlds().stream().noneMatch(candidate -> candidate.getName().equals(world))) {
            sender.sendMessage("找不到名称完全匹配的已加载世界。");
            return;
        }
        sender.sendMessage("只读预演：" + definition.id() + " / " + trigger.id()
                + (world == null ? "（未检查世界规则）" : " / " + world));
        if (!definition.enabled()) {
            sender.sendMessage("附魔未启用。");
            return;
        }
        if (world != null && (!plugin.config().allowsEffects(world) || !plugin.config().allowsEnchant(world, definition.id()))) {
            sender.sendMessage("该世界禁止此附魔触发。");
            return;
        }
        var matching = definition.effects().stream().filter(effect -> effect.runsOn(trigger)).toList();
        sender.sendMessage("匹配效果：" + matching.size() + "；附魔级条件组：" + definition.conditions().size());
        for (int i = 0; i < Math.min(20, matching.size()); i++) {
            var effect = matching.get(i);
            sender.sendMessage((i + 1) + ". " + effect.id() + " | 延迟=" + effect.delayTicks()
                    + " tick | 条件组=" + effect.conditions().size()
                    + (effect.hasCooldown() ? " | 有冷却" : ""));
        }
        if (matching.size() > 20) sender.sendMessage("仅展示前 20 个匹配效果。");
        if (definition.resonance() != null && definition.resonance().enabled()
                && definition.resonance().effect().runsOn(trigger)) {
            sender.sendMessage("另有共鸣候选：需要按实际装备和条件判断。");
        }
        sender.sendMessage("仅列候选；不计算实际装备、条件、冷却或随机结果，也不执行效果。");
    }

    private void list(CommandSender sender, String[] args) {
        if (!sender.hasPermission("silverenchant.use")) {
            plugin.messages().send(sender, "no-permission");
            return;
        }

        int page = 1;
        if (args.length >= 2) {
            try {
                page = Math.max(1, Integer.parseInt(args[1]));
            } catch (NumberFormatException ignored) {
            }
        }

        List<EnchantDefinition> all = new ArrayList<>(plugin.enchants().all());
        all.sort((first, second) -> first.id().compareTo(second.id()));
        int perPage = 10;
        int pages = Math.max(1, (all.size() + perPage - 1) / perPage);
        page = Math.min(page, pages);

        plugin.messages().sendRaw(sender, "list-header", "count", all.size());
        int start = (page - 1) * perPage;
        for (int index = start; index < Math.min(all.size(), start + perPage); index++) {
            EnchantDefinition definition = all.get(index);
            String name = definition.rarity().color() + definition.displayName();
            Component entry = plugin.messages().component("list-entry",
                    "name", name,
                    "id", definition.id(),
                    "max", RomanNumerals.toRoman(definition.maxLevel()));
            Component hover = plugin.messages().component("list-hover", "name", name);
            sender.sendMessage(entry
                    .clickEvent(ClickEvent.runCommand("/se info " + definition.id()))
                    .hoverEvent(HoverEvent.showText(hover)));
        }
        plugin.messages().sendRaw(sender, "list-footer",
                "page", page, "pages", pages, "next", Math.min(pages, page + 1));
    }

    private void info(CommandSender sender, String[] args) {
        if (!sender.hasPermission("silverenchant.use")) {
            plugin.messages().send(sender, "no-permission");
            return;
        }
        if (args.length < 2) {
            plugin.messages().send(sender, "usage", "usage", "/se info <id>");
            return;
        }

        EnchantDefinition definition = plugin.enchants().get(args[1]);
        if (definition == null) {
            plugin.messages().send(sender, "unknown-enchant", "id", args[1]);
            return;
        }

        plugin.messages().sendRaw(sender, "info-header",
                "name", definition.rarity().color() + definition.displayName());

        line(sender, "ID", "<white>" + definition.id());
        line(sender, "稀有度", Layout.rarityBar(definition.rarity()) + " "
                + definition.rarity().color() + definition.rarity().displayName());
        line(sender, "等级", "<white>" + RomanNumerals.toRoman(definition.maxLevel())
                + " <dark_gray>(" + definition.maxLevel() + " 级)");
        line(sender, "类型", "<white>" + typeName(definition));
        line(sender, "状态", definition.enabled() ? "<green>启用" : "<red>禁用");
        line(sender, "适用", "<white>" + String.join("、", EnchantTargets.describe(definition.targets())));
        line(sender, "冲突", definition.conflicts().isEmpty()
                ? "<green>无"
                : "<red>" + String.join("、", definition.conflicts()));
        line(sender, "效果", "<white>" + definition.effects().size() + " 个");

        if (!definition.description().isEmpty()) {
            divider(sender);
            section(sender, "附魔描述");
            for (String description : definition.descriptionAt(1)) {
                body(sender, description);
            }
        }

        divider(sender);
        section(sender, "等级效果");
        levelLine(sender, 1, definition);
        if (definition.maxLevel() > 1) {
            levelLine(sender, definition.maxLevel(), definition);
        }

        divider(sender);
        section(sender, "获取途径");
        EnchantDefinition.Acquisition acquisition = definition.acquisition();
        body(sender, "附魔台 <dark_gray>» " + source(acquisition.table(), false));
        body(sender, "村民交易 <dark_gray>» " + source(acquisition.villager(), true));
        body(sender, "战利品 <dark_gray>» " + source(acquisition.loot(), false));
        body(sender, "铁砧合并 <dark_gray>» " + (acquisition.anvil() ? "<green>允许" : "<red>禁止")
                + " <dark_gray>· <gray>附魔书 " + (acquisition.book() ? "<green>允许" : "<red>禁止"));

        plugin.messages().sendRaw(sender, "info-footer");
    }

    private String typeName(EnchantDefinition definition) {
        return switch (definition.type()) {
            case SPECIAL -> "特殊";
            case CURSE -> "诅咒";
            default -> "普通";
        };
    }

    private String source(EnchantDefinition.Source source, boolean showPrice) {
        if (!source.enabled()) {
            return "<dark_gray>不可用";
        }
        String value = "<green>可用 <dark_gray>(" + source.minLevel() + "-" + source.maxLevel() + " 级)";
        if (showPrice) {
            value += " <dark_gray>· <gold>" + source.price() + " 绿宝石";
        }
        return value;
    }

    private void line(CommandSender sender, String key, String value) {
        plugin.messages().sendRaw(sender, "info-line", "key", key, "value", value);
    }

    private void section(CommandSender sender, String title) {
        plugin.messages().sendRaw(sender, "info-section", "title", title);
    }

    private void body(CommandSender sender, String text) {
        plugin.messages().sendRaw(sender, "info-body", "text", text);
    }

    private void divider(CommandSender sender) {
        plugin.messages().sendRaw(sender, "info-divider");
    }

    private void levelLine(CommandSender sender, int level, EnchantDefinition definition) {
        List<String> description = definition.descriptionAt(level);
        String text = description.isEmpty() ? "<dark_gray>-" : String.join(" <dark_gray>· <gray>", description);
        plugin.messages().sendRaw(sender, "info-level",
                "level", RomanNumerals.toRoman(level) + " <dark_gray>(" + level + " 级)",
                "text", text);
    }

    private void apply(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "player-only");
            return;
        }
        if (!player.hasPermission("silverenchant.admin")) {
            plugin.messages().send(player, "no-permission");
            return;
        }
        if (args.length < 2) {
            plugin.messages().send(player, "usage", "usage", "/se apply <id> [等级]");
            return;
        }

        EnchantDefinition definition = plugin.enchants().get(args[1]);
        if (definition == null) {
            plugin.messages().send(player, "unknown-enchant", "id", args[1]);
            return;
        }

        int level = definition.maxLevel();
        if (args.length >= 3) {
            try {
                level = Integer.parseInt(args[2]);
            } catch (NumberFormatException exception) {
                plugin.messages().send(player, "invalid-level", "max", definition.maxLevel());
                return;
            }
        }
        level = Math.max(1, Math.min(level, definition.maxLevel()));

        ItemStack item = player.getInventory().getItemInMainHand();
        if (ItemUtils.isEmpty(item)) {
            plugin.messages().send(player, "no-item");
            return;
        }

        EnchantService.Result result = plugin.service().apply(item, definition, level, player, true);
        report(player, definition, level, result, item);
    }

    private void remove(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "player-only");
            return;
        }
        if (!player.hasPermission("silverenchant.admin")) {
            plugin.messages().send(player, "no-permission");
            return;
        }
        if (args.length < 2) {
            plugin.messages().send(player, "usage", "usage", "/se remove <id|all>");
            return;
        }

        ItemStack item = player.getInventory().getItemInMainHand();
        if (ItemUtils.isEmpty(item)) {
            plugin.messages().send(player, "no-item");
            return;
        }

        if (args[1].equalsIgnoreCase("all")) {
            EnchantStorage.clear(item);
            plugin.messages().send(player, "removed-all");
            return;
        }

        EnchantDefinition definition = plugin.enchants().get(args[1]);
        if (definition == null) {
            plugin.messages().send(player, "unknown-enchant", "id", args[1]);
            return;
        }
        if (plugin.service().remove(item, definition.id())) {
            plugin.messages().send(player, "removed", "name", definition.displayName());
        } else {
            plugin.messages().send(player, "nothing-to-remove", "name", definition.displayName());
        }
    }

    private void give(CommandSender sender, String[] args) {
        if (!sender.hasPermission("silverenchant.admin")) {
            plugin.messages().send(sender, "no-permission");
            return;
        }
        if (args.length < 3) {
            plugin.messages().send(sender, "usage", "usage", "/se give <玩家> <id> [等级] [数量]");
            return;
        }

        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            plugin.messages().send(sender, "unknown-player", "player", args[1]);
            return;
        }

        EnchantDefinition definition = plugin.enchants().get(args[2]);
        if (definition == null) {
            plugin.messages().send(sender, "unknown-enchant", "id", args[2]);
            return;
        }

        int level = definition.maxLevel();
        if (args.length >= 4) {
            try {
                level = Integer.parseInt(args[3]);
            } catch (NumberFormatException exception) {
                plugin.messages().send(sender, "invalid-level", "max", definition.maxLevel());
                return;
            }
        }
        level = Math.max(1, Math.min(level, definition.maxLevel()));

        int amount = 1;
        if (args.length >= 5) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[4])));
            } catch (NumberFormatException ignored) {
            }
        }

        boolean dropped = plugin.service().giveBook(target, definition, level, amount);
        plugin.messages().send(sender, "gave",
                "player", target.getName(),
                "amount", amount,
                "name", definition.displayName(),
                "level", level);
        if (dropped) {
            plugin.messages().send(target, "inventory-full");
        }
    }

    private boolean openBook(CommandSender sender, String keyword) {
        return openBook(sender, keyword, 0);
    }

    private boolean openBook(CommandSender sender, String keyword, int hologramMode) {
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "player-only");
            return true;
        }
        if (!player.hasPermission("silverenchant.use")) {
            plugin.messages().send(player, "no-permission");
            return true;
        }
        EnchantSearch search;
        try {
            search = EnchantSearch.query(keyword);
        } catch (IllegalArgumentException ignored) {
            sender.sendMessage("搜索词太长或含控制字符；请输入最多 48 字的名称或附魔 ID。");
            return true;
        }
        if (hologramMode != 0) {
            if (hologramMode == 2) player.sendMessage(hologramFallback(keyword));
            plugin.hologram().open(player, search, hologramMode == 2);
        }
        else {
            plugin.hologram().close(player);
            new EnchantBrowserGui(plugin, player, EnchantBrowserGui.Category.ALL, 1, search).open();
        }
        return true;
    }

    static Component hologramFallback(String keyword) {
        String suffix = keyword.isBlank() ? "" : " " + keyword;
        return Component.text("荧光材质未显示？切换到 ")
                .append(Component.text("[文字全息]", NamedTextColor.AQUA).decorate(TextDecoration.UNDERLINED)
                        .clickEvent(ClickEvent.runCommand("/se holo" + suffix)))
                .append(Component.text(" 或 "))
                .append(Component.text("[普通百科]", NamedTextColor.AQUA).decorate(TextDecoration.UNDERLINED)
                        .clickEvent(ClickEvent.runCommand("/se book" + suffix)))
                .append(Component.text("。材质包为可选项。"));
    }

    private void openEquipment(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "player-only");
            return;
        }
        if (!player.hasPermission("silverenchant.use")) {
            plugin.messages().send(player, "no-permission");
            return;
        }
        new EquipmentGui(plugin, player).open();
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission("silverenchant.admin")) {
            plugin.messages().send(sender, "no-permission");
            return;
        }
        SilverEnchantments.ReloadOutcome outcome = plugin.reload();
        if (!outcome.accepted()) {
            plugin.messages().send(sender, "reload-failed",
                    "errors", outcome.report().errorCount(),
                    "count", outcome.enchantCount());
            printIssues(sender, outcome.report());
            return;
        }
        plugin.messages().send(sender, "reloaded", "count", outcome.enchantCount());
        if (outcome.report().warningCount() > 0) {
            plugin.messages().send(sender, "reload-warnings", "warnings", outcome.report().warningCount());
            printIssues(sender, outcome.report());
        }
    }

    /**
     * 只校验不生效：适合改完配置先确认没问题再 reload。
     */
    private void validate(CommandSender sender) {        if (!sender.hasPermission("silverenchant.admin")) {
            plugin.messages().send(sender, "no-permission");
            return;
        }
        ValidationReport report = plugin.validateConfig();
        if (report.hasErrors()) {
            plugin.messages().send(sender, "validate-failed", "errors", report.errorCount());
            printIssues(sender, report);
            return;
        }
        plugin.messages().send(sender, "validate-ok",
                "count", plugin.enchants().size(),
                "warnings", report.warningCount());
        if (report.warningCount() > 0) {
            printIssues(sender, report);
        }
    }

    // ------------------------------------------------------------------
    private void exportEnchant(CommandSender sender, String[] args) {
        if (!allowed(sender, "export")) {
            plugin.messages().send(sender, "no-permission");
            return;
        }
        if (args.length != 2) {
            plugin.messages().send(sender, "usage", "usage", "/se export <file.yml>");
            return;
        }
        var issues = new ArrayList<com.silverenchant.validation.Issue>();
        var rarities = RarityRegistry.read(new java.io.File(plugin.getDataFolder(), "rarities.yml"), issues);
        if (rarities != null && !new ValidationReport(issues).hasErrors()) {
            issues.addAll(plugin.enchants().exportFile(args[1], rarities.values(), rarities.fallback()).issues());
        }
        var report = new ValidationReport(issues);
        sender.sendMessage(report.hasErrors() || rarities == null
                ? "附魔导出失败；运行配置没有变更。"
                : "已导出到 exports/" + args[1] + "；运行配置没有变更。");
        printIssues(sender, report);
    }

    private void previewImport(CommandSender sender, String[] args) {
        if (!consoleAdmin(sender)) {
            plugin.messages().send(sender, "no-permission");
            return;
        }
        if (args.length != 3 || !"import".equalsIgnoreCase(args[1])) {
            plugin.messages().send(sender, "usage", "usage", "/se validate import <file.yml>");
            return;
        }
        var issues = new ArrayList<com.silverenchant.validation.Issue>();
        var rarities = RarityRegistry.read(new java.io.File(plugin.getDataFolder(), "rarities.yml"), issues);
        if (rarities != null && !new ValidationReport(issues).hasErrors()) {
            var result = plugin.enchants().previewImport(new java.io.File(plugin.getDataFolder(), "imports"),
                    args[2], rarities.values(), rarities.fallback());
            issues.addAll(result.issues());
        }
        ValidationReport report = new ValidationReport(issues);
        sender.sendMessage(report.hasErrors() || rarities == null
                ? "附魔导入预检失败；没有写入或启用任何配置。"
                : "附魔导入预检通过；没有写入或启用任何配置。");
        printIssues(sender, report);
    }

    // ------------------------------------------------------------------
    // 状态与冷却
    // ------------------------------------------------------------------

    private void state(CommandSender sender, String[] args) {
        if (!sender.hasPermission("silverenchant.admin")) {
            plugin.messages().send(sender, "no-permission");
            return;
        }
        String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "show";
        switch (action) {
            case "clear" -> {
                if (args.length < 3) {
                    plugin.messages().send(sender, "usage", "usage", "/se state clear <玩家>");
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[2]);
                if (target == null) {
                    plugin.messages().send(sender, "unknown-player", "player", args[2]);
                    return;
                }
                int count = plugin.states().clearPlayer(target.getUniqueId())
                        + plugin.states().clearTarget(target.getUniqueId());
                plugin.messages().send(sender, "state-cleared",
                        "player", target.getName(), "count", count);
            }
            case "clearall" -> {
                int count = plugin.states().clearAll();
                plugin.messages().send(sender, "state-cleared-all", "count", count);
            }
            default -> {
                StateStore.Snapshot snapshot = plugin.states().snapshot();
                plugin.messages().sendRaw(sender, "state-header");
                if (!plugin.config().stateEnabled()) {
                    plugin.messages().sendRaw(sender, "state-disabled");
                }
                plugin.messages().sendRaw(sender, "state-summary",
                        "entries", snapshot.entries(),
                        "cooldowns", snapshot.cooldowns(),
                        "capacity", snapshot.capacity(),
                        "rejected", snapshot.rejected());
                plugin.messages().sendRaw(sender, "state-hint");
            }
        }
    }

    // ------------------------------------------------------------------
    // 诊断
    // ------------------------------------------------------------------

    private void diag(CommandSender sender, String[] args) {
        if (!sender.hasPermission("silverenchant.admin")) {
            plugin.messages().send(sender, "no-permission");
            return;
        }
        String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "show";
        switch (action) {
            case "on" -> {
                Diagnostics.setEnabled(true);
                plugin.messages().send(sender, "diag-toggled", "state", "已开启");
            }
            case "off" -> {
                Diagnostics.setEnabled(false);
                plugin.messages().send(sender, "diag-toggled", "state", "已关闭");
            }
            case "reset" -> {
                Diagnostics.reset();
                plugin.messages().send(sender, "diag-reset");
            }
            case "seed" -> {
                if (args.length < 3) {
                    plugin.messages().send(sender, "usage", "usage", "/se diag seed <0|正整数>");
                    return;
                }
                long value;
                try {
                    value = Long.parseLong(args[2]);
                } catch (NumberFormatException exception) {
                    plugin.messages().send(sender, "usage", "usage", "/se diag seed <0|正整数>");
                    return;
                }
                RandomSource.seed(value);
                plugin.messages().send(sender, "diag-seed", "seed", value == 0 ? "随机" : String.valueOf(value));
            }
            default -> showDiag(sender);
        }
    }

    private void showDiag(CommandSender sender) {
        DiagSnapshot snapshot = Diagnostics.snapshot();
        plugin.messages().sendRaw(sender, "diag-header");
        plugin.messages().sendRaw(sender, "diag-status",
                "state", snapshot.enabled() ? "已开启" : "已关闭",
                "seed", snapshot.seed() == 0 ? "随机" : String.valueOf(snapshot.seed()),
                "uptime", uptime(snapshot.uptimeMillis()));
        plugin.messages().sendRaw(sender, "diag-counts",
                "events", snapshot.events(),
                "blocked", snapshot.chainBlocked(),
                "budget", snapshot.budgetExhausted(),
                "tasks", plugin.pendingEffects().size(),
                "conditions", snapshot.conditionFailures());

        StateStore.Snapshot states = plugin.states().snapshot();
        plugin.messages().sendRaw(sender, "diag-state",
                "entries", states.entries(),
                "cooldowns", states.cooldowns(),
                "rejected", states.rejected());

        section(sender, "效果耗时", snapshot.effects());
        section(sender, "附魔触发", snapshot.enchants());
        section(sender, "触发器派发", snapshot.triggers());
        section(sender, "条件拦下", snapshot.conditions());

        if (snapshot.empty()) {
            plugin.messages().sendRaw(sender, "diag-empty");
        }
        plugin.messages().sendRaw(sender, "diag-hint");
    }

    private void section(CommandSender sender, String title, List<DiagRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        plugin.messages().sendRaw(sender, "diag-section", "title", title);
        for (DiagRow row : rows) {
            if (row.nanos() == 0L) {
                plugin.messages().sendRaw(sender, "diag-row-count", "id", row.id(), "calls", row.calls());
                continue;
            }
            plugin.messages().sendRaw(sender, "diag-row",
                    "id", row.id(),
                    "calls", row.calls(),
                    "avg", String.format(Locale.ROOT, "%.3f", row.avgMicros() / 1000.0),
                    "total", String.format(Locale.ROOT, "%.2f", row.totalMillis()),
                    "max", String.format(Locale.ROOT, "%.2f", row.maxMicros() / 1000.0),
                    "error", row.errors() > 0 ? " <dark_gray>· <red>" + row.errors() + " 次异常" : "");
        }
    }

    private static String uptime(long millis) {
        long seconds = millis / 1000;
        long minutes = seconds / 60;
        long hours = minutes / 60;
        if (hours > 0) {
            return hours + "h " + String.format(Locale.ROOT, "%02d", minutes % 60) + "m";
        }
        if (minutes > 0) {
            return minutes + "m " + String.format(Locale.ROOT, "%02d", seconds % 60) + "s";
        }
        return seconds + "s";
    }

    private void printIssues(CommandSender sender, ValidationReport report) {
        for (String line : report.lines(MAX_ISSUES_IN_CHAT)) {
            plugin.messages().send(sender, "issue-line", "issue", line);
        }
    }

    private void report(Player player, EnchantDefinition definition, int level,
                        EnchantService.Result result, ItemStack item) {
        switch (result) {
            case SUCCESS -> plugin.messages().send(player, "applied",
                    "name", definition.displayName(), "level", level);
            case DISABLED -> plugin.messages().send(player, "disabled");
            case NOT_APPLICABLE -> plugin.messages().send(player, "not-applicable",
                    "name", definition.displayName());
            case NO_BOOK_SUPPORT -> plugin.messages().send(player, "no-book");
            case CONFLICT -> plugin.messages().send(player, "conflict",
                    "conflicts", String.join("、", plugin.enchants().conflictsOn(item, definition)));
            case LIMIT_REACHED -> plugin.messages().send(player, "limit-reached",
                    "limit", plugin.config().maxEnchantsPerItem());
            case CANCELLED -> plugin.messages().send(player, "cancelled");
        }
    }

    // ------------------------------------------------------------------

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("enchantbook") || name.equals("enchanthelp")) {
            return List.of();
        }

        if (args.length == 1) {
            String input = args[0].toLowerCase(Locale.ROOT);
            List<String> result = new ArrayList<>();
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(input) && allowed(sender, sub)) {
                    result.add(sub);
                }
            }
            return result;
        }

        if (args.length >= 2 && "simulate".equalsIgnoreCase(args[0])) {
            if (!consoleAdmin(sender)) return List.of();
            String prefix = args[args.length - 1];
            if (args.length == 2) return ids(prefix);
            if (args.length == 3) return java.util.Arrays.stream(Trigger.values()).map(Trigger::id)
                    .filter(id -> id.startsWith(prefix.toLowerCase(Locale.ROOT))).sorted().toList();
            if (args.length == 4) return Bukkit.getWorlds().stream().map(org.bukkit.World::getName)
                    .filter(world -> world.startsWith(prefix)).sorted().toList();
            return List.of();
        }
        if (args.length >= 2 && "validate".equalsIgnoreCase(args[0])) {
            if (!consoleAdmin(sender)) return List.of();
            if (args.length == 2 && "import".startsWith(args[1].toLowerCase(Locale.ROOT))) return List.of("import");
            if (args.length == 3 && "import".equalsIgnoreCase(args[1])) {
                return plugin.enchants().importSuggestions(new java.io.File(plugin.getDataFolder(), "imports"), args[2]);
            }
            return List.of();
        }
        if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "info", "apply" -> {
                    return ids(args[1]);
                }
                case "remove" -> {
                    List<String> result = ids(args[1]);
                    if ("all".startsWith(args[1].toLowerCase(Locale.ROOT))) {
                        result.add("all");
                    }
                    return result;
                }
                case "state" -> {
                    List<String> result = new ArrayList<>();
                    for (String option : List.of("clear", "clearall")) {
                        if (option.startsWith(args[1].toLowerCase(Locale.ROOT))) {
                            result.add(option);
                        }
                    }
                    return result;
                }
                case "diag" -> {
                    List<String> result = new ArrayList<>();
                    for (String option : List.of("on", "off", "reset", "seed")) {
                        if (option.startsWith(args[1].toLowerCase(Locale.ROOT))) {
                            result.add(option);
                        }
                    }
                    return result;
                }
                case "give" -> {
                    return Bukkit.getOnlinePlayers().stream()
                            .map(Player::getName)
                            .filter(player -> player.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)))
                            .toList();
                }
                default -> {
                    return List.of();
                }
            }
        }

        if (args.length == 3 && args[0].equalsIgnoreCase("state")
                && args[1].equalsIgnoreCase("clear")) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(player -> player.toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            return ids(args[2]);
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("give")) {
            EnchantDefinition definition = plugin.enchants().get(args[2]);
            return definition == null ? List.of() : levels(definition);
        }
        return List.of();
    }

    private boolean consoleAdmin(CommandSender sender) {
        return sender instanceof org.bukkit.command.ConsoleCommandSender && sender.hasPermission("silverenchant.admin");
    }

    private boolean allowed(CommandSender sender, String sub) {
        return switch (sub) {
            case "export", "simulate" -> consoleAdmin(sender);
            case "apply", "remove", "give", "reload", "validate", "diag", "state" -> sender.hasPermission("silverenchant.admin");
            default -> sender.hasPermission("silverenchant.use");
        };
    }

    private List<String> ids(String input) {
        String prefix = input.toLowerCase(Locale.ROOT);
        Collection<EnchantDefinition> all = plugin.enchants().all();
        List<String> result = new ArrayList<>();
        for (EnchantDefinition definition : all) {
            if (definition.id().startsWith(prefix)) {
                result.add(definition.id());
            }
        }
        return result;
    }

    private List<String> levels(EnchantDefinition definition) {
        List<String> levels = new ArrayList<>();
        for (int level = 1; level <= definition.maxLevel(); level++) {
            levels.add(String.valueOf(level));
        }
        return levels;
    }
}
