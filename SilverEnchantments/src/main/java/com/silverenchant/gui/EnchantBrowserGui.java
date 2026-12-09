package com.silverenchant.gui;

import com.silverenchant.text.Layout;
import com.silverenchant.SilverEnchantments;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantSearch;
import com.silverenchant.enchant.EnchantTargets;
import com.silverenchant.util.RomanNumerals;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 附魔百科：顶栏筛选 + 中间 7×4 内容区 + 底栏操作。
 */
public final class EnchantBrowserGui extends Gui {

    public enum Category {
        ALL("全部", Material.BOOK, "<#a78bfa>"),
        WEAPON("武器", Material.DIAMOND_SWORD, "<#f87171>"),
        ARMOR("护甲", Material.DIAMOND_CHESTPLATE, "<#60a5fa>"),
        TOOL("工具", Material.DIAMOND_PICKAXE, "<#fbbf24>"),
        RANGED("远程", Material.BOW, "<#34d399>"),
        OTHER("其他", Material.ENDER_PEARL, "<#c084fc>");

        private final String label;
        private final Material icon;
        private final String color;

        Category(String label, Material icon, String color) {
            this.label = label;
            this.icon = icon;
            this.color = color;
        }

        public String label() {
            return label;
        }

        public Material icon() {
            return icon;
        }

        public String color() {
            return color;
        }
    }

