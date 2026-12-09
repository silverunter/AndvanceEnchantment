package com.silverenchant.gui;

import com.silverenchant.text.Layout;
import com.silverenchant.SilverEnchantments;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantTargets;
import com.silverenchant.enchant.EnchantSearch;
import com.silverenchant.text.Text;
import com.silverenchant.util.RomanNumerals;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 附魔详情：顶部主卡 + 三张信息卡 + 底部操作。
 * 主色跟随附魔稀有度，让「翻开哪一本」在视觉上可区分。
 */
public final class EnchantDetailGui extends Gui {

    private static final int MAX_LEVEL_ROWS = 5;

    private final EnchantDefinition definition;
    private final EnchantBrowserGui.Category category;
    private final int page;
    private final EnchantSearch search;

    public EnchantDetailGui(SilverEnchantments plugin, Player player, EnchantDefinition definition,
                            EnchantBrowserGui.Category category, int page) {
        this(plugin, player, definition, category, page, EnchantSearch.query(""));
    }

    public EnchantDetailGui(SilverEnchantments plugin, Player player, EnchantDefinition definition,
                            EnchantBrowserGui.Category category, int page, EnchantSearch search) {
        super(plugin, player);
        this.search = java.util.Objects.requireNonNull(search);
        this.definition = definition;
        this.category = category;
        this.page = page;
    }

    @Override
    protected String title() {
        return definition.rarity().color() + "✦ " + Text.plain(definition.displayName()) + " ✦";
    }

    @Override
    protected int size() {
        return 54;
    }

    @Override
    protected void build() {
        background();
        band(1);
        sideBorders(2, 3);

        set(4, mainCard(), null);

        set(20, descriptionCard(), null);
        set(22, levelCard(), null);
        set(24, acquisitionCard(), null);

        set(30, targetsCard(), null);
        set(32, conflictsCard(), null);

        set(0, button(Material.ARROW, "<gray>◀ 返回百科", List.of(
                Layout.line("返回", "<white>" + category.label() + " · 第 " + page + " 页"),
                Layout.hint("点击返回列表")
        )), event -> new EnchantBrowserGui(plugin, player, category, page, search).open());

        set(8, button(Material.BARRIER, "<red>关闭", List.of(
                Layout.hint("关闭界面")
        )), event -> player.closeInventory());

        if (player.hasPermission("silverenchant.admin")) {
            set(40, item(Material.WRITABLE_BOOK, "<gold>获取附魔书", List.of(
                    Layout.line("等级", "<white>" + RomanNumerals.toRoman(definition.maxLevel())
                            + " <dark_gray>(满级)"),
                    Layout.line("数量", "<white>1"),
                    "<dark_gray>│",
                    "<dark_gray>│ <dark_gray>仅管理员可用",
                    Layout.hint("点击领取")
            ), true), event -> {
                plugin.service().giveBook(player, definition, definition.maxLevel(), 1);
                plugin.messages().send(player, "book-given",
                        "name", definition.displayName(),
                        "level", definition.maxLevel());
            });
        }

        set(49, item(Material.ARMOR_STAND, "<aqua>装备总览", List.of(
                Layout.line("用途", "<white>看看身上已经有哪些附魔"),
                Layout.hint("点击打开")
        )), event -> new EquipmentGui(plugin, player).open());
    }

    // ------------------------------------------------------------------
    // 卡片
    // ------------------------------------------------------------------

    private ItemStack mainCard() {
        List<String> lore = new ArrayList<>();
        lore.add(Layout.rarityBar(definition.rarity()) + " " + definition.rarity().color()
                + definition.rarity().displayName());
        lore.add(Layout.line("ID", "<white>" + definition.id()));
        lore.add(Layout.line("类型", "<white>" + typeName()));
        lore.add(Layout.line("最高等级", "<white>" + RomanNumerals.toRoman(definition.maxLevel())
                + " <dark_gray>(" + definition.maxLevel() + ")"));
        lore.add(Layout.line("状态", definition.enabled() ? "<green>启用" : "<red>禁用"));
        appendWorldRestriction(lore, definition.id());
        lore.add(Layout.line("效果", "<white>" + definition.effects().size() + " 个"));
        return item(Material.ENCHANTED_BOOK, definition.rarity().color() + definition.displayName(),
                lore, true);
    }

