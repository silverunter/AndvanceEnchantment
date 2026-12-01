package com.silverenchant.gui;

import com.silverenchant.text.Layout;
import com.silverenchant.SilverEnchantments;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantStorage;
import com.silverenchant.text.Text;
import com.silverenchant.util.ItemUtils;
import com.silverenchant.util.RomanNumerals;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 装备附魔总览：顶部玩家卡 + 六个部位 + 汇总。
 */
public final class EquipmentGui extends Gui {

    private static final int MAX_SUMMARY_ROWS = 8;

    public EquipmentGui(SilverEnchantments plugin, Player player) {
        super(plugin, player);
    }

    @Override
    protected String title() {
        return GuiStyle.TITLE + "✦ 装备附魔总览 ✦";
    }

    @Override
    protected int size() {
        return 54;
    }

    @Override
    protected void build() {
        background();
        sideBorders(1, 3);

        set(4, playerCard(), null);

        ItemStack[] armor = player.getInventory().getArmorContents();
        set(10, piece(armor.length > 3 ? armor[3] : null, "头盔", Material.DIAMOND_HELMET), null);
        set(12, piece(armor.length > 2 ? armor[2] : null, "胸甲", Material.DIAMOND_CHESTPLATE), null);
        set(14, piece(armor.length > 1 ? armor[1] : null, "护腿", Material.DIAMOND_LEGGINGS), null);
        set(16, piece(armor.length > 0 ? armor[0] : null, "靴子", Material.DIAMOND_BOOTS), null);

        set(19, piece(player.getInventory().getItemInMainHand(), "主手", Material.DIAMOND_SWORD), null);
        set(21, piece(player.getInventory().getItemInOffHand(), "副手", Material.SHIELD), null);
        set(23, summary(), null);

        set(31, item(Material.BOOK, "<aqua>统计说明", List.of(
                Layout.section("如何看这份总览"),
                Layout.body("数字为该附魔在全身装备上的等级总和"),
                Layout.body("同一附魔分散在多件装备时会累加"),
                "<dark_gray>│",
                Layout.body("点击下方按钮刷新或浏览百科")
        )), null);

        set(45, button(Material.BOOK, "<aqua>附魔百科", List.of(
                Layout.line("用途", "<white>浏览全部自定义附魔"),
                Layout.hint("点击打开")
        )), event -> new EnchantBrowserGui(plugin, player).open());

        set(49, button(Material.ANVIL, "<green>刷新", List.of(
                Layout.line("状态", "<white>实时读取当前装备"),
                Layout.hint("点击刷新")
        )), event -> refresh());

        set(53, button(Material.BARRIER, "<red>关闭", List.of(
                Layout.hint("关闭界面")
        )), event -> player.closeInventory());
    }

    // ------------------------------------------------------------------

    private ItemStack playerCard() {
        Map<String, Integer> totals = totals();
        List<String> lore = new ArrayList<>();
        lore.add(Layout.line("生命", "<red>" + String.format("%.1f", player.getHealth())
                + "<dark_gray>/<red>" + String.format("%.1f", player.getMaxHealth())));
        lore.add(Layout.line("等级", "<white>" + player.getLevel() + " <dark_gray>· "
                + "<gray>" + player.getWorld().getName()));
        lore.add("<dark_gray>│");
        lore.add(Layout.line("附魔种类", "<white>" + totals.size() + " 种"));
        lore.add(Layout.line("等级总和", "<white>" + totals.values().stream()
                .mapToInt(Integer::intValue).sum() + " 级"));
        return item(Material.PLAYER_HEAD, "<gold>" + player.getName(), lore, false);
    }

    private ItemStack piece(ItemStack item, String label, Material placeholder) {
        if (ItemUtils.isEmpty(item)) {
            return item(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray>" + label + "（空）", List.of(
                    Layout.line("部位", "<gray>" + label),
                    Layout.body("未装备任何物品")
            ));
        }

        ItemStack display = item.clone();
        ItemMeta meta = display.getItemMeta();
        if (meta == null) {
            return display;
        }

        Map<String, Integer> enchants = EnchantStorage.getEnchants(item);
        meta.displayName(Text.parse("<gold>" + label + " <dark_gray>» <white>"
                + ItemUtils.humanize(item.getType())).decoration(TextDecoration.ITALIC, false));

