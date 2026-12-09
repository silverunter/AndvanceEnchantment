package com.silverenchant.acquisition;

import com.silverenchant.diagnostics.RandomSource;
import com.silverenchant.SilverEnchantments;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantManager;
import com.silverenchant.enchant.EnchantStorage;
import com.silverenchant.util.ItemUtils;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 战利品箱 / 钓鱼 / 生物掉落 / 袭击奖励统一走 LootGenerateEvent。
 */
public final class LootListener implements Listener {

    private final SilverEnchantments plugin;

    public LootListener(SilverEnchantments plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLootGenerate(LootGenerateEvent event) {
        if (!plugin.config().lootEnabled()) {
            return;
        }

        String tableKey = event.getLootTable() == null ? "" : event.getLootTable().getKey().toString().toLowerCase(Locale.ROOT);
        if (!matchesFilters(tableKey)) {
            return;
        }

        List<ItemStack> loot = event.getLoot();
        for (int index = 0; index < loot.size(); index++) {
            ItemStack item = loot.get(index);
            if (ItemUtils.isEmpty(item) || EnchantStorage.hasAny(item)) {
                continue;
            }
            // An enchanted book is unstackable. Never turn a whole stack into rewards
            // or discard the extra books while converting it.
            if (item.getType() == Material.BOOK && item.getAmount() != 1) {
                continue;
            }
            if (RandomSource.nextDouble() >= plugin.config().lootChance()) {
                continue;
            }

            boolean book = ItemUtils.isBook(item);
            List<EnchantDefinition> pool = plugin.enchants().filter(definition ->
                    definition.acquisition().loot().enabled()
                            && (book ? definition.supportsBook() : definition.applicableTo(item.getType())));
            if (pool.isEmpty()) {
                continue;
            }

            int wanted = plugin.config().lootMaxEnchants();
            Map<String, Integer> changes = new LinkedHashMap<>();
            Set<String> chosen = new HashSet<>();

            for (int attempt = 0; attempt < wanted; attempt++) {
                List<EnchantDefinition> candidates = new ArrayList<>();
                for (EnchantDefinition definition : pool) {
                    if (chosen.contains(definition.id())) {
                        continue;
                    }
                    if (!conflictsWithChosen(definition, chosen)) {
                        candidates.add(definition);
                    }
                }
                EnchantDefinition picked = EnchantManager.pickWeighted(candidates,
                        definition -> definition.acquisition().loot().weight());
                if (picked == null) {
                    break;
                }
                chosen.add(picked.id());

                EnchantDefinition.Source source = picked.acquisition().loot();
                int min = Math.max(1, Math.min(source.minLevel(), picked.maxLevel()));
                int max = Math.max(min, Math.min(source.maxLevel(), picked.maxLevel()));
                changes.put(picked.id(), RandomSource.nextInt(min, max));
            }

            if (!changes.isEmpty()) {
                ItemStack result = item;
                if (item.getType() == Material.BOOK) {
                    result = item.clone();
                    result.setType(Material.ENCHANTED_BOOK);
                }
                EnchantStorage.applyAll(result, changes);
                loot.set(index, result);
            }
        }
    }

    private boolean conflictsWithChosen(EnchantDefinition definition, Set<String> chosen) {
        for (String other : chosen) {
            if (definition.conflicts().contains(other)) {
                return true;
            }
            EnchantDefinition otherDefinition = plugin.enchants().get(other);
            if (otherDefinition != null && otherDefinition.conflicts().contains(definition.id())) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesFilters(String tableKey) {
        List<String> filters = plugin.config().lootFilters();
        if (filters.isEmpty()) {
            return true;
        }
        for (String filter : filters) {
            if (tableKey.contains(filter)) {
                return true;
            }
        }
        return false;
    }
}
