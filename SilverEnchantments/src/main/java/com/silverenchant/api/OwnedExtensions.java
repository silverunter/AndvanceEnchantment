package com.silverenchant.api;

import com.silverenchant.condition.ConditionRegistry;
import com.silverenchant.condition.EnchantCondition;
import com.silverenchant.effect.EffectRegistry;
import com.silverenchant.effect.EnchantEffect;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

/** Owner-bound optional extensions; mutations run on the server thread. */
public final class OwnedExtensions {
    private static final Map<String, Entry<EnchantEffect>> EFFECTS = new ConcurrentHashMap<>();
    private static final Map<String, Entry<EnchantCondition>> CONDITIONS = new ConcurrentHashMap<>();
    private static final Map<String, Entry<Boolean>> TRIGGERS = new ConcurrentHashMap<>();
    private static volatile long revision;
    private static final class Entry<T> {
        private final Plugin owner;
        private final T value;
        private final Object token = new Object();
        Entry(Plugin owner, T value) { this.owner = owner; this.value = value; }
        Plugin owner() { return owner; }
        T value() { return value; }
    }

    public interface Registration extends AutoCloseable {
        @Override void close();
    }

    public interface TriggerRegistration extends Registration {
        String id();
        boolean fire(org.bukkit.entity.Player player);
    }

    private OwnedExtensions() {}

    static TriggerRegistration addTrigger(Plugin owner, String requested) {
        String id = key(owner, requested);
        var entry = new Entry<>(owner, Boolean.TRUE);
        if (TRIGGERS.putIfAbsent(id, entry) != null) throw new IllegalArgumentException("ID already registered: " + id);
        revision++;
        Object token = entry.token;
        return new TriggerRegistration() {
            @Override public String id() { return id; }
            @Override public boolean fire(org.bukkit.entity.Player player) {
                mainThread();
                var host = com.silverenchant.SilverEnchantments.get();
                var dispatcher = host == null ? null : host.triggerListener();
                return dispatcher != null && host.isEnabled() && dispatcher.emitOwned(id, token, player);
            }
            @Override public void close() {
                mainThread();
                var current = TRIGGERS.get(id);
                if (current != null && current.token == token && TRIGGERS.remove(id, current)) revision++;
            }
        };
    }

    public static boolean hasTrigger(String id) {
        return live(TRIGGERS.get(id)) != null;
    }

    public static boolean isCurrentTrigger(String id, Object token) {
        if (id == null || token == null) return false;
        var current = TRIGGERS.get(id);
        return live(current) != null && current.token == token;
    }

    static Registration addEffect(Plugin owner, EnchantEffect effect) {
        String id = key(owner, Objects.requireNonNull(effect).id());
        if (EffectRegistry.get(id) != null) throw new IllegalArgumentException("Effect already registered: " + id);
        return add(EFFECTS, id, owner, effect);
    }

    static Registration addCondition(Plugin owner, EnchantCondition condition) {
        String id = key(owner, Objects.requireNonNull(condition).id());
        if (ConditionRegistry.get(id) != null) throw new IllegalArgumentException("Condition already registered: " + id);
        return add(CONDITIONS, id, owner, condition);
    }

    private static String key(Plugin owner, String id) {
        mainThread();
        if (owner == null || !owner.isEnabled()) throw new IllegalArgumentException("Enabled extension owner required");
        String namespace = new NamespacedKey(owner, "extension").getNamespace();
        if (id == null || !id.startsWith(namespace + ":") || id.length() > 96
                || !id.substring(namespace.length() + 1).matches("[a-z0-9_/-]{1,64}")) {
            throw new IllegalArgumentException("Use an ID in your plugin namespace: " + namespace + ":name");
        }
        return id;
    }

    private static <T> Registration add(Map<String, Entry<T>> map, String id, Plugin owner, T value) {
        var entry = new Entry<>(owner, value);
        if (map.putIfAbsent(id, entry) != null) throw new IllegalArgumentException("ID already registered: " + id);
        revision++;
        // Keep just an opaque identity, not a strong reference to the addon or its handler.
        Object token = entry.token;
        return () -> {
            mainThread();
            Entry<T> current = map.get(id);
            if (current != null && current.token == token && map.remove(id, current)) revision++;
        };
    }

    public static EnchantEffect effect(String id) { return live(EFFECTS.get(id)); }
    public static EnchantCondition condition(String id) { return live(CONDITIONS.get(id)); }
    public static Set<String> effectIds() { return Set.copyOf(EFFECTS.keySet()); }
    public static Set<String> conditionIds() { return Set.copyOf(CONDITIONS.keySet()); }
    public static long revision() { return revision; }

    /** A syntactically valid optional extension reference may survive startup before its owner enables. */
    public static boolean isReference(String value) {
        return value != null && value.length() <= 96 && value.matches("[a-z0-9_.-]+:[a-z0-9_/-]{1,64}");
    }

    private static <T> T live(Entry<T> entry) {
        return entry != null && entry.owner().isEnabled() ? entry.value() : null;
    }

    public static void releaseOwner(Plugin owner) {
        mainThread();
        boolean removedEffects = EFFECTS.values().removeIf(entry -> entry.owner() == owner);
        boolean removedConditions = CONDITIONS.values().removeIf(entry -> entry.owner() == owner);
        boolean removedTriggers = TRIGGERS.values().removeIf(entry -> entry.owner() == owner);
        if (removedEffects || removedConditions || removedTriggers) revision++;
    }

    public static void clear() {
        mainThread();
        EFFECTS.clear();
        CONDITIONS.clear();
        TRIGGERS.clear();
        revision++;
    }

    private static void mainThread() {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Extension changes require the server thread");
    }
}
