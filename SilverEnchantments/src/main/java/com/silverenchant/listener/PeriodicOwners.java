package com.silverenchant.listener;

import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.function.Consumer;

/** Main-thread round robin. Excess work is deferred, never caught up in a burst. */
final class PeriodicOwners {
    static final int INTERVAL = 20;
    static final int PER_TICK = 8;
    private final LinkedHashMap<UUID, Long> due = new LinkedHashMap<>();
    private long tick;

    void add(UUID owner) { due.putIfAbsent(owner, tick + INTERVAL); }
    void remove(UUID owner) { due.remove(owner); }

    void pulse(Consumer<UUID> run) {
        tick++;
        for (int i = 0; i < PER_TICK && !due.isEmpty(); i++) {
            var head = due.firstEntry();
            if (head.getValue() > tick) return;
            var id = head.getKey();
            due.remove(id);
            add(id);
            run.accept(id);
        }
    }
}