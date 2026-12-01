package com.silverenchant.listener;

import com.silverenchant.SilverEnchantments;
import com.silverenchant.enchant.EnchantStorage;
import com.silverenchant.util.ItemUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * 在玩家上线、打开容器、切换手持物品时补渲染 Lore，修复旧物品与外部插件写入的物品。
 */
public final class DisplayListener implements Listener {

    private final SilverEnchantments plugin;

    public DisplayListener(SilverEnchantments plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> refreshInventory(event.getPlayer().getInventory()), 20L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryOpen(InventoryOpenEvent event) {
        refreshInventory(event.getInventory());
        if (event.getPlayer() instanceof Player player) {
            refreshInventory(player.getInventory());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        int slot = event.getNewSlot();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            ItemStack item = player.getInventory().getItem(slot);
            if (!ItemUtils.isEmpty(item) && EnchantStorage.refresh(item)) {
                player.getInventory().setItem(slot, item);
            }
        }, 1L);
    }

    private void refreshInventory(Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack[] contents = inventory.getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (ItemUtils.isEmpty(item)) {
                continue;
            }
            if (EnchantStorage.refresh(item)) {
                inventory.setItem(slot, item);
            }
        }
    }

    /**
     * 配置重载后重刷在线玩家的背包 Lore（含护甲与副手），
     * 避免改名/改稀有度后物品上还挂着旧文案。
     */
    public int refreshAll() {
        int players = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            refreshInventory(player.getInventory());
            players++;
        }
        return players;
    }
}
