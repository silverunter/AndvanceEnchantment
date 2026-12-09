package com.silverenchant.enchant;

import com.silverenchant.SilverEnchantments;
import com.silverenchant.display.ItemDisplay;
import com.silverenchant.util.ItemUtils;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 自定义附魔的持久化存储。
 *
 * <p>每个附魔占用一个 {@code se_<id>} 的整数键，沿用旧版格式，旧存档物品可以直接读取。
 * 读取时会把别名统一成规范 ID。</p>
 */
public final class EnchantStorage {

    public static final String PREFIX = "se_";
    public static final String DISPLAY_KEY = "se_display";
    public static final String GLINT_KEY = "se_glint";

    private static volatile String NAMESPACE;

    private EnchantStorage() {
    }

    public static Map<String, Integer> getEnchants(ItemStack item) {
        if (ItemUtils.isEmpty(item) || !item.hasItemMeta()) {
            return Map.of();
        }
        ItemMeta meta = item.getItemMeta();
        return meta == null ? Map.of() : read(meta.getPersistentDataContainer());
    }

    public static int getLevel(ItemStack item, String enchantId) {
        if (item == null || enchantId == null) {
            return 0;
        }
        return getEnchants(item).getOrDefault(enchantId.toLowerCase(Locale.ROOT), 0);
    }

    public static boolean hasAny(ItemStack item) {
        return !getEnchants(item).isEmpty();
    }

    /**
     * 设置单个附魔等级（0 表示移除），并同步刷新展示。
     */
    public static void setLevel(ItemStack item, String enchantId, int level) {
        if (ItemUtils.isEmpty(item) || enchantId == null) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        SilverEnchantments plugin = SilverEnchantments.get();
        if (meta == null || plugin == null) {
            return;
        }

        EnchantDefinition definition = plugin.enchants().get(enchantId);
        String canonical = definition == null ? enchantId.toLowerCase(Locale.ROOT) : definition.id();
        int cap = definition == null ? Integer.MAX_VALUE : definition.maxLevel();
        int finalLevel = level <= 0 ? 0 : Math.min(level, cap);

        PersistentDataContainer container = meta.getPersistentDataContainer();
        removeAliasKeys(container, canonical, plugin);

        if (finalLevel <= 0) {
            container.remove(key(plugin, canonical));
        } else {
            container.set(key(plugin, canonical), PersistentDataType.INTEGER, finalLevel);
        }

        Map<String, Integer> current = new LinkedHashMap<>(read(container));
        if (finalLevel <= 0) {
            current.remove(canonical);
        } else {
            current.put(canonical, finalLevel);
        }

        ItemDisplay.render(meta, current);
        item.setItemMeta(meta);
    }

