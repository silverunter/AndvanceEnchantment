package com.silverenchant.api;

import com.silverenchant.SilverEnchantments;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantService;
import com.silverenchant.enchant.EnchantStorage;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * 给其他插件使用的公开接口。
 */
public final class SilverEnchantsAPI {

    private static volatile SilverEnchantments plugin;
    public static final int EXTENSION_API_VERSION = 1;

    private SilverEnchantsAPI() {
    }

    public static void init(SilverEnchantments instance) {
        plugin = instance;
    }

    public static boolean isAvailable() {
        SilverEnchantments active = plugin;
        return active != null && active.isEnabled();
    }

    /** Register an owner-namespaced effect; run on the server thread, then reload its configured YAML. */
    public static OwnedExtensions.Registration registerEffect(org.bukkit.plugin.Plugin owner,
                                                             com.silverenchant.effect.EnchantEffect effect) {
        if (!isAvailable()) throw new IllegalStateException("SilverEnchantments is not active");
        return OwnedExtensions.addEffect(owner, effect);
    }

    /** Register an owner-namespaced condition; run on the server thread, then reload its configured YAML. */
    public static OwnedExtensions.Registration registerCondition(org.bukkit.plugin.Plugin owner,
                                                               com.silverenchant.condition.EnchantCondition condition) {
        if (!isAvailable()) throw new IllegalStateException("SilverEnchantments is not active");
        return OwnedExtensions.addCondition(owner, condition);
    }

    /** Register an explicit YAML trigger on the server thread. Fires only for the player's main hand. */
    public static OwnedExtensions.TriggerRegistration registerTrigger(org.bukkit.plugin.Plugin owner, String id) {
        if (!isAvailable()) throw new IllegalStateException("SilverEnchantments is not active");
        return OwnedExtensions.addTrigger(owner, id);
    }

    public static Optional<EnchantDefinition> getEnchant(String id) {
        return plugin == null ? Optional.empty() : plugin.enchants().find(id);
    }

    public static Collection<EnchantDefinition> getEnchants() {
        return plugin == null ? java.util.List.of() : plugin.enchants().all();
    }

    public static boolean isCustomEnchant(String id) {
        return getEnchant(id).isPresent();
    }

    public static Map<String, Integer> getEnchantsOn(ItemStack item) {
        return EnchantStorage.getEnchants(item);
    }

    public static int getLevel(ItemStack item, String id) {
        return EnchantStorage.getLevel(item, id);
    }

    public static EnchantService.Result apply(ItemStack item, String id, int level, Player player, boolean force) {
        if (plugin == null) {
            return EnchantService.Result.NOT_APPLICABLE;
        }
        EnchantDefinition definition = plugin.enchants().get(id);
        return definition == null
                ? EnchantService.Result.NOT_APPLICABLE
                : plugin.service().apply(item, definition, level, player, force);
    }

    public static boolean remove(ItemStack item, String id) {
        return plugin != null && plugin.service().remove(item, id);
    }

    public static ItemStack createBook(String id, int level) {
        if (plugin == null) {
            return null;
        }
        EnchantDefinition definition = plugin.enchants().get(id);
        return definition == null ? null : plugin.service().createBook(definition, level);
    }

    /**
     * Adds a deny-only scope for an online player, without changing their items or global rules.
     * Call on the main thread. Close on match exit (including same-world transitions).
     * Quit, world change and owner-plugin disable also release the scope.
     */
    public static MatchRules.Scope beginMatchScope(org.bukkit.plugin.Plugin owner, Player player,
                                                    java.util.UUID matchId, java.util.Set<String> disabledEnchants) {
        if (!org.bukkit.Bukkit.isPrimaryThread() || plugin == null || !plugin.isEnabled()
                || owner == null || !owner.isEnabled() || player == null || !player.isOnline()) {
            throw new IllegalStateException("An enabled integration and online player on the server thread are required");
        }
        var disabled = new java.util.HashSet<String>();
        for (String id : java.util.Set.copyOf(disabledEnchants)) {
            EnchantDefinition definition = plugin.enchants().get(id);
            if (definition == null) throw new IllegalArgumentException("Unknown enchantment: " + id);
            disabled.add(definition.id());
        }
        return plugin.matchRules().bind(owner, player.getUniqueId(), matchId, disabled);
    }

    /**
     * Explicitly binds a configured deny-only profile to an online player. Existing bindings
     * keep their starting rules when config is reloaded; the next bind reads the new profile.
     */
    public static MatchRules.Scope beginMatchProfile(org.bukkit.plugin.Plugin owner, Player player,
                                                      java.util.UUID matchId, String profile) {
        if (!org.bukkit.Bukkit.isPrimaryThread() || plugin == null || !plugin.isEnabled()
                || owner == null || !owner.isEnabled() || player == null || !player.isOnline()) {
            throw new IllegalStateException("An enabled integration and online player on the server thread are required");
        }
        return plugin.matchRules().bind(owner, player.getUniqueId(), matchId, plugin.config().matchProfile(profile));
    }

    public static void refreshDisplay(ItemStack item) {
        EnchantStorage.refresh(item);
    }
}
