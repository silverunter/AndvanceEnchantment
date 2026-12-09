package com.silverenchant.gui;

import com.silverenchant.SilverEnchantments;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantSearch;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

import java.util.*;

public final class HologramCatalog implements Listener {
    private static final Key PACK_FONT = Key.key("silverenchant", "hologram");
    private static final int PAGE_SIZE = 6;
    private static final int ROWS = 9;
    private static final double STEP = .21;
    private static final double WIDTH = 1.30;
    private final SilverEnchantments plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, UUID> proxyOwners = new HashMap<>();

    public HologramCatalog(SilverEnchantments plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::refresh, 1, 2);
    }

    public void open(Player player, EnchantSearch search, boolean styled) {
        close(player);
        Location eye = player.getEyeLocation();
        Location level = eye.clone();
        level.setPitch(0);
        Vector normal = level.getDirection();
        Vector right = normal.clone().crossProduct(new Vector(0, 1, 0));
        Location center = level.add(normal.clone().multiply(2.65));
        if (Math.abs(eye.getPitch()) > 35 || player.isDead() || player.isInsideVehicle()
                || !clear(eye, center)) {
            player.sendMessage("没有足够空间打开全息百科，已切换到普通百科。");
            new EnchantBrowserGui(plugin, player, EnchantBrowserGui.Category.ALL, 1, search).open();
            return;
        }
        player.closeInventory();
        var entries = plugin.enchants().enabled().stream().filter(search::matches)
                .sorted(Comparator.comparingInt((EnchantDefinition d) -> d.rarity().order())
                        .thenComparing(EnchantDefinition::displayNamePlain).thenComparing(EnchantDefinition::id))
                .toList();
        Session s = new Session(eye, center, normal, right, entries, styled);
        sessions.put(player.getUniqueId(), s);
        try {
            for (int i = 0; i < ROWS; i++) {
                Location point = center.clone().add(0, rowHeight(i) - .06, 0);
                TextDisplay display = eye.getWorld().spawn(point, TextDisplay.class, entity -> {
                    entity.setPersistent(false);
                    entity.setVisibleByDefault(false);
                    entity.setBillboard(Display.Billboard.FIXED);
                    entity.setShadowed(true);
                    entity.setBackgroundColor(Color.fromARGB(170, 14, 20, 36));
                    entity.setLineWidth(256);
                    var transform = entity.getTransformation();
                    transform.getScale().set(.72f);
                    entity.setTransformation(transform);
                    entity.setViewRange(.4f);
                });
                s.displays.add(display);
                player.showEntity(plugin, display);
            }
            if (styled) {
                var behind = center.clone().add(normal.clone().multiply(.035)).subtract(0, .99, 0);
                TextDisplay frame = eye.getWorld().spawn(behind, TextDisplay.class, entity -> {
                    entity.setPersistent(false);
                    entity.setVisibleByDefault(false);
                    entity.setBillboard(Display.Billboard.FIXED);
                    entity.setDefaultBackground(false);
                    entity.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                    entity.setBrightness(new Display.Brightness(15, 15));
                    entity.setLineWidth(160);
                    entity.setViewRange(.4f);
                    entity.text(packMark('\ue900'));
                });
                s.displays.add(frame);
                player.showEntity(plugin, frame);
            }
            // Overlapping narrow boxes approximate the panel at any yaw; picking still uses its plane.
            for (int column = -3; column <= 3; column++) {
                Location point = center.clone().add(right.clone().multiply(column * .38))
                        .add(normal.clone().multiply(.08)).subtract(0, .95, 0);
                Interaction proxy = eye.getWorld().spawn(point, Interaction.class, entity -> {
                    entity.setPersistent(false);
                    entity.setVisibleByDefault(false);
                    entity.setGravity(false);
                    entity.setResponsive(true);
                    entity.setInteractionWidth(.42f);
                    entity.setInteractionHeight(1.9f);
                });
                s.proxies.add(proxy);
                proxyOwners.put(proxy.getUniqueId(), player.getUniqueId());
                player.showEntity(plugin, proxy);
            }
            render(s, -1);
        } catch (RuntimeException failure) {
            close(player);
            plugin.getLogger().warning("Could not open private hologram: " + failure.getMessage());
            new EnchantBrowserGui(plugin, player, EnchantBrowserGui.Category.ALL, 1, search).open();
        }
    }

    public void close(Player p) { remove(p.getUniqueId()); }
    public void closeAll() { for (UUID id : List.copyOf(sessions.keySet())) remove(id); }
    private void remove(UUID id) {
        Session s = sessions.remove(id);
        if (s == null) return;
        s.displays.forEach(TextDisplay::remove);
        for (Interaction proxy : s.proxies) {
            proxyOwners.remove(proxy.getUniqueId());
            proxy.remove();
        }
    }

    private void refresh() {
        for (UUID id : List.copyOf(sessions.keySet())) {
            Player p = Bukkit.getPlayer(id);
            Session s = sessions.get(id);
            if (p == null || !valid(p, s)) { remove(id); continue; }
            int row = hovered(p, s);
            if (s.hover != row) render(s, row);
        }
    }

    private boolean valid(Player player, Session s) {
        Location eye = player.getEyeLocation();
        return player.isOnline() && !player.isDead() && !player.isInsideVehicle()
                && player.hasPermission("silverenchant.use") && eye.getWorld().equals(s.eye.getWorld())
                && eye.distanceSquared(s.eye) <= .49
                && System.nanoTime() - s.created < 180_000_000_000L
                && s.displays.stream().allMatch(TextDisplay::isValid)
                && s.proxies.stream().allMatch(Entity::isValid);
    }

    private static boolean clear(Location from, Location to) {
        Vector ray = to.toVector().subtract(from.toVector());
        double length = ray.length();
        return length > .01 && from.getWorld().rayTraceBlocks(from, ray.normalize(), length,
                FluidCollisionMode.NEVER, true) == null;
    }

    static double rowHeight(int row) { return (4 - row) * STEP; }

    // Inputs are expressed in the panel's local right/up/forward coordinates.
    public static int pick(double x, double y, double z, double dx, double dy, double dz) {
        if (z >= -.05 || dz <= .001) return -1;
        double t = -z / dz;
        if (!(t > 0 && t <= 4) || !(Math.abs(x + t * dx) <= WIDTH)) return -1;
        double height = y + t * dy;
        if (!Double.isFinite(height) || Math.abs(height) > 1) return -1;
        int row = (int)Math.round(4 - height / STEP);
        return row >= 0 && row < ROWS && Math.abs(height - rowHeight(row)) <= .095 ? row : -1;
    }

    private static int hovered(Player p, Session s) {
        Location eye = p.getEyeLocation();
        Vector origin = eye.toVector().subtract(s.center.toVector());
        Vector ray = eye.getDirection();
        double depth = origin.dot(s.normal);
        double advance = ray.dot(s.normal);
        int row = pick(origin.dot(s.right), origin.getY(), depth, ray.dot(s.right), ray.getY(), advance);
        if (row < 0 || !clear(eye, eye.clone().add(ray.multiply(-depth / advance)))) return -1;
        return row;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void interact(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player p = event.getPlayer();
        Session s = sessions.get(p.getUniqueId());
        if (s == null) return;
        if (!valid(p, s)) { close(p); return; }
        switch (event.getAction()) {
            case LEFT_CLICK_AIR, LEFT_CLICK_BLOCK -> {
                int row = hovered(p, s);
                if (!actionable(s, row)) return;
                event.setCancelled(true);
                select(s, row);
            }
            case RIGHT_CLICK_AIR, RIGHT_CLICK_BLOCK -> {
                if (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK && hovered(p, s) < 0) {
                    close(p);
                    return;
                }
                event.setCancelled(true);
                back(p, s, false);
            }
            default -> { }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void proxyAttack(PrePlayerAttackEntityEvent event) {
        UUID owner = proxyOwner(event.getAttacked());
        if (owner == null) return; // Normal players, mobs, and other plugins' entities are untouched.
        boolean cancelled = event.isCancelled() && event.willAttack();
        event.setCancelled(true);
        Player p = event.getPlayer();
        if (cancelled || !owner.equals(p.getUniqueId())) return;
        Session s = sessions.get(owner);
        if (s != null && valid(p, s)) select(s, hovered(p, s));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void proxyInteract(PlayerInteractEntityEvent event) { proxyRight(event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void proxyInteractAt(PlayerInteractAtEntityEvent event) { proxyRight(event); }

    private void proxyRight(PlayerInteractEntityEvent event) {
        UUID owner = proxyOwner(event.getRightClicked());
        if (owner == null) return;
        boolean cancelled = event.isCancelled();
        event.setCancelled(true);
        Player p = event.getPlayer();
        if (cancelled || event.getHand() != EquipmentSlot.HAND || !owner.equals(p.getUniqueId())) return;
        Session s = sessions.get(owner);
        if (s != null && valid(p, s) && hovered(p, s) >= 0) back(p, s, true);
    }

    private UUID proxyOwner(Entity entity) {
        return entity instanceof Interaction ? proxyOwners.get(entity.getUniqueId()) : null;
    }

    private void select(Session s, int row) {
        if (!actionable(s, row)) return;
        if (row == 7) s.page--;
        else if (row == 8) s.page++;
        else s.detail = s.entries.get(s.page * PAGE_SIZE + row - 1);
        render(s, -1);
    }

    private void back(Player p, Session s, boolean fromProxy) {
        int tick = Bukkit.getCurrentTick();
        if (s.lastProxyRight == tick) return;
        if (fromProxy) s.lastProxyRight = tick;
        if (s.detail == null) close(p);
        else { s.detail = null; render(s, -1); }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent e) { close(e.getPlayer()); }
    @EventHandler public void quit(PlayerQuitEvent e) { close(e.getPlayer()); }
    @EventHandler public void death(PlayerDeathEvent e) { close(e.getEntity()); }
    @EventHandler public void changedWorld(PlayerChangedWorldEvent e) { close(e.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void inventory(InventoryOpenEvent e) { if (e.getPlayer() instanceof Player p) close(p); }

    private static boolean actionable(Session s, int i) {
        return s.detail == null && ((i >= 1 && i <= PAGE_SIZE && s.page * PAGE_SIZE + i - 1 < s.entries.size())
                || (i == 7 && s.page > 0) || (i == 8 && (s.page + 1) * PAGE_SIZE < s.entries.size()));
    }

    private void render(Session s, int hover) {
        s.hover = hover;
        int pages = Math.max(1, (s.entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        String[] lines = new String[ROWS];
        Arrays.fill(lines, "");
        if (s.detail == null) {
            lines[0] = "✦ 附魔百科 · " + (s.page + 1) + "/" + pages + " ✦";
            if (s.entries.isEmpty()) lines[2] = "没有匹配的附魔";
            for (int i = 0; i < PAGE_SIZE && s.page * PAGE_SIZE + i < s.entries.size(); i++) {
                lines[1 + i] = shortText(s.entries.get(s.page * PAGE_SIZE + i).displayNamePlain(), 16);
            }
            lines[7] = s.page > 0 ? "〈 上一页" : "左键查看";
            lines[8] = s.page + 1 < pages ? "下一页 〉" : "右键退出";
        } else {
            lines[0] = shortText(s.detail.displayNamePlain(), 16);
            lines[1] = shortText(s.detail.id(), 26);
            lines[2] = "最高 " + s.detail.maxLevel() + " 级";
            var description = s.detail.descriptionAt(1);
            for (int i = 0; i < Math.min(4, description.size()); i++) {
                lines[3 + i] = shortText(description.get(i).replaceAll("<[^>]*>|§.", ""), 19);
            }
            lines[7] = "完整详情：/se book";
            lines[8] = "右键返回";
        }
        for (int i = 0; i < ROWS; i++) {
            TextDisplay display = s.displays.get(i);
            boolean selected = hover == i && actionable(s, i);
            display.setBackgroundColor(selected ? Color.fromARGB(240, 15, 99, 112) : Color.fromARGB(170, 14, 20, 36));
            var label = Component.text(lines[i], selected || i == 0 ? NamedTextColor.AQUA : NamedTextColor.WHITE);
            if (s.styled && (selected || i == 0)) {
                label = Component.text().append(packMark(selected ? '\ue902' : '\ue901'))
                        .append(Component.space()).append(label).append(Component.space())
                        .append(packMark(selected ? '\ue903' : '\ue901')).build();
            } else if (selected) {
                label = Component.text("❯ " + lines[i] + " ❮", NamedTextColor.AQUA);
            }
            display.text(label);
        }
    }

    private static Component packMark(char code) {
        return Component.text(code).font(PACK_FONT);
    }

    private static String shortText(String text, int count) {
        String clean = text.replaceAll("\\p{Cntrl}", " ").strip();
        return clean.codePointCount(0, clean.length()) <= count ? clean
                : clean.substring(0, clean.offsetByCodePoints(0, count - 1)) + "…";
    }

    private static final class Session {
        final Location eye, center;
        final Vector normal, right;
        final List<EnchantDefinition> entries;
        final List<TextDisplay> displays = new ArrayList<>();
        final List<Interaction> proxies = new ArrayList<>();
        int lastProxyRight = Integer.MIN_VALUE;
        final boolean styled;
        final long created = System.nanoTime();
        int page, hover = -1;
        EnchantDefinition detail;
        Session(Location eye, Location center, Vector normal, Vector right, List<EnchantDefinition> entries, boolean styled) {
            this.eye = eye; this.center = center; this.normal = normal; this.right = right; this.entries = entries; this.styled = styled;
        }
    }
}
