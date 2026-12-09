package com.silverenchant.effect;

import com.silverenchant.effect.impl.AbsorbEffect;
import com.silverenchant.effect.impl.DamageAddEffect;
import com.silverenchant.effect.impl.DamageEffect;
import com.silverenchant.effect.impl.DamageMultiplierEffect;
import com.silverenchant.effect.impl.DamageReductionEffect;
import com.silverenchant.effect.impl.DropMultiplierEffect;
import com.silverenchant.effect.impl.DurabilityEffect;
import com.silverenchant.effect.impl.ExplosionEffect;
import com.silverenchant.effect.impl.HealEffect;
import com.silverenchant.effect.impl.IgniteEffect;
import com.silverenchant.effect.impl.KnockbackEffect;
import com.silverenchant.effect.impl.LifeStealEffect;
import com.silverenchant.effect.impl.LightningEffect;
import com.silverenchant.effect.impl.ParticleEffect;
import com.silverenchant.effect.impl.PotionEffectAction;
import com.silverenchant.effect.impl.SoundEffect;
import com.silverenchant.effect.impl.StateAddEffect;
import com.silverenchant.effect.impl.StateClearEffect;
import com.silverenchant.effect.impl.StateSetEffect;
import com.silverenchant.effect.impl.XpEffect;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class EffectRegistry {

    private static final Map<String, EnchantEffect> EFFECTS = new LinkedHashMap<>();
    private static boolean initialized;

    private EffectRegistry() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        register(new DamageMultiplierEffect());
        register(new DamageAddEffect());
        register(new DamageEffect());
        register(new DamageReductionEffect());
        register(new AbsorbEffect());
        register(new PotionEffectAction());
        register(new IgniteEffect());
        register(new LightningEffect());
        register(new ExplosionEffect());
        register(new LifeStealEffect());
        register(new HealEffect());
        register(new com.silverenchant.effect.impl.SetLocalEffect());
        register(new XpEffect());
        register(new DropMultiplierEffect());
        register(new KnockbackEffect());
        register(new DurabilityEffect());
        register(new SoundEffect());
        register(new ParticleEffect());
        register(new StateAddEffect());
        register(new StateSetEffect());
        register(new StateClearEffect());
        register(new com.silverenchant.effect.impl.RepairItemEffect());
        register(new com.silverenchant.effect.impl.CleanseSelfEffect());
        register(new com.silverenchant.effect.impl.RemovePotionEffect());
        register(new com.silverenchant.effect.impl.RewindDamageEffect());
        register(new com.silverenchant.effect.impl.HarvestBonusEffect());
        register(new com.silverenchant.effect.impl.HarvestGatherEffect());
        register(new com.silverenchant.effect.impl.MendEfficiencyEffect());
        register(new com.silverenchant.effect.impl.FoodBonusEffect());
        register(new com.silverenchant.effect.impl.ExtinguishSelfEffect());
        register(new com.silverenchant.effect.impl.ShotVelocityEffect());
        register(new com.silverenchant.effect.impl.RecoilStepEffect());
        register(new com.silverenchant.effect.impl.NaturalHealBonusEffect());
        register(new com.silverenchant.effect.impl.SprintExhaustionEffect());
        register(new com.silverenchant.effect.impl.WarmSelfEffect());
        register(new com.silverenchant.effect.impl.ShieldDisableReduceEffect());
    }

    public static void register(EnchantEffect effect) {
        EFFECTS.put(effect.id().toLowerCase(Locale.ROOT), effect);
    }

    public static EnchantEffect get(String id) {
        init();
        if (id == null) return null;
        String key = id.toLowerCase(Locale.ROOT);
        EnchantEffect builtin = EFFECTS.get(key);
        return builtin != null ? builtin : com.silverenchant.api.OwnedExtensions.effect(key);
    }

    public static Set<String> ids() {
        init();
        var ids = new java.util.HashSet<>(EFFECTS.keySet());
        ids.addAll(com.silverenchant.api.OwnedExtensions.effectIds());
        return Set.copyOf(ids);
    }
}
