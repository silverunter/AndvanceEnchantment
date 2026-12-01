package com.silverenchant.enchant;

import org.bukkit.Material;
import org.bukkit.Tag;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 物品适用范围解析。
 *
 * <p>targets 支持类别（SWORD / AXE / HELMET / WEAPON / ARMOR / ALL …）、
 * 原版物品标签以及具体 Material 名。</p>
 *
 * <p>注意：类别到 {@link Tag} 的解析放在方法内部按需触发，而不是静态字段。
 * 这样加载期的校验不需要服务端注册表，只有真正用到类别时才触碰 Tag。</p>
 */
public final class EnchantTargets {

    /** 解析结果：可用材料集合 + 无法识别的条目（供加载期校验定位拼写错误）。 */
    public record ParsedTargets(Set<Material> materials, List<String> unknown) {
    }

    private static final List<String> TAG_CATEGORIES = List.of(
            "SWORD", "AXE", "PICKAXE", "SHOVEL", "HOE",
            "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS");

    private static final List<String> ITEM_CATEGORIES = List.of(
            "BOW", "CROSSBOW", "TRIDENT", "MACE", "SHIELD", "ELYTRA", "FISHING_ROD");

    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("SWORD", "剑"),
            Map.entry("AXE", "斧"),
            Map.entry("PICKAXE", "镐"),
            Map.entry("SHOVEL", "锹"),
            Map.entry("HOE", "锄"),
            Map.entry("HELMET", "头盔"),
            Map.entry("CHESTPLATE", "胸甲"),
            Map.entry("LEGGINGS", "护腿"),
            Map.entry("BOOTS", "靴子"),
            Map.entry("BOW", "弓"),
            Map.entry("CROSSBOW", "弩"),
            Map.entry("TRIDENT", "三叉戟"),
            Map.entry("MACE", "重锤"),
            Map.entry("SHIELD", "盾牌"),
            Map.entry("ELYTRA", "鞘翅"),
            Map.entry("FISHING_ROD", "钓鱼竿")
    );

    private EnchantTargets() {
    }

    /**
     * 解析并保留无法识别的条目。调用方（加载校验）据此报错，
     * 避免 {@code targets: [SOWRD]} 这类拼写错误被静默降级成默认武器。
     */
    public static ParsedTargets parseDetailed(List<String> entries) {
        Set<Material> materials = EnumSet.noneOf(Material.class);
        List<String> unknown = new ArrayList<>();
        if (entries == null) {
            return new ParsedTargets(materials, unknown);
        }

        for (String raw : entries) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String key = raw.trim().toUpperCase(Locale.ROOT);
            if (addCategory(key, materials)) {
                continue;
            }
            Material material = Material.matchMaterial(key);
            if (material != null) {
                materials.add(material);
            } else {
                unknown.add(raw.trim());
            }
        }
        return new ParsedTargets(materials, unknown);
    }

    public static Set<Material> parse(List<String> entries) {
        if (entries == null || entries.isEmpty()) {
            return weaponTargets();
        }
        ParsedTargets parsed = parseDetailed(entries);
        return parsed.materials().isEmpty() ? weaponTargets() : parsed.materials();
    }

    public static List<String> describe(Set<Material> targets) {
        Set<String> labels = new LinkedHashSet<>();
        Set<Material> remaining = targets.isEmpty() ? EnumSet.noneOf(Material.class) : EnumSet.copyOf(targets);

        for (String category : TAG_CATEGORIES) {
            Set<Material> values = categoryMaterials(category);
            if (!values.isEmpty() && remaining.containsAll(values)) {
                labels.add(LABELS.getOrDefault(category, category));
                remaining.removeAll(values);
            }
        }
        for (String category : ITEM_CATEGORIES) {
            Set<Material> values = categoryMaterials(category);
            if (!values.isEmpty() && remaining.containsAll(values)) {
                labels.add(LABELS.getOrDefault(category, category));
                remaining.removeAll(values);
            }
        }
        for (Material material : remaining) {
            labels.add(com.silverenchant.util.ItemUtils.humanize(material));
        }

        return new ArrayList<>(labels);
    }

    /** 类别 → 材料集合；不认识的类别返回空集合。 */
    public static Set<Material> categoryMaterials(String category) {
        Set<Material> materials = EnumSet.noneOf(Material.class);
        addCategory(category == null ? "" : category.trim().toUpperCase(Locale.ROOT), materials);
        return materials;
    }

    private static boolean addCategory(String key, Set<Material> output) {
        switch (key) {
            case "SWORD" -> output.addAll(Tag.ITEMS_SWORDS.getValues());
            case "AXE" -> output.addAll(Tag.ITEMS_AXES.getValues());
            case "PICKAXE" -> output.addAll(Tag.ITEMS_PICKAXES.getValues());
            case "SHOVEL" -> output.addAll(Tag.ITEMS_SHOVELS.getValues());
            case "HOE" -> output.addAll(Tag.ITEMS_HOES.getValues());
            case "HELMET" -> output.addAll(Tag.ITEMS_HEAD_ARMOR.getValues());
            case "CHESTPLATE" -> output.addAll(Tag.ITEMS_CHEST_ARMOR.getValues());
            case "LEGGINGS" -> output.addAll(Tag.ITEMS_LEG_ARMOR.getValues());
            case "BOOTS" -> output.addAll(Tag.ITEMS_FOOT_ARMOR.getValues());
            case "WEAPON" -> {
                output.addAll(Tag.ITEMS_SWORDS.getValues());
                output.addAll(Tag.ITEMS_AXES.getValues());
            }
            case "ARMOR" -> {
                output.addAll(Tag.ITEMS_HEAD_ARMOR.getValues());
                output.addAll(Tag.ITEMS_CHEST_ARMOR.getValues());
                output.addAll(Tag.ITEMS_LEG_ARMOR.getValues());
                output.addAll(Tag.ITEMS_FOOT_ARMOR.getValues());
            }
            case "TOOL" -> {
                output.addAll(Tag.ITEMS_PICKAXES.getValues());
                output.addAll(Tag.ITEMS_SHOVELS.getValues());
                output.addAll(Tag.ITEMS_HOES.getValues());
            }
            case "RANGED" -> {
                output.add(Material.BOW);
                output.add(Material.CROSSBOW);
                output.add(Material.TRIDENT);
            }
            case "ALL" -> {
                for (Material material : Material.values()) {
                    if (material.isItem() && !material.isAir()) {
                        output.add(material);
                    }
                }
            }
            case "BOW" -> output.add(Material.BOW);
            case "CROSSBOW" -> output.add(Material.CROSSBOW);
            case "TRIDENT" -> output.add(Material.TRIDENT);
            case "MACE" -> output.add(Material.MACE);
            case "SHIELD" -> output.add(Material.SHIELD);
            case "ELYTRA" -> output.add(Material.ELYTRA);
            case "FISHING_ROD" -> output.add(Material.FISHING_ROD);
            default -> {
                return false;
            }
        }
        return true;
    }

    private static Set<Material> weaponTargets() {
        Set<Material> materials = EnumSet.noneOf(Material.class);
        materials.addAll(Tag.ITEMS_SWORDS.getValues());
        materials.addAll(Tag.ITEMS_AXES.getValues());
        return materials;
    }
}