    /**
     * 批量写入（铁砧合并等场景），只做一次 ItemMeta 写入。
     */
    public static void applyAll(ItemStack item, Map<String, Integer> changes) {
        if (ItemUtils.isEmpty(item) || changes == null || changes.isEmpty()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        SilverEnchantments plugin = SilverEnchantments.get();
        if (meta == null || plugin == null) {
            return;
        }

        PersistentDataContainer container = meta.getPersistentDataContainer();
        Map<String, Integer> current = new LinkedHashMap<>(read(container));

        for (Map.Entry<String, Integer> entry : changes.entrySet()) {
            EnchantDefinition definition = plugin.enchants().get(entry.getKey());
            String canonical = definition == null ? entry.getKey().toLowerCase(Locale.ROOT) : definition.id();
            int level = entry.getValue() == null ? 0 : entry.getValue();
            if (definition != null) {
                level = Math.min(level, definition.maxLevel());
            }

            removeAliasKeys(container, canonical, plugin);
            if (level <= 0) {
                container.remove(key(plugin, canonical));
                current.remove(canonical);
            } else {
                container.set(key(plugin, canonical), PersistentDataType.INTEGER, level);
                current.put(canonical, level);
            }
        }

        ItemDisplay.render(meta, current);
        item.setItemMeta(meta);
    }

    public static void clear(ItemStack item) {
        if (ItemUtils.isEmpty(item)) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        SilverEnchantments plugin = SilverEnchantments.get();
        if (meta == null || plugin == null) {
            return;
        }
        PersistentDataContainer container = meta.getPersistentDataContainer();
        String namespace = namespace(plugin);
        for (NamespacedKey namespacedKey : new java.util.HashSet<>(container.getKeys())) {
            if (namespacedKey.getNamespace().equalsIgnoreCase(namespace)
                    && isEnchantTag(container, namespacedKey)) {
                container.remove(namespacedKey);
            }
        }
        ItemDisplay.render(meta, Map.of());
        item.setItemMeta(meta);
    }

    /**
     * 重新渲染物品 Lore（用于上线、打开容器等时机修复旧物品）。
     *
     * @return 是否发生了修改
     */
    public static boolean refresh(ItemStack item) {
        if (ItemUtils.isEmpty(item) || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        if (ItemDisplay.render(meta, read(meta.getPersistentDataContainer()))) {
            item.setItemMeta(meta);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------

    private static Map<String, Integer> read(PersistentDataContainer container) {
        SilverEnchantments plugin = SilverEnchantments.get();
        if (plugin == null) {
            return Map.of();
        }
        String namespace = namespace(plugin);
        // 没有自定义附魔的装备占多数（每次受击要扫 5 件），命中前不建表
        Map<String, Integer> result = null;
        for (NamespacedKey namespacedKey : container.getKeys()) {
            if (!namespacedKey.getNamespace().equalsIgnoreCase(namespace)) {
                continue;
            }
            String raw = namespacedKey.getKey();
            if (!isEnchantTag(container, namespacedKey)) {
                continue;
            }
            Integer level = container.get(namespacedKey, PersistentDataType.INTEGER);
            if (level == null || level <= 0) {
                continue;
            }
            if (result == null) {
                result = new LinkedHashMap<>();
            }
            String id = raw.substring(PREFIX.length());
            EnchantDefinition definition = plugin.enchants().get(id);
            String canonical = definition == null ? id : definition.id();
            result.merge(canonical, level, Math::max);
        }
        return result == null ? Map.of() : result;
    }

    private static void removeAliasKeys(PersistentDataContainer container, String canonical, SilverEnchantments plugin) {
        String namespace = namespace(plugin);
        for (NamespacedKey namespacedKey : new java.util.HashSet<>(container.getKeys())) {
            if (!namespacedKey.getNamespace().equalsIgnoreCase(namespace)) {
                continue;
            }
            String raw = namespacedKey.getKey();
            if (!isEnchantTag(container, namespacedKey)) {
                continue;
            }
            String id = raw.substring(PREFIX.length());
            if (id.equals(canonical)) {
                continue;
            }
            EnchantDefinition definition = plugin.enchants().get(id);
            if (definition != null && definition.id().equals(canonical)) {
                container.remove(namespacedKey);
            }
        }
    }

    private static boolean isEnchantTag(PersistentDataContainer container, NamespacedKey key) {
        String raw = key.getKey();
        return raw.startsWith(PREFIX) && !raw.equals(DISPLAY_KEY) && !raw.equals(GLINT_KEY)
                && !raw.equals(com.silverenchant.state.StateService.ITEM_UID_KEY)
                && container.has(key, PersistentDataType.INTEGER);
    }

    private static NamespacedKey key(SilverEnchantments plugin, String canonical) {
        return new NamespacedKey(plugin, PREFIX + canonical);
    }

    /**
     * 插件命名空间在进程内不会变，缓存一次即可。
     * 旧实现每次读取都 {@code toLowerCase} 造一个新串，而受击一次要扫 5 件装备。
     */
    private static String namespace(SilverEnchantments plugin) {
        String cached = NAMESPACE;
        if (cached != null) {
            return cached;
        }
        String value = plugin.getName().toLowerCase(Locale.ROOT);
        NAMESPACE = value;
        return value;
    }
}