    /** 内容区可用格位：7 列 × 4 行，左右各留一列边框。 */
    private static final int[] CONTENT_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };
    private static final int PER_PAGE = CONTENT_SLOTS.length;

    private static final Set<Material> WEAPON_MATERIALS = materials(
            Tag.ITEMS_SWORDS, Tag.ITEMS_AXES);
    private static final Set<Material> ARMOR_MATERIALS = materials(
            Tag.ITEMS_HEAD_ARMOR, Tag.ITEMS_CHEST_ARMOR, Tag.ITEMS_LEG_ARMOR, Tag.ITEMS_FOOT_ARMOR);
    private static final Set<Material> TOOL_MATERIALS = materials(
            Tag.ITEMS_PICKAXES, Tag.ITEMS_SHOVELS, Tag.ITEMS_HOES);

    static {
        WEAPON_MATERIALS.add(Material.MACE);
        WEAPON_MATERIALS.add(Material.TRIDENT);
        ARMOR_MATERIALS.add(Material.SHIELD);
        ARMOR_MATERIALS.add(Material.ELYTRA);
        TOOL_MATERIALS.add(Material.FISHING_ROD);
    }

    private final List<EnchantDefinition> all = new ArrayList<>();
    private Category category;
    private int page;
    private EnchantSearch search;

    public EnchantBrowserGui(SilverEnchantments plugin, Player player) {
        this(plugin, player, Category.ALL, 1);
    }

    public EnchantBrowserGui(SilverEnchantments plugin, Player player, Category category, int page) {
        this(plugin, player, category, page, EnchantSearch.query(""));
    }

    public EnchantBrowserGui(SilverEnchantments plugin, Player player, Category category, int page, EnchantSearch search) {
        super(plugin, player);
        this.search = java.util.Objects.requireNonNull(search);
        this.category = category == null ? Category.ALL : category;
        this.page = Math.max(1, page);
    }

    public Category category() {
        return category;
    }

    public int page() {
        return page;
    }

    public EnchantSearch search() { return search; }

    @Override
    protected String title() {
        return GuiStyle.TITLE + "✦ 附魔百科 ✦";
    }

    @Override
    protected int size() {
        return 54;
    }

    @Override
    protected void build() {
        all.clear();
        all.addAll(plugin.enchants().enabled());
        all.sort(java.util.Comparator
                .comparingInt((EnchantDefinition value) -> value.rarity().order())
                .thenComparing(EnchantDefinition::displayNamePlain)
                .thenComparing(EnchantDefinition::id));
        background();
        sideBorders(1, 4);

        List<EnchantDefinition> filtered = filtered();
        int pages = Math.max(1, (filtered.size() + PER_PAGE - 1) / PER_PAGE);
        if (page > pages) {
            page = pages;
        }

        header(filtered.size(), pages);
        content(filtered);
        footer(filtered.size(), pages);
    }

    private void header(int total, int pages) {
        set(0, nav(false, page > 1, pages), event -> {
            if (page > 1) {
                page--;
                refresh();
            }
        });

        set(1, item(Material.ENCHANTED_BOOK, GuiStyle.TITLE + "附魔百科", List.of(
                Layout.line("总数", "<white>" + all.size()),
                Layout.line("当前筛选", "<white>" + total),
                "<dark_gray>│",
                Layout.body(search.active() ? "当前含关键词筛选" : "点击图标筛选，或用 /se book 关键词")
        ), true), null);

        Category[] categories = Category.values();
        for (int index = 0; index < categories.length; index++) {
            Category entry = categories[index];
            boolean selected = entry == category;
            List<String> lore = new ArrayList<>();
            lore.add(Layout.line("分类", entry.color() + entry.label()));
            lore.add(Layout.line("数量", "<white>" + countOf(entry)));
            lore.add("<dark_gray>│");
            lore.add(selected ? "<green>▸ 当前分类" : "<gray>▸ 点击筛选");

            ItemStack icon = selected
                    ? item(Material.LIME_STAINED_GLASS_PANE, "<green>✔ " + entry.label(), lore, true)
                    : item(entry.icon(), entry.color() + entry.label(), lore, false);
            set(2 + index, icon, event -> {
                category = entry;
                page = 1;
                refresh();
            });
        }

        set(8, nav(true, page < pages, pages), event -> {
            if (page < pages) {
                page++;
                refresh();
            }
        });
    }

    private void content(List<EnchantDefinition> filtered) {
        if (filtered.isEmpty()) {
            set(13, item(Material.BARRIER, "<gray>没有匹配的附魔", List.of(
                    search.active() ? "<gray>更换关键词，或点「筛选重置」" : "<gray>换个分类试试"
            )), null);
            return;
        }
        int start = (page - 1) * PER_PAGE;
        for (int index = 0; index < PER_PAGE; index++) {
            int dataIndex = start + index;
            if (dataIndex >= filtered.size()) {
                break;
            }
            EnchantDefinition definition = filtered.get(dataIndex);
            set(CONTENT_SLOTS[index], bookItem(definition), event -> openDetail(definition));
        }
    }

    private void footer(int total, int pages) {
        set(45, item(Material.ARMOR_STAND, "<aqua>装备总览", List.of(
                Layout.line("用途", "<white>查看身上已有的附魔"),
                Layout.hint("点击打开")
        )), event -> new EquipmentGui(plugin, player).open());

        set(46, GuiStyle.accent());
        set(48, GuiStyle.accent());
        set(50, GuiStyle.accent());
        set(52, GuiStyle.accent());

        set(47, button(Material.HOPPER, "<yellow>筛选重置", List.of(
                Layout.line("当前", "<white>" + category.label()),
                Layout.hint("回到「全部」")
        )), event -> {
            category = Category.ALL;
            search = EnchantSearch.query("");
            page = 1;
            refresh();
        });

        set(49, button(Material.PAPER, GuiStyle.ACCENT + "第 " + page + " / " + pages + " 页", List.of(
                Layout.pageBar(page, pages),
                Layout.line("本页", "<white>" + Math.min(PER_PAGE, Math.max(0, total - (page - 1) * PER_PAGE))
                        + " <gray>个附魔")
        )), null);

        set(51, item(Material.NAME_TAG, "<gold>共 " + total + " 个附魔", List.of(
                Layout.line("分类", "<white>" + category.label()),
                Layout.line("显示", "<white>" + total + " / " + all.size())
        )), null);

        set(53, button(Material.BARRIER, "<red>关闭", List.of(
                Layout.hint("关闭界面")
        )), event -> player.closeInventory());
    }

    private ItemStack nav(boolean forward, boolean enabled, int pages) {
        String label = forward ? "下一页 ▶" : "◀ 上一页";
        if (!enabled) {
            return item(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray>" + label, List.of(
                    Layout.line("翻页", "<dark_gray>已到边界")
            ));
        }
        return button(Material.ARROW, "<gold>" + label, List.of(
                Layout.line("翻页", "<white>第 " + page + " / " + pages + " 页"),
                Layout.hint("点击翻页")
        ));
    }

    private ItemStack bookItem(EnchantDefinition definition) {
        List<String> lore = new ArrayList<>();
        lore.add(Layout.rarityBar(definition.rarity()) + " " + definition.rarity().color()
                + definition.rarity().displayName());
        lore.add(Layout.line("最高等级", "<white>" + RomanNumerals.toRoman(definition.maxLevel())
                + " <dark_gray>(" + definition.maxLevel() + ")"));
        lore.add(Layout.line("适用", "<white>" + String.join("、", EnchantTargets.describe(definition.targets()))));
        appendWorldRestriction(lore, definition.id());
        if (!definition.conflicts().isEmpty()) {
            lore.add(Layout.line("冲突", "<red>" + String.join("、", definition.conflicts())));
        }
        if (!definition.description().isEmpty()) {
            lore.add("<dark_gray>│");
            for (String line : definition.descriptionAt(1)) {
                lore.add("<dark_gray>│ <gray>" + line);
            }
        }
        lore.add("<dark_gray>│");
        lore.add(Layout.hint("点击查看详情"));
        return item(Material.ENCHANTED_BOOK,
                definition.rarity().color() + definition.displayName(), lore, false);
    }

    private int countOf(Category entry) {
        int count = 0;
        for (EnchantDefinition definition : all) {
            if (matches(definition, entry)) {
                count++;
            }
        }
        return count;
    }

    private List<EnchantDefinition> filtered() {
        List<EnchantDefinition> result = new ArrayList<>();
        for (EnchantDefinition definition : all) {
            if (matches(definition, category)) {
                result.add(definition);
            }
        }
        return result;
    }

    private boolean matches(EnchantDefinition definition, Category wanted) {
        if (!search.matches(definition)) return false;
        if (wanted == Category.ALL) {
            return true;
        }
        Set<Material> targets = definition.targets();
        return switch (wanted) {
            case WEAPON -> intersects(targets, WEAPON_MATERIALS);
            case ARMOR -> intersects(targets, ARMOR_MATERIALS);
            case TOOL -> intersects(targets, TOOL_MATERIALS);
            case RANGED -> targets.contains(Material.BOW) || targets.contains(Material.CROSSBOW);
            case OTHER -> !intersects(targets, WEAPON_MATERIALS)
                    && !intersects(targets, ARMOR_MATERIALS)
                    && !intersects(targets, TOOL_MATERIALS)
                    && !targets.contains(Material.BOW)
                    && !targets.contains(Material.CROSSBOW);
            default -> true;
        };
    }

    private void openDetail(EnchantDefinition definition) {
        EnchantDefinition latest = plugin.enchants().get(definition.id());
        if (latest == null || !latest.enabled()) {
            refresh();
            return;
        }
        new EnchantDetailGui(plugin, player, latest, category, page, search).open();
    }

    private static boolean intersects(Set<Material> first, Set<Material> second) {
        for (Material material : first) {
            if (second.contains(material)) {
                return true;
            }
        }
        return false;
    }

    private static Set<Material> materials(Tag<Material>... tags) {
        Set<Material> result = EnumSet.noneOf(Material.class);
        for (Tag<Material> tag : tags) {
            result.addAll(tag.getValues());
        }
        return result;
    }
}