        // 总览界面使用自己的 Lore，先清掉原物品 Lore（含已渲染的自定义附魔）避免重复
        meta.lore(null);
        List<Component> lore = new ArrayList<>();
        lore.add(Layout.component(Layout.line("部位", "<white>" + label)));
        lore.add(Layout.component(Layout.line("材质", "<white>" + ItemUtils.humanize(item.getType()))));
        if (meta instanceof Damageable damageable && item.getType().getMaxDurability() > 0) {
            int max = item.getType().getMaxDurability();
            int left = Math.max(0, max - damageable.getDamage());
            String color = left > max * 0.5 ? "<green>" : left > max * 0.2 ? "<yellow>" : "<red>";
            lore.add(Layout.component(Layout.line("耐久", color + left + "<dark_gray>/<gray>" + max + " "
                    + Layout.bar(color, (int) Math.round(10.0 * left / max), 10))));
        }
        lore.add(Layout.component(Layout.line("附魔", "<white>" + enchants.size() + " 个")));
        lore.add(Component.empty());

        if (enchants.isEmpty()) {
            lore.add(Layout.component(Layout.body("无自定义附魔")));
        } else {
            lore.add(Layout.component(Layout.section("自定义附魔")));
            for (Map.Entry<String, Integer> entry : enchants.entrySet()) {
                EnchantDefinition definition = plugin.enchants().get(entry.getKey());
                String name = definition == null
                        ? entry.getKey()
                        : definition.rarity().color() + definition.displayName();
                lore.add(Layout.component("<dark_gray>│ <gray>• " + name + " <white>"
                        + RomanNumerals.toRoman(entry.getValue())
                        + " <dark_gray>(" + entry.getValue() + ")"));
                if (definition != null) {
                    for (String line : definition.descriptionAt(entry.getValue())) {
                        lore.add(Layout.component("<dark_gray>│   <dark_gray>" + line));
                    }
                }
            }
        }

        meta.lore(lore);
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES,
                org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS,
                org.bukkit.inventory.ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        display.setItemMeta(meta);
        return display;
    }

    private ItemStack summary() {
        Map<String, Integer> totals = totals();
        List<String> lore = new ArrayList<>();
        lore.add(Layout.section("全身汇总"));
        if (totals.isEmpty()) {
            lore.add("<dark_gray>│ <gray>当前装备没有自定义附魔");
            lore.add(Layout.body("先看看附魔百科能拿到什么"));
        } else {
            List<Map.Entry<String, Integer>> entries = new ArrayList<>(totals.entrySet());
            entries.sort(Comparator.comparingInt((Map.Entry<String, Integer> entry) -> entry.getValue())
                    .reversed());
            int shown = 0;
            for (Map.Entry<String, Integer> entry : entries) {
                if (shown++ >= MAX_SUMMARY_ROWS) {
                    lore.add("<dark_gray>│ <gray>…… 其余 " + (entries.size() - MAX_SUMMARY_ROWS) + " 种");
                    break;
                }
                EnchantDefinition definition = plugin.enchants().get(entry.getKey());
                String name = definition == null ? entry.getKey()
                        : definition.rarity().color() + definition.displayName();
                int max = definition == null ? 0 : definition.maxLevel();
                String bar = max > 0
                        ? " " + Layout.bar(definition.rarity().color(), entry.getValue(), max)
                        : "";
                lore.add("<dark_gray>│ <gray>• " + name + " <white>"
                        + RomanNumerals.toRoman(entry.getValue()) + bar);
            }
        }
        return item(Material.NETHER_STAR, "<gold>附魔汇总", lore, !totals.isEmpty());
    }

    private Map<String, Integer> totals() {
        Map<String, Integer> totals = new LinkedHashMap<>();
        List<ItemStack> pieces = new ArrayList<>();
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            pieces.add(armor);
        }
        pieces.add(player.getInventory().getItemInMainHand());
        pieces.add(player.getInventory().getItemInOffHand());

        for (ItemStack piece : pieces) {
            if (ItemUtils.isEmpty(piece)) {
                continue;
            }
            for (Map.Entry<String, Integer> entry : EnchantStorage.getEnchants(piece).entrySet()) {
                totals.merge(entry.getKey(), entry.getValue(), Integer::sum);
            }
        }
        return totals;
    }

}
