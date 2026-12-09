package com.silverenchant.api;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/** Main-thread, session-local restrictions for the actor that owns the enchantment. */
public final class MatchRules {
    private final Map<UUID, Binding> bindings = new HashMap<>();
    private final Map<MatchIdentity, Partition> partitions = new HashMap<>();
    private final Consumer<UUID> cancelPending;
    private final Consumer<UUID> clearPartition;

    public MatchRules(Consumer<UUID> cancelPending) {
        this(cancelPending, id -> {});
    }

    public MatchRules(Consumer<UUID> cancelPending, Consumer<UUID> clearPartition) {
        this.cancelPending = Objects.requireNonNull(cancelPending);
        this.clearPartition = Objects.requireNonNull(clearPartition);
    }

    private record MatchIdentity(Plugin owner, UUID matchId) {}

    private static final class Partition {
        final UUID id = UUID.randomUUID();
        int members;
    }

    /** Internal storage namespace; reused only while this owner's match is still bound. */
    public UUID statePartition(UUID player) {
        Binding binding = bindings.get(player);
        return binding == null ? null : binding.partition.id;
    }

    public interface Scope extends AutoCloseable {
        UUID matchId();
        @Override void close();
    }

    public Scope bind(Plugin owner, UUID player, UUID match, Set<String> disabled) {
        mainThread();
        Objects.requireNonNull(player);
        if (bindings.containsKey(player)) {
            throw new IllegalStateException("Player already has a live enchantment match scope");
        }
        MatchIdentity identity = new MatchIdentity(Objects.requireNonNull(owner), Objects.requireNonNull(match));
        Set<String> blocked = Set.copyOf(disabled);
        cancelPending.accept(player);
        Partition partition = partitions.computeIfAbsent(identity, ignored -> new Partition());
        Binding next = new Binding(identity, player, partition, blocked);
        partition.members++;
        bindings.put(player, next);
        return next;
    }

    public boolean allows(UUID player, String id) {
        Binding binding = bindings.get(player);
        return binding == null || !binding.disabled.contains(id);
    }

    public void release(UUID player) {
        mainThread();
        Binding binding = bindings.get(player);
        if (binding != null) binding.close();
    }

    public void releaseOwner(Plugin owner) {
        mainThread();
        for (Binding binding : List.copyOf(bindings.values())) {
            if (binding.identity.owner() == owner) binding.close();
        }
    }

    public void clear() {
        mainThread();
        for (Binding binding : List.copyOf(bindings.values())) binding.close();
    }

    private static void mainThread() {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Match rules require the server thread");
    }

    private final class Binding implements Scope {
        private final MatchIdentity identity;
        private final UUID player;
        private final Partition partition;
        private final Set<String> disabled;

        private Binding(MatchIdentity identity, UUID player, Partition partition, Set<String> disabled) {
            this.identity = identity;
            this.player = player;
            this.partition = partition;
            this.disabled = disabled;
        }

        @Override public UUID matchId() { return identity.matchId(); }

        @Override public void close() {
            mainThread();
            if (!bindings.remove(player, this)) return;
            if (--partition.members == 0) {
                partitions.remove(identity, partition);
                clearPartition.accept(partition.id);
            }
            cancelPending.accept(player);
        }
    }
}
