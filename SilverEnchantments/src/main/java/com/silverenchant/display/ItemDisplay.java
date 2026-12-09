package com.silverenchant.display;

import com.silverenchant.SilverEnchantments;
import com.silverenchant.config.PluginConfig;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantStorage;
import com.silverenchant.text.Text;
import com.silverenchant.util.RomanNumerals;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 把自定义附魔写进物品 Lore。
 *
 * <p>展示行会记录在 PDC 中，刷新时先精确移除旧块再写入新块，因此不会和其他插件
 * 添加的 Lore 冲突，也不会在反复刷新时产生重复行。</p>
 */
public final class ItemDisplay {

    private static final int SEARCH_LIMIT = 20;

    private ItemDisplay() {
    }

    /**
     * @return 是否修改了 ItemMeta
     */
    public static boolean render(ItemMeta meta, Map<String, Integer> enchants) {
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null || meta == null) {
            return false;
        }
        PluginConfig config = plugin.config();
        if (!config.displayEnabled()) {
            return false;
        }

        PersistentDataContainer container = meta.getPersistentDataContainer();
        NamespacedKey displayKey = new NamespacedKey(plugin, EnchantStorage.DISPLAY_KEY);

        String storedRaw = container.get(displayKey, PersistentDataType.STRING);
        List<String> storedLines = storedRaw == null || storedRaw.isEmpty()
                ? List.of()
                : Arrays.asList(storedRaw.split("\n", -1));

        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        int blockIndex = storedLines.isEmpty() ? -1 : indexOfBlock(lore, storedLines);
        if (blockIndex >= 0) {
            lore.subList(blockIndex, blockIndex + storedLines.size()).clear();
        }

        // Unknown keys stay in storage for migration, but do not affect presentation.
        Map<String, Integer> visibleEnchants = enchants.entrySet().stream()
                .filter(entry -> plugin.enchants().get(entry.getKey()) != null)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        List<Component> block = buildBlock(plugin, config, visibleEnchants);
        String joined = block.stream().map(Text::plain).collect(Collectors.joining("\n"));

        boolean changed = false;

        if (!block.isEmpty()) {
            if (blockIndex < 0) {
                lore.addAll(0, block);
                meta.lore(lore);
                changed = true;
            } else if (!joined.equals(storedRaw)) {
                lore.addAll(Math.min(blockIndex, lore.size()), block);
                meta.lore(lore);
                changed = true;
            }
        } else if (blockIndex >= 0) {
            meta.lore(lore.isEmpty() ? null : lore);
            changed = true;
        }

        if (joined.isEmpty()) {
            if (storedRaw != null) {
                container.remove(displayKey);
                changed = true;
            }
        } else if (!joined.equals(storedRaw)) {
            container.set(displayKey, PersistentDataType.STRING, joined);
            changed = true;
        }

        if (renderGlint(meta, container, config, visibleEnchants)) {
            changed = true;
        }
        return changed;
    }

    private static boolean renderGlint(ItemMeta meta, PersistentDataContainer container, PluginConfig config,
                                       Map<String, Integer> enchants) {
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null) {
            return false;
        }
        NamespacedKey glintKey = new NamespacedKey(plugin, EnchantStorage.GLINT_KEY);
        boolean marked = container.has(glintKey, PersistentDataType.BYTE);
        Boolean override = meta.hasEnchantmentGlintOverride() ? meta.getEnchantmentGlintOverride() : null;

        if (config.displayGlow() && !enchants.isEmpty()) {
            if (!Boolean.TRUE.equals(override)) {
                meta.setEnchantmentGlintOverride(true);
                container.set(glintKey, PersistentDataType.BYTE, (byte) 1);
                return true;
            }
            if (!marked) {
                container.set(glintKey, PersistentDataType.BYTE, (byte) 1);
                return true;
            }
            return false;
        }

        if (marked) {
            if (Boolean.TRUE.equals(override)) {
                meta.setEnchantmentGlintOverride(null);
            }
            container.remove(glintKey);
            return true;
        }
        return false;
    }

    private static List<Component> buildBlock(SilverEnchantments plugin, PluginConfig config,
                                               Map<String, Integer> enchants) {
        List<Component> lines = new ArrayList<>();
        if (enchants.isEmpty()) {
            return lines;
        }

        List<Map.Entry<String, Integer>> entries = new ArrayList<>(enchants.entrySet());
        entries.sort(Comparator
                .comparingInt((Map.Entry<String, Integer> entry) -> rarityOrder(plugin, entry.getKey()))
                .thenComparing(Map.Entry::getKey));

        boolean descriptions = config.displayDescription()
                && enchants.size() <= Math.max(0, config.displayDescriptionThreshold());

        for (Map.Entry<String, Integer> entry : entries) {
            EnchantDefinition definition = plugin.enchants().get(entry.getKey());
            int level = Math.max(1, entry.getValue());

            if (definition == null) {
                lines.add(parseNoItalic("<dark_gray>" + entry.getKey() + " " + level));
                continue;
            }

            String line = config.displayFormat()
                    .replace("<rarity>", definition.rarity().color())
                    .replace("%name%", definition.displayName())
                    .replace("%level%", levelLabel(config, level))
                    .replace("%max_level%", String.valueOf(definition.maxLevel()))
                    .replace("%rarity%", definition.rarity().displayName())
                    .replace("%id%", definition.id());
            lines.add(parseNoItalic(line));

            if (descriptions) {
                for (String description : definition.descriptionAt(level)) {
                    lines.add(parseNoItalic(config.displayDescriptionPrefix() + description));
                }
            }
        }
        return lines;
    }

    private static int rarityOrder(SilverEnchantments plugin, String id) {
        EnchantDefinition definition = plugin.enchants().get(id);
        return definition == null ? 999 : definition.rarity().order();
    }

    private static String levelLabel(PluginConfig config, int level) {
        if (config.displayNumerals() && level <= config.displayNumeralThreshold()) {
            return RomanNumerals.toRoman(level);
        }
        return String.valueOf(level);
    }

    private static Component parseNoItalic(String raw) {
        return Text.parse(raw).decoration(TextDecoration.ITALIC, false);
    }

    private static int indexOfBlock(List<Component> lore, List<String> block) {
        if (block.isEmpty() || lore.isEmpty()) {
            return -1;
        }
        int limit = Math.min(lore.size() - block.size(), SEARCH_LIMIT);
        for (int start = 0; start <= limit; start++) {
            boolean matches = true;
            for (int offset = 0; offset < block.size(); offset++) {
                if (!Text.plain(lore.get(start + offset)).equals(block.get(offset))) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                return start;
            }
        }
        return -1;
    }
}
