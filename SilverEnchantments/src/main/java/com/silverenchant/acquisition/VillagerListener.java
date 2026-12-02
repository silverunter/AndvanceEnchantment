package com.silverenchant.acquisition;

import com.silverenchant.diagnostics.RandomSource;
import com.silverenchant.SilverEnchantments;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantManager;
import org.bukkit.Material;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/**
 * 用自定义附魔书替换图书管理员新生成的附魔书交易。
 */
public final class VillagerListener implements Listener {

    private final SilverEnchantments plugin;

    public VillagerListener(SilverEnchantments plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAcquireTrade(VillagerAcquireTradeEvent event) {
        if (!plugin.config().villagerEnabled()) {
            return;
        }
        if (!(event.getEntity() instanceof Villager villager) || villager.getProfession() != Villager.Profession.LIBRARIAN) {
            return;
        }

        MerchantRecipe original = event.getRecipe();
        if (original == null || original.getResult().getType() != Material.ENCHANTED_BOOK) {
            return;
        }

        int maxTrades = plugin.config().villagerMaxTrades();
        if (maxTrades <= 0) {
            return;
        }

        var data = villager.getPersistentDataContainer();
        int added = data.getOrDefault(plugin.customTradesKey(), PersistentDataType.INTEGER, 0);
        if (added >= maxTrades) {
            return;
        }

        if (RandomSource.nextDouble() < plugin.config().villagerPassThroughChance()) {
            return;
        }

        List<EnchantDefinition> pool = plugin.enchants().filter(definition -> definition.acquisition().villager().enabled());
        EnchantDefinition picked = EnchantManager.pickWeighted(pool,
                definition -> definition.acquisition().villager().weight());
        if (picked == null) {
            return;
        }

        EnchantDefinition.Source source = picked.acquisition().villager();
        int min = Math.max(1, Math.min(source.minLevel(), picked.maxLevel()));
        int max = Math.max(min, Math.min(source.maxLevel(), picked.maxLevel()));
        int level = RandomSource.nextInt(min, max);

        ItemStack book = plugin.service().createBook(picked, level);
        MerchantRecipe recipe = new MerchantRecipe(book, Math.max(1, original.getMaxUses()));
        recipe.addIngredient(new ItemStack(Material.EMERALD, source.price()));
        recipe.setExperienceReward(true);
        recipe.setVillagerExperience(5);

        event.setRecipe(recipe);
        data.set(plugin.customTradesKey(), PersistentDataType.INTEGER, added + 1);
    }
}
