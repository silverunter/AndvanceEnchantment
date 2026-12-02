package com.silverenchant.diagnostics;

import java.util.List;

/**
 * 一次诊断快照。所有列表都已按"累计耗时 → 次数"降序排好并截断到 top。
 *
 * @param enabled          快照生成时诊断是否开启
 * @param seed             当前随机种子，0 表示随机
 * @param uptimeMillis     自上次 reset（或启动）以来的毫秒数
 * @param events           事件入口次数
 * @param chainBlocked     被祖先路径拦下的成环次数
 * @param budgetExhausted  触发链预算耗尽次数
 * @param pendingTasks     当前在途延迟任务数
 * @param conditionFailures 被条件拦下的总次数
 * @param effects          效果统计
 * @param enchants         附魔触发统计
 * @param triggers         触发器派发统计
 * @param conditions       条件拦下统计
 */
public record DiagSnapshot(boolean enabled, long seed, long uptimeMillis, long events,
                           long chainBlocked, long budgetExhausted, int pendingTasks,
                           long conditionFailures,
                           List<DiagRow> effects, List<DiagRow> enchants,
                           List<DiagRow> triggers, List<DiagRow> conditions) {

    public boolean empty() {
        return events == 0L && effects.isEmpty() && enchants.isEmpty() && triggers.isEmpty();
    }
}
