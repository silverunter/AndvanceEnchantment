package com.silverenchant.config;

import com.silverenchant.text.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Messages {

    private static final Map<String, String> DEFAULTS = new HashMap<>();

    static {
        DEFAULTS.put("prefix", "<gradient:#a78bfa:#60a5fa>SilverEnchantments</gradient> <dark_gray>»</dark_gray> ");
        DEFAULTS.put("no-permission", "<red>你没有权限执行此操作。");
        DEFAULTS.put("player-only", "<red>该命令只能由玩家执行。");
        DEFAULTS.put("unknown-enchant", "<red>未知的附魔: <white>{id}</white>");
        DEFAULTS.put("unknown-player", "<red>找不到玩家: <white>{player}</white>");
        DEFAULTS.put("invalid-level", "<red>等级必须是 1 到 {max} 之间的整数。");
        DEFAULTS.put("not-applicable", "<red>{name} <red>不能应用于该物品。");
        DEFAULTS.put("conflict", "<red>与已有附魔冲突: <white>{conflicts}</white>");
        DEFAULTS.put("limit-reached", "<red>该物品的自定义附魔数量已达上限 ({limit})。");
        DEFAULTS.put("disabled", "<red>该附魔当前已被禁用。");
        DEFAULTS.put("no-item", "<red>你主手中没有物品。");
        DEFAULTS.put("no-book", "<red>该附魔不支持附魔书。");
        DEFAULTS.put("applied", "<green>已为物品附加 {name} <green>{level} 级。");
        DEFAULTS.put("removed", "<yellow>已移除附魔 {name}<yellow>。");
        DEFAULTS.put("nothing-to-remove", "<red>该物品上没有 {name}。");
        DEFAULTS.put("reloaded", "<green>配置已重载，共加载 <white>{count}</white> 个附魔。");
        DEFAULTS.put("reload-warnings", "<yellow>重载成功，但有 <white>{warnings}</white> 处警告：");
        DEFAULTS.put("reload-failed", "<red>配置未重载：<white>{errors}</white> 处错误，运行中的配置保持不变（<white>{count}</white> 个附魔）。");
        DEFAULTS.put("validate-ok", "<green>配置校验通过：<white>{count}</white> 个附魔，<white>{warnings}</white> 处警告。");
        DEFAULTS.put("validate-failed", "<red>配置校验失败：<white>{errors}</white> 处错误，详见下列定位信息。");
        DEFAULTS.put("issue-line", "<dark_gray>  • <gray>{issue}");
        DEFAULTS.put("gave", "<green>已给予 {player} {amount} 本 {name} <green>{level} 级附魔书。");
        DEFAULTS.put("book-given", "<green>已获得 {name} <green>{level} 级附魔书。");
        DEFAULTS.put("inventory-full", "<yellow>背包已满，附魔书已掉落在地上。");
        DEFAULTS.put("drag-drop-applied", "<green>已将 {name} <green>{level} 级附加到物品上，消耗 <yellow>{levels}</yellow> 级经验。");
        DEFAULTS.put("drag-drop-no-levels", "<red>需要 <yellow>{levels}</yellow> 级经验才能附魔。");
        DEFAULTS.put("usage", "<gray>用法: <white>{usage}");
        DEFAULTS.put("help-header", "<dark_gray>━━━━━━━━ <gradient:#a78bfa:#60a5fa>SilverEnchantments</gradient> <dark_gray>━━━━━━━━");
        DEFAULTS.put("help-footer", "<dark_gray>━━━━━━━━ <gray>共 <white>{count}</white> 个附魔 <dark_gray>━━━━━━━━");
        DEFAULTS.put("list-header", "<dark_gray>━━━━━━━━ <gradient:#a78bfa:#60a5fa>附魔列表</gradient> <dark_gray>({count}) ━━━━━━━━");
        DEFAULTS.put("list-entry", "<dark_gray>▏ {name} <dark_gray>· <white>{id} <dark_gray>· <gray>最高 <white>{max} <dark_gray>[<yellow>查看<dark_gray>]");
        DEFAULTS.put("list-hover", "<gray>点击查看 <white>{name} <gray>的详情");
        DEFAULTS.put("list-footer", "<dark_gray>━━━━━━━━ <gray>第 <white>{page}</white>/{pages} 页 <dark_gray>· <white>/se list {next} <gray>翻页 <dark_gray>━━━━━━━━");
        DEFAULTS.put("info-header", "<dark_gray>━━━━━━━━ <white>{name} <dark_gray>━━━━━━━━");
        DEFAULTS.put("info-line", "<dark_gray>▏ <gray>{key} <dark_gray>» {value}");
        DEFAULTS.put("info-divider", "<dark_gray>▏");
        DEFAULTS.put("info-section", "<dark_gray>├ <#60a5fa>{title}");
        DEFAULTS.put("info-body", "<dark_gray>│ <gray>{text}");
        DEFAULTS.put("info-level", "<dark_gray>│ <gold>{level} <dark_gray>» <gray>{text}");
        DEFAULTS.put("info-footer", "<dark_gray>━━━━━━━━ <gray>/se list <dark_gray>· <gray>/se book <dark_gray>━━━━━━━━");
        DEFAULTS.put("diag-header", "<dark_gray>━━━━━━━━ <gradient:#a78bfa:#60a5fa>诊断</gradient> <dark_gray>━━━━━━━━");
        DEFAULTS.put("diag-status", "<dark_gray>▏ <gray>状态 <dark_gray>» <white>{state} <dark_gray>· <gray>种子 <white>{seed} <dark_gray>· <gray>运行 <white>{uptime}");
        DEFAULTS.put("diag-counts", "<dark_gray>▏ <gray>事件 <white>{events} <dark_gray>· <gray>成环拦截 <white>{blocked} <dark_gray>· <gray>预算耗尽 <white>{budget} <dark_gray>· <gray>在途任务 <white>{tasks} <dark_gray>· <gray>条件拦下 <white>{conditions}");
        DEFAULTS.put("diag-section", "<dark_gray>├ <#60a5fa>{title}");
        DEFAULTS.put("diag-row", "<dark_gray>│ <white>{id} <dark_gray>» <gray>{calls} 次 · {avg}ms/次 · 合计 {total}ms · 峰值 {max}ms{error}");
        DEFAULTS.put("diag-row-count", "<dark_gray>│ <white>{id} <dark_gray>» <gray>{calls} 次");
        DEFAULTS.put("diag-empty", "<dark_gray>│ <gray>暂无数据（诊断关闭时不会采集，用 <white>/se diag on</white> 开启）");
        DEFAULTS.put("diag-hint", "<dark_gray>▏ <gray>/se diag on|off <dark_gray>· <gray>/se diag reset 清零 <dark_gray>· <gray>/se diag seed <n> 固定随机");
        DEFAULTS.put("diag-state", "<dark_gray>▏ <gray>状态 <white>{entries}</white> 条 · <gray>冷却 <white>{cooldowns}</white> 条 · <gray>超限拒绝 <white>{rejected}");
        DEFAULTS.put("diag-toggled", "<green>诊断已{state}。");
        DEFAULTS.put("diag-reset", "<green>诊断统计已清零。");
        DEFAULTS.put("diag-seed", "<green>随机种子已设为 <white>{seed}</white>（0 为系统随机）。");
        DEFAULTS.put("state-header", "<dark_gray>━━━━━━━━ <gradient:#a78bfa:#60a5fa>战斗状态</gradient> <dark_gray>━━━━━━━━");
        DEFAULTS.put("state-summary", "<dark_gray>▏ <gray>状态 <white>{entries}</white> 条 <dark_gray>· <gray>冷却 <white>{cooldowns}</white> 条 <dark_gray>· <gray>上限 <white>{capacity}</white> <dark_gray>· <gray>超限拒绝 <white>{rejected}");
        DEFAULTS.put("state-disabled", "<yellow>通用状态与冷却当前已关闭（config.yml → state.enabled）。");
        DEFAULTS.put("state-cleared", "<green>已清除玩家 <white>{player}</white> 的 <white>{count}</white> 条状态与冷却。");
        DEFAULTS.put("state-cleared-all", "<green>已清除全部 <white>{count}</white> 条状态与冷却。");
        DEFAULTS.put("state-hint", "<dark_gray>▏ <gray>/se state clear <玩家> 清除单个玩家 <dark_gray>· <gray>/se state clearall 清空全部");
    }

    private final JavaPlugin plugin;
    private FileConfiguration config;
    private String prefix = "";

    public Messages(JavaPlugin plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(file);
        prefix = config.getString("prefix", DEFAULTS.get("prefix"));
    }

    public String raw(String key) {
        String value = config.getString(key);
        return value != null ? value : DEFAULTS.getOrDefault(key, key);
    }

    public void send(CommandSender sender, String key, Object... placeholders) {
        sender.sendMessage(Text.parse(prefix + apply(Text.legacyToMiniMessage(raw(key)), placeholders)));
    }

    public void sendRaw(CommandSender sender, String key, Object... placeholders) {
        sender.sendMessage(Text.parse(apply(Text.legacyToMiniMessage(raw(key)), placeholders)));
    }

    public void sendList(CommandSender sender, String key, Object... placeholders) {
        List<String> lines = config.getStringList(key);
        if (lines.isEmpty()) {
            String single = config.getString(key);
            if (single != null) {
                lines = List.of(single);
            }
        }
        if (lines.isEmpty()) {
            lines = Collections.singletonList(DEFAULTS.getOrDefault(key, key));
        }
        for (String line : lines) {
            sender.sendMessage(Text.parse(apply(Text.legacyToMiniMessage(line), placeholders)));
        }
    }

    public String format(String key, Object... placeholders) {
        return apply(Text.legacyToMiniMessage(raw(key)), placeholders);
    }

    public Component component(String key, Object... placeholders) {
        return Text.parse(apply(Text.legacyToMiniMessage(raw(key)), placeholders));
    }

    private static String apply(String template, Object... placeholders) {
        if (template == null || placeholders.length == 0) {
            return template == null ? "" : template;
        }
        String result = template;
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            String token = "{" + String.valueOf(placeholders[i]).toLowerCase(Locale.ROOT) + "}";
            result = result.replace(token, String.valueOf(placeholders[i + 1]));
        }
        return result;
    }

    public List<String> keys() {
        List<String> keys = new ArrayList<>(DEFAULTS.keySet());
        keys.addAll(config.getKeys(true));
        return keys;
    }
}
