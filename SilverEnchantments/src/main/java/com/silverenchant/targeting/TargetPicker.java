package com.silverenchant.targeting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 纯函数的目标筛选与排序：输入一批候选，输出确定的顺序。
 *
 * <p>刻意不碰 Bukkit，这样「半径边界、数量上限、阵营隔离、排序稳定性」都能离线回归。
 * 排序的每一级都以实体 ID 收尾，所以同样的候选集合无论以什么顺序喂进来，结果都一样。</p>
 */
public final class TargetPicker {

    private TargetPicker() {
    }

    /**
     * 过滤 + 排序 + 截断。
     *
     * @return 不可变列表；没有符合条件的目标时返回空列表（调用方直接跳过即可）
     */
    public static List<TargetCandidate> select(List<TargetCandidate> pool, TargetSpec spec) {
        if (pool == null || pool.isEmpty()) {
            return List.of();
        }
        List<TargetCandidate> kept = new ArrayList<>(Math.min(pool.size(), TargetSpec.MAX_POOL));
        for (TargetCandidate candidate : pool) {
            if (kept.size() >= TargetSpec.MAX_POOL) {
                break;
            }
            if (accept(candidate, spec)) {
                kept.add(candidate);
            }
        }
        kept.sort(comparator(spec.order()));
        int cap = spec.limit() > 0 ? spec.limit() : TargetSpec.MAX_POOL;
        if (kept.size() > cap) {
            return List.copyOf(kept.subList(0, cap));
        }
        return List.copyOf(kept);
    }

    private static boolean accept(TargetCandidate candidate, TargetSpec spec) {
        // 死亡 / 已移除 / 旁观者永远不是合法目标：目标在效果执行前消失时安全跳过
        if (!candidate.alive() || candidate.spectator()) {
            return false;
        }
        if (candidate.self() && !spec.includeSelf()) {
            return false;
        }
        if (candidate.distance() > spec.radius()) {
            return false;
        }
        if (!spec.types().isEmpty() && !spec.types().contains(candidate.type())) {
            return false;
        }
        if (spec.lineOfSight() && !candidate.visible()) {
            return false;
        }
        return switch (spec.faction()) {
            case ANY -> true;
            case ALLY -> candidate.ally();
            case ENEMY -> !candidate.ally();
        };
    }

    static Comparator<TargetCandidate> comparator(TargetOrder order) {
        return switch (order) {
            case NEAREST -> Comparator.comparingDouble(TargetCandidate::distance)
                    .thenComparingLong(TargetCandidate::id);
            case FARTHEST -> Comparator.comparingDouble(TargetCandidate::distance).reversed()
                    .thenComparingLong(TargetCandidate::id);
            case HEALTH -> Comparator.comparingDouble(TargetCandidate::health)
                    .thenComparingDouble(TargetCandidate::distance)
                    .thenComparingLong(TargetCandidate::id);
            case HEALTH_DESC -> Comparator.comparingDouble(TargetCandidate::health).reversed()
                    .thenComparingDouble(TargetCandidate::distance)
                    .thenComparingLong(TargetCandidate::id);
        };
    }
}
