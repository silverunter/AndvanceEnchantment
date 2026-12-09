package com.silverenchant.enchant;

import java.util.List;

/** Optional, per-definition resonance; equipment is evaluated afresh for every event. */
public record ResonanceConfig(boolean enabled, List<Requirement> requirements, EffectConfig effect) {
    public ResonanceConfig { requirements = List.copyOf(requirements); }
    public record Requirement(String id, int level) {}
}
