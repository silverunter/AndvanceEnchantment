package com.silverenchant.targeting;

import com.silverenchant.effect.Args;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 一次效果执行的目标选择配置。
 *
 * <p>数值参数（{@code radius} / {@code limit}）支持表达式，因此只能在执行时解析；
 * 解析失败一律退回默认值并只警告一次，不会让一条写错的参数把效果整体拦下。</p>
 *
 * <p>关键约定：{@link TargetKind#SELF} / {@link TargetKind#VICTIM} / {@link TargetKind#ATTACKER}
 * 是「单点」选择，**不套用任何过滤**（距离、类型、阵营、视线都忽略），
 * 这样 v2.0 的老配置行为完全不变；过滤只作用于 {@code nearest} / {@code radius}。</p>
 *
 * @param kind         选择方式
 * @param radius       扫描半径（仅空间选择使用），越界会被夹到 [0.5, 16]
 * @param limit        数量上限，0 表示不限（仍受 {@link #MAX_POOL} 兜底）
 * @param types        实体类型白名单（大写），空表示不限
 * @param faction      阵营过滤
 * @param lineOfSight  是否要求玩家能直接看到目标
 * @param includeSelf  空间选择时是否把自己算进去
 * @param order        排序规则
 * @param selfFallback 单点 VICTIM 为空时退化为自己（{@code potion_effect} 的老行为）
 */
public record TargetSpec(TargetKind kind, double radius, int limit, Set<String> types,
                         Faction faction, boolean lineOfSight, boolean includeSelf,
                         TargetOrder order, boolean selfFallback) {

    public static final double MIN_RADIUS = 0.5;
    public static final double MAX_RADIUS = 16.0;
    public static final int MAX_LIMIT = 64;
    /** 一次扫描最多考虑多少实体（不限数量时的硬上限，防止半径内实体过多）。 */
    public static final int MAX_POOL = 256;

    private static final double DEFAULT_RADIUS = 4.0;
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    public TargetSpec {
        kind = kind == null ? TargetKind.VICTIM : kind;
        radius = Double.isFinite(radius) ? Math.min(MAX_RADIUS, Math.max(MIN_RADIUS, radius)) : DEFAULT_RADIUS;
        limit = limit <= 0 ? 0 : Math.min(MAX_LIMIT, limit);
        types = types == null || types.isEmpty() ? Set.of() : Set.copyOf(types);
        faction = faction == null ? Faction.ANY : faction;
        order = order == null ? TargetOrder.NEAREST : order;
    }

    // ------------------------------------------------------------------
    // 常用默认值：效果的「历史默认目标」都在这里定义
    // ------------------------------------------------------------------

    public static TargetSpec single(TargetKind kind) {
        return new TargetSpec(kind, DEFAULT_RADIUS, 1, Set.of(), Faction.ANY,
                false, false, TargetOrder.NEAREST, false);
    }

    /** 事件对方（近战/击杀是受害者）。 */
    public static TargetSpec victim() {
        return single(TargetKind.VICTIM);
    }

    /** 自己。 */
    public static TargetSpec self() {
        return single(TargetKind.SELF);
    }

    /** 对方，但对方不存在时退化为自己（{@code potion_effect} 的历史行为）。 */
    public static TargetSpec victimOrSelf() {
        return new TargetSpec(TargetKind.VICTIM, DEFAULT_RADIUS, 1, Set.of(), Faction.ANY,
                false, false, TargetOrder.NEAREST, true);
    }

    /** 半径内全部实体（爆炸类效果的默认形态）。 */
    public static TargetSpec area(double radius, int limit) {
        return new TargetSpec(TargetKind.RADIUS, radius, limit, Set.of(), Faction.ANY,
                false, false, TargetOrder.NEAREST, false);
    }

    public TargetSpec withSelfFallback(boolean value) {
        return new TargetSpec(kind, radius, limit, types, faction, lineOfSight, includeSelf, order, value);
    }

    public boolean spatial() {
        return kind.spatial();
    }

    // ------------------------------------------------------------------
    // 解析
    // ------------------------------------------------------------------

    /**
     * 从效果参数里读取选择配置，没写的键沿用 {@code defaults}。
     */
    public static TargetSpec parse(Args args, TargetSpec defaults) {
        TargetKind kind = defaults.kind();
        String rawTarget = args.string("target", null);
        if (rawTarget != null && !rawTarget.isBlank()) {
            TargetKind parsed = TargetKind.parse(rawTarget);
            if (parsed == null) {
                warn(args, "target", rawTarget, "可选值: " + String.join(" / ", TargetKind.names()));
            } else {
                kind = parsed;
            }
        }

        double radius = args.has("radius") ? args.number("radius", defaults.radius) : defaults.radius;
        int limit = args.has("limit") ? args.integer("limit", defaults.limit) : defaults.limit;

        Set<String> types = args.has("types") ? types(args.list("types")) : defaults.types();

        Faction faction = defaults.faction();
        String rawFaction = args.string("faction", null);
        if (rawFaction != null && !rawFaction.isBlank()) {
            Faction parsed = Faction.parse(rawFaction);
            if (parsed == null) {
                warn(args, "faction", rawFaction, "可选值: " + String.join(" / ", Faction.names()));
            } else {
                faction = parsed;
            }
        }

        TargetOrder order = defaults.order();
        String rawOrder = args.string("sort", null);
        if (rawOrder != null && !rawOrder.isBlank()) {
            TargetOrder parsed = TargetOrder.parse(rawOrder);
            if (parsed == null) {
                warn(args, "sort", rawOrder, "可选值: " + String.join(" / ", TargetOrder.names()));
            } else {
                order = parsed;
            }
        }

        boolean lineOfSight = args.has("line-of-sight")
                ? args.bool("line-of-sight", defaults.lineOfSight)
                : defaults.lineOfSight();
        boolean includeSelf = args.has("include-self")
                ? args.bool("include-self", defaults.includeSelf)
                : defaults.includeSelf();

        return new TargetSpec(kind, radius, limit, types, faction, lineOfSight, includeSelf,
                order, defaults.selfFallback());
    }

    /** 把配置里的类型名统一成大写枚举名，去空、去重复。 */
    public static Set<String> types(Iterable<String> raw) {
        Set<String> result = new LinkedHashSet<>();
        for (String value : raw) {
            if (value == null) {
                continue;
            }
            String normalized = TargetTypes.normalize(value);
            if (!normalized.isEmpty()) {
                result.add(normalized);
            }
        }
        return result;
    }

    private static void warn(Args args, String key, String value, String hint) {
        String signature = args.context().enchant().id() + "/" + key + "/" + value.toLowerCase(Locale.ROOT);
        if (WARNED.add(signature)) {
            args.context().warn("参数 " + key + " 的值 '" + value + "' 无法识别，" + hint
                    + "；本次按默认值处理");
        }
    }

    /** 调试/诊断用的紧凑描述。 */
    public String describe() {
        StringBuilder text = new StringBuilder(kind.id());
        if (spatial()) {
            text.append(" r=").append(String.format(Locale.ROOT, "%.1f", radius));
            if (limit > 0) {
                text.append(" limit=").append(limit);
            }
            if (!types.isEmpty()) {
                text.append(" types=").append(String.join(",", types));
            }
            if (faction != Faction.ANY) {
                text.append(" faction=").append(faction.id());
            }
            if (lineOfSight) {
                text.append(" los");
            }
            if (includeSelf) {
                text.append(" self");
            }
            text.append(" order=").append(order.id());
        }
        return text.toString();
    }
}
