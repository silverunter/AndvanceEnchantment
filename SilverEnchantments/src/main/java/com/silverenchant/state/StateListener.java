package com.silverenchant.state;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

/**
 * 状态的生命周期钩子：所有「这个玩家/实体已经不在了」的时刻都把相关条目清掉。
 *
 * <p>只用 MONITOR + 不忽略取消：这些清理不改变事件结果，只是收尾；
 * 即使事件被其他插件取消，状态也不该留到下一次。</p>
 *
 * <p>重载由 {@link StateService#reload()} 处理，重启由 {@link StateService#stop()} 处理；
 * 二者都不落盘，这是 R4 的默认策略。</p>
 */
public final class StateListener implements Listener {

    private final StateService states;

    public StateListener(StateService states) {
        this.states = states;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        states.clearPlayer(id);
        states.clearTarget(id);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        UUID id = event.getEntity().getUniqueId();
        states.clearPlayer(id);
        states.clearTarget(id);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        states.clearPlayerForWorldChange(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent event) {
        states.clearTarget(event.getEntity().getUniqueId());
    }
}
