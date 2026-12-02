package com.silverenchant.targeting;

/**
 * 一个候选目标在「选择阶段」需要的全部信息。
 *
 * <p>刻意做成不依赖 Bukkit 的纯数据：{@link TargetPicker} 的全部逻辑都能离线回归，
 * 只有 {@link TargetResolver} 才负责把实体翻译成候选。</p>
 *
 * @param id       实体 ID（同一世界内唯一，用来做排序兜底与回查）
 * @param type     实体类型名（大写，例如 {@code ZOMBIE}）
 * @param distance 与锚点的距离
 * @param health   当前血量
 * @param ally     与玩家同队
 * @param self     就是玩家自己
 * @param alive    仍然存活（未死亡、未被移除）
 * @param spectator 旁观者模式
 * @param visible  玩家能直接看到（视线未被方块遮挡）
 */
public record TargetCandidate(long id, String type, double distance, double health,
                              boolean ally, boolean self, boolean alive, boolean spectator,
                              boolean visible) {

    public TargetCandidate {
        type = type == null ? "" : type;
    }

    /** 测试与解析用：全部条件都通过的最小候选。 */
    public static TargetCandidate of(long id, String type, double distance) {
        return new TargetCandidate(id, type, distance, 20.0, false, false, true, false, true);
    }
}