    private ItemStack descriptionCard() {
        List<String> lore = new ArrayList<>();
        lore.add(Layout.section("附魔描述"));
        if (definition.description().isEmpty()) {
            lore.add("<dark_gray>│ <gray>这个附魔还没有配置描述");
        } else {
            for (String line : definition.descriptionAt(1)) {
                Layout.wrap(lore, "<dark_gray>│ <white>", line, 26);
            }
        }
        lore.add("<dark_gray>│");
        lore.add("<dark_gray>│ <dark_gray>以下为 1 级时的数值");
        return item(Material.PAPER, "<aqua>附魔描述", lore, false);
    }

    private ItemStack levelCard() {
        List<String> lore = new ArrayList<>();
        lore.add(Layout.section("等级效果"));
        int max = definition.maxLevel();
        int shown = Math.min(max, MAX_LEVEL_ROWS);
        for (int level = 1; level <= shown; level++) {
            lore.add("<dark_gray>├ <gold>" + RomanNumerals.toRoman(level)
                    + " <dark_gray>(" + level + " 级)");
            List<String> description = definition.descriptionAt(level);
            if (description.isEmpty()) {
                lore.add("<dark_gray>│ <dark_gray>-");
            } else {
                for (String line : description) {
                    Layout.wrap(lore, "<dark_gray>│ <gray>", line, 26);
                }
            }
        }
        if (max > shown) {
            lore.add("<dark_gray>│ <gray>…… 共 " + max + " 级");
        }
        return item(Material.EXPERIENCE_BOTTLE, "<yellow>等级效果", lore, false);
    }

    private ItemStack acquisitionCard() {
        EnchantDefinition.Acquisition acquisition = definition.acquisition();
        List<String> lore = new ArrayList<>();
        lore.add(Layout.section("获取途径"));
        lore.add(sourceLine("附魔台", acquisition.table(), false));
        lore.add(sourceLine("村民交易", acquisition.villager(), true));
        lore.add(sourceLine("战利品", acquisition.loot(), false));
        lore.add("<dark_gray>│");
        lore.add(Layout.line("铁砧合并", acquisition.anvil() ? "<green>允许" : "<red>禁止"));
        lore.add(Layout.line("附魔书", acquisition.book() ? "<green>允许" : "<red>禁止"));
        return item(Material.MAP, "<green>获取途径", lore, false);
    }

    private ItemStack targetsCard() {
        List<String> targets = EnchantTargets.describe(definition.targets());
        List<String> lore = new ArrayList<>();
        lore.add(Layout.section("适用物品"));
        if (targets.isEmpty()) {
            lore.add("<dark_gray>│ <gray>未限制");
        } else {
            int index = 0;
            for (String target : targets) {
                lore.add("<dark_gray>│ <white>" + target
                        + (index + 1 < targets.size() ? " <dark_gray>·" : ""));
                index++;
            }
        }
        return item(Material.ITEM_FRAME, "<light_purple>适用物品", lore, false);
    }

    private ItemStack conflictsCard() {
        List<String> lore = new ArrayList<>();
        lore.add(Layout.section("冲突附魔"));
        if (definition.conflicts().isEmpty()) {
            lore.add("<dark_gray>│ <green>无冲突");
            lore.add("<dark_gray>│ <gray>可以与其他附魔共存");
        } else {
            for (String id : definition.conflicts()) {
                lore.add("<dark_gray>│ <red>✖ <white>" + id);
            }
        }
        return item(Material.IRON_BARS, "<red>冲突附魔", lore, false);
    }

    // ------------------------------------------------------------------

    private String typeName() {
        return switch (definition.type()) {
            case SPECIAL -> "特殊";
            case CURSE -> "诅咒";
            default -> "普通";
        };
    }

    private String sourceLine(String label, EnchantDefinition.Source source, boolean showPrice) {
        if (!source.enabled()) {
            return Layout.line(label, "<dark_gray>不可用");
        }
        StringBuilder value = new StringBuilder("<green>可用")
                .append(" <dark_gray>(").append(source.minLevel()).append("-").append(source.maxLevel()).append(" 级)");
        if (showPrice) {
            value.append(" <dark_gray>· <gold>").append(source.price()).append(" 绿宝石");
        }
        return Layout.line(label, value.toString());
    }
}
