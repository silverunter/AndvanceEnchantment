package com.silverenchant.targeting;

import com.silverenchant.effect.EffectContext;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;

/**
 * 把 {@link TargetSpec} 落到真实的 Bukkit 实体上。
 *
 * <p>空间选择只扫描**锚点周围已加载**的实体（{@code World#getNearbyEntities}），
 * 不会为了找目标去加载区块；半径在 {@link TargetSpec} 里已经夹到 16 格以内。
 * 锚点取 {@code EffectContext#location()}：有受害者时是受害者位置，否则是玩家位置，
 * 也就是近战命中的那个点上。</p>
 */
public final class TargetResolver {

    private static final Set<String> WARNED_TYPES = ConcurrentHashMap.newKeySet();

    private TargetResolver() {
    }

    /**
     * 解析出本次效果要作用的实体。
     *
     * <p>单点选择（self / victim / attacker）不做任何过滤，空就是空，调用方直接跳过；
     * 只有空间选择会套用距离、类型、阵营、视线过滤。</p>
     */
    public static List<LivingEntity> resolve(EffectContext context, TargetSpec spec) {
        return switch (spec.kind()) {
            case SELF -> single(context.player());
            case VICTIM -> {
                LivingEntity victim = context.victim();
                if (victim != null) {
                    yield List.of(victim);
                }
                yield spec.selfFallback() ? single(context.player()) : List.of();
            }
            case ATTACKER -> single(context.attacker());
            case NEAREST, RADIUS -> scan(context, spec);
        };
    }

    private static List<LivingEntity> single(LivingEntity entity) {
        return entity == null ? List.of() : List.of(entity);
    }

    private static List<LivingEntity> scan(EffectContext context, TargetSpec spec) {
        Player player = context.player();
        Location anchor = context.location();
        World world = anchor.getWorld();
        if (world == null) {
            return List.of();
        }

        warnUnknownTypes(context, spec);
        boolean needAlly = spec.faction() != Faction.ANY;
        double radius = spec.radius();

        Collection<Entity> nearby;
        try {
            nearby = world.getNearbyEntities(anchor, radius, radius, radius,
                    entity -> entity instanceof LivingEntity);
        } catch (RuntimeException exception) {
            // 世界正在卸载之类的边缘情况：当作没有目标，不让一条效果把事件打崩
            context.debug("扫描周围实体失败: " + exception.getMessage());
            return List.of();
        }

        List<TargetCandidate> pool = new ArrayList<>(Math.min(nearby.size(), TargetSpec.MAX_POOL));
        Map<Long, LivingEntity> byId = new HashMap<>(Math.min(nearby.size() * 2, 512));
        for (Entity entity : nearby) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            TargetCandidate candidate = new TargetCandidate(
                    living.getEntityId(),
                    normalizeType(living),
                    living.getLocation().distance(anchor),
                    living.getHealth(),
                    needAlly && isAlly(player, living),
                    living.equals(player),
                    !living.isDead() && living.isValid(),
                    living instanceof Player other && other.getGameMode() == GameMode.SPECTATOR,
                    !spec.lineOfSight() || hasLoadedLineOfSight(world, player, living));
            pool.add(candidate);
            byId.put(candidate.id(), living);
        }

        List<TargetCandidate> picked = TargetPicker.select(pool, spec);
        if (picked.isEmpty()) {
            return List.of();
        }
        List<LivingEntity> result = new ArrayList<>(picked.size());
        for (TargetCandidate candidate : picked) {
            LivingEntity entity = byId.get(candidate.id());
            if (entity != null) {
                result.add(entity);
            }
        }
        return List.copyOf(result);
    }

    /** 实体类型统一成大写枚举名，和配置里的写法对齐。 */
    private static String normalizeType(LivingEntity entity) {
        return TargetTypes.normalize(entity.getType().name());
    }

    /** 同一条计分板队伍算友方；没有队伍的一律算敌方。 */
    private static boolean hasLoadedLineOfSight(World world, Player viewer, LivingEntity target) {
        if (!viewer.getWorld().equals(world) || !target.getWorld().equals(world)) return false;
        if (viewer.equals(target)) return true;
        Location start = viewer.getEyeLocation();
        Location end = target.getEyeLocation();
        // Match the native visibility distance bound before checking the conservative chunk rectangle.
        if (start.distanceSquared(end) > 128.0 * 128.0) return false;
        int minX = Math.min(start.getBlockX(), end.getBlockX()) >> 4;
        int maxX = Math.max(start.getBlockX(), end.getBlockX()) >> 4;
        int minZ = Math.min(start.getBlockZ(), end.getBlockZ()) >> 4;
        int maxZ = Math.max(start.getBlockZ(), end.getBlockZ()) >> 4;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (!world.isChunkLoaded(x, z)) return false;
            }
        }
        return viewer.hasLineOfSight(target);
    }

    private static boolean isAlly(Player player, Entity entity) {
        if (entity.equals(player)) {
            return true;
        }
        Team mine = player.getScoreboard().getEntryTeam(player.getName());
        if (mine == null) {
            return false;
        }
        String entry = entity instanceof Player other ? other.getName() : entity.getUniqueId().toString();
        Team theirs = player.getScoreboard().getEntryTeam(entry);
        return theirs != null && mine.getName().equals(theirs.getName());
    }

    private static void warnUnknownTypes(EffectContext context, TargetSpec spec) {
        for (String type : spec.types()) {
            if (TargetTypes.isKnown(type)) {
                continue;
            }
            String signature = context.enchant().id() + "/" + type;
            if (WARNED_TYPES.add(signature)) {
                context.warn("未知实体类型 '" + type + "'，该过滤器不会命中任何实体");
            }
        }
    }
}
