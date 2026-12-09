package com.silverenchant.enchant;

import com.silverenchant.effect.Trigger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 一份不可变的附魔快照。
 *
 * <p>加载时先在旁路把新快照完整构建出来，校验通过后整体替换引用，
 * 任何时刻读者拿到的都是一份自洽的数据，不存在「清空后逐个填充」的中间态。</p>
 */
public record EnchantSnapshot(Map<String, EnchantDefinition> byId, Map<String, String> aliases,
                              Map<Trigger, List<EnchantDefinition>> resonanceIndex) {

    public EnchantSnapshot(Map<String, EnchantDefinition> byId, Map<String, String> aliases) {
        this(byId, aliases, Map.of());
    }

    private static final EnchantSnapshot EMPTY = new EnchantSnapshot(Map.of(), Map.of());

    public EnchantSnapshot {
        // 保留插入顺序：GUI 列表按配置文件的加载顺序展示，Map.copyOf 会打乱它
        byId = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(byId));
        aliases = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(aliases));
        var index = new EnumMap<Trigger, List<EnchantDefinition>>(Trigger.class);
        for (var definition : byId.values()) {
            var resonance = definition.resonance();
            if (!definition.enabled() || resonance == null || !resonance.enabled() || resonance.effect() == null
                    || resonance.requirements().size() != 2) continue;
            for (var trigger : resonance.effect().triggers()) {
                index.computeIfAbsent(trigger, ignored -> new ArrayList<>()).add(definition);
            }
        }
        index.replaceAll((trigger, definitions) -> List.copyOf(definitions));
        resonanceIndex = Map.copyOf(index);
    }

    public static EnchantSnapshot empty() {
        return EMPTY;
    }

    public EnchantDefinition get(String id) {
        if (id == null) {
            return null;
        }
        // 物品里存的就是规范 ID（小写），先直接命中，避免每次事件都 toLowerCase 造一个临时串
        EnchantDefinition definition = byId.get(id);
        if (definition != null) {
            return definition;
        }
        String key = id.toLowerCase(Locale.ROOT);
        definition = byId.get(key);
        if (definition != null) {
            return definition;
        }
        String canonical = aliases.get(key);
        return canonical == null ? null : byId.get(canonical);
    }

    public String canonicalId(String id) {
        EnchantDefinition definition = get(id);
        return definition == null ? (id == null ? null : id.toLowerCase(Locale.ROOT)) : definition.id();
    }

    public List<EnchantDefinition> resonances(Trigger trigger) {
        return resonanceIndex.getOrDefault(trigger, List.of());
    }

    public Collection<EnchantDefinition> all() {
        return byId.values();
    }

    public int size() {
        return byId.size();
    }
}
