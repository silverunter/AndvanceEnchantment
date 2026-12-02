package com.silverenchant.diagnostics;

/**
 * 一项统计的快照（不可变），供命令展示。
 *
 * @param id       统计项标识（效果 id / 附魔 id / 触发器 id / 条件 id）
 * @param calls    调用次数
 * @param nanos    累计耗时（纳秒），纯计数项为 0
 * @param maxNanos 单次峰值（纳秒）
 * @param errors   异常次数
 */
public record DiagRow(String id, long calls, long nanos, long maxNanos, long errors) {

    public double avgMicros() {
        return calls == 0 ? 0 : nanos / 1000.0 / calls;
    }

    public double totalMillis() {
        return nanos / 1_000_000.0;
    }

    public double maxMicros() {
        return maxNanos / 1000.0;
    }
}
