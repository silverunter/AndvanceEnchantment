package com.silverenchant.effect;

import com.silverenchant.diagnostics.Diagnostics;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Bounded, main-thread-only scheduler for pending enchantment continuations. */
public final class PendingEffects {
    public static final int MAX_DELAY_TICKS = 200;
    public static final int MAX_PENDING = 128;
    public static final int MAX_PER_PLAYER = 8;

    @FunctionalInterface
    public interface Scheduler {
        // Submit on the main thread; callback must not run before schedule returns.
        Runnable schedule(int delayTicks, Runnable callback);
    }

    private final Scheduler scheduler;
    private final Map<Long, Pending> pending = new HashMap<>();
    private final Map<UUID, Integer> counts = new HashMap<>();
    private long next;
    private Limits limits = Limits.DEFAULT;

    public record Limits(int maxDelayTicks, int maxPending, int maxPerPlayer) {
        public static final Limits DEFAULT = new Limits(MAX_DELAY_TICKS, MAX_PENDING, MAX_PER_PLAYER);

        public Limits {
            if (maxDelayTicks < 1 || maxDelayTicks > MAX_DELAY_TICKS || maxPending < 1 || maxPending > MAX_PENDING
                    || maxPerPlayer < 1 || maxPerPlayer > MAX_PER_PLAYER) throw new IllegalArgumentException("invalid pending effect limits");
        }
    }

    /** Update on the main thread; existing work is unaffected unless the caller cancels it. */
    public void configure(Limits limits) { this.limits = Objects.requireNonNull(limits); }

    private record Pending(UUID owner, String key, Runnable cancel) {}

    public PendingEffects(Scheduler scheduler) {
        this.scheduler = Objects.requireNonNull(scheduler);
    }

    public boolean submit(UUID owner, int ticks, Runnable callback) {
        return submitInternal(owner, null, ticks, callback);
    }

    /** Coalesce one pending occurrence of a named trigger per player. */
    public boolean submitUnique(UUID owner, String key, int ticks, Runnable callback) {
        Objects.requireNonNull(owner);
        Objects.requireNonNull(key);
        if (pending.values().stream().anyMatch(task -> owner.equals(task.owner()) && key.equals(task.key()))) return false;
        return submitInternal(owner, key, ticks, callback);
    }

    private boolean submitInternal(UUID owner, String key, int ticks, Runnable callback) {
        Objects.requireNonNull(owner);
        Objects.requireNonNull(callback);
        int count = counts.getOrDefault(owner, 0);
        if (ticks <= 0 || ticks > limits.maxDelayTicks() || count >= limits.maxPerPlayer()
                || pending.size() >= limits.maxPending()) return false;
        long id = next++;
        Runnable cancel = Objects.requireNonNull(scheduler.schedule(ticks, () -> {
            if (remove(id) != null) callback.run();
        }));
        pending.put(id, new Pending(owner, key, cancel));
        counts.put(owner, count + 1);
        Diagnostics.taskScheduled();
        return true;
    }

    private Pending remove(long id) {
        Pending task = pending.remove(id);
        if (task != null) {
            counts.computeIfPresent(task.owner(), (owner, count) -> count <= 1 ? null : count - 1);
            Diagnostics.taskFinished();
        }
        return task;
    }

    public void cancelOwner(UUID owner) {
        var ids = pending.entrySet().stream().filter(e -> e.getValue().owner().equals(owner))
                .map(Map.Entry::getKey).toList();
        for (long id : ids) {
            Pending task = remove(id);
            if (task != null) task.cancel().run();
        }
    }

    public void cancelKey(UUID owner, String key) {
        var ids = pending.entrySet().stream().filter(e -> owner.equals(e.getValue().owner()) && key.equals(e.getValue().key()))
                .map(Map.Entry::getKey).toList();
        for (long id : ids) {
            Pending task = remove(id);
            if (task != null) task.cancel().run();
        }
    }

    public void cancelAll() {
        var tasks = pending.values().toArray(Pending[]::new);
        pending.clear();
        counts.clear();
        for (Pending ignored : tasks) Diagnostics.taskFinished();
        for (Pending task : tasks) task.cancel().run();
    }

    public int size() { return pending.size(); }
}
