package com.silverenchant.listener;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Main-thread combat timing, independent of Bukkit and equipment. Only pass hits that the
 * caller has confirmed are eligible and settled. Input ticks are non-negative and monotonic.
 */
final class CombatWindow {
    enum Hit { ENTER, REFRESH, FULL }

    private record Session(UUID world, long deadline) {}
    record Exit(UUID player, UUID world) {}

    private final int capacity;
    private final long idleTicks;
    // Insertion order is deadline order: every refresh removes and re-appends the entry.
    private final LinkedHashMap<UUID, Session> active = new LinkedHashMap<>();
    private long lastTick;

    CombatWindow(int capacity, long idleTicks) {
        if (capacity < 1 || idleTicks < 1) throw new IllegalArgumentException("Invalid combat limits");
        this.capacity = capacity;
        this.idleTicks = idleTicks;
    }

    Hit hit(UUID player, UUID world, long tick) {
        Objects.requireNonNull(player);
        Objects.requireNonNull(world);
        observe(tick);
        long deadline = tick + idleTicks;
        Session previous = active.remove(player);
        if (previous == null && active.size() == capacity) return Hit.FULL;
        active.put(player, new Session(world, deadline));
        return previous != null && previous.deadline() > tick && previous.world().equals(world)
                ? Hit.REFRESH : Hit.ENTER;
    }

    List<Exit> drainExpired(long tick, int limit) {
        if (limit < 0) throw new IllegalArgumentException("Negative exit budget");
        observe(tick);
        List<Exit> exits = new ArrayList<>();
        var it = active.entrySet().iterator();
        while (exits.size() < limit && it.hasNext()) {
            var entry = it.next();
            if (entry.getValue().deadline() > tick) break;
            exits.add(new Exit(entry.getKey(), entry.getValue().world()));
            it.remove();
        }
        return exits;
    }

    boolean tracks(UUID player) { return active.containsKey(player); }
    boolean isEmpty() { return active.isEmpty(); }

    void forget(UUID player) {
        active.remove(player);
    }

    void clear() {
        active.clear();
        lastTick = 0;
    }

    private void observe(long tick) {
        if (tick < lastTick || tick > Long.MAX_VALUE - idleTicks)
            throw new IllegalArgumentException("Invalid combat tick");
        lastTick = tick;
    }
}
