package com.silverenchant.acquisition;

import com.silverenchant.diagnostics.RandomSource;
import com.silverenchant.SilverEnchantments;
import com.silverenchant.config.PluginConfig;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantManager;
import org.bukkit.Material;
import com.silverenchant.util.ItemUtils;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class TableRoller {

    public record Roll(EnchantDefinition definition, int level) {
    }

    private TableRoller() {
    }

    /**
     * 附魔台抽取：按「基础概率 / 递减系数^第几个」逐个尝试，
     * 等级随附魔花费（1-30 级）提升，并对随机值做曲线压缩，使高等级更稀有。
     */
    public static List<Roll> roll(SilverEnchantments plugin, ItemStack item, int cost) {
        PluginConfig config = plugin.config();
        boolean book = ItemUtils.isBook(item);

        List<EnchantDefinition> pool = plugin.enchants().filter(definition ->
                definition.acquisition().table().enabled()
                        && (book ? definition.supportsBook() : definition.applicableTo(item.getType())));
        if (pool.isEmpty()) {
            return List.of();
        }

        double baseChance = config.tableBaseChance() * (book ? config.tableBookMultiplier() : 1.0);
        if (baseChance <= 0) {
            return List.of();
        }

        double power = Math.max(0, Math.min(1, cost / 30.0));
        List<Roll> results = new ArrayList<>();
        Set<String> chosen = new HashSet<>();

        for (int index = 0; index < config.tableMaxEnchants(); index++) {
            double chance = baseChance / Math.pow(config.tableChanceReduction(), index);
            if (RandomSource.nextDouble() >= chance) {
                break;
            }

            List<EnchantDefinition> candidates = new ArrayList<>();
            for (EnchantDefinition definition : pool) {
                if (chosen.contains(definition.id())) {
                    continue;
                }
                boolean conflict = false;
                for (String other : chosen) {
                    EnchantDefinition otherDefinition = plugin.enchants().get(other);
                    if (definition.conflicts().contains(other)
                            || (otherDefinition != null && otherDefinition.conflicts().contains(definition.id()))) {
                        conflict = true;
                        break;
                    }
                }
                if (!conflict) {
                    candidates.add(definition);
                }
            }

            EnchantDefinition picked = EnchantManager.pickWeighted(candidates,
                    definition -> definition.acquisition().table().weight());
            if (picked == null) {
                break;
            }

            chosen.add(picked.id());
            results.add(new Roll(picked, rollLevel(plugin, picked, power)));
        }
        return results;
    }

    private static int rollLevel(SilverEnchantments plugin, EnchantDefinition definition, double power) {
        EnchantDefinition.Source source = definition.acquisition().table();
        int min = Math.max(1, Math.min(source.minLevel(), definition.maxLevel()));
        int max = Math.max(min, Math.min(source.maxLevel(), definition.maxLevel()));
        int capped = Math.min(max, plugin.config().tableMaxLevel());

        int upper = min + (int) Math.round((capped - min) * power);
        upper = Math.max(min, Math.min(capped, upper));

        double roll = Math.pow(RandomSource.nextDouble(), plugin.config().tableLevelCurve());
        int level = min + (int) Math.floor(roll * (upper - min + 1));
        return Math.max(min, Math.min(upper, level));
    }
}
