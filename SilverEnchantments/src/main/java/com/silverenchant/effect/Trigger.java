package com.silverenchant.effect;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public enum Trigger {

    /** 玩家近战攻击命中。 */
    MELEE_ATTACK("melee_attack"),
    /** 玩家射出的弹射物命中。 */
    PROJECTILE_HIT("projectile_hit"),
    /** 玩家受到伤害（扫描护甲与副手）。 */
    TAKE_DAMAGE("take_damage"),
    FALL_DAMAGE("fall_damage"),
    FISH_CATCH("fish_catch"),
    BLOCK_HARVEST("block_harvest"),
    GLIDE_START("glide_start"),
    GLIDE_END("glide_end"),
    MEND("mend"),
    FOOD_RESTORE("food_restore"),
    CONSUME("consume"),
    RIPTIDE("riptide"),
    BOW_RELEASE("bow_release"),
    SHEAR("shear"),
    SWAP_SHIELD_IN("swap_shield_in"),
    TOTEM_REVIVE("totem_revive"),
    WITHER_DAMAGE("wither_damage"),
    WORLD_ENTRY("world_entry"),
    SWIM_START("swim_start"),
    BLOCK_PLACE("block_place"),
    NATURAL_HEAL("natural_heal"),
    SPRINT_EXHAUST("sprint_exhaust"),
    WATER_FILL("water_fill"),
    BERRY_PICK("berry_pick"),
    FREEZE_DAMAGE("freeze_damage"),
    SHIELD_DISABLE("shield_disable"),
    PEARL_ARRIVAL("pearl_arrival"),
    BED_REST("bed_rest"),
    SHIELD_BREAK("shield_break"),
    SONIC_DAMAGE("sonic_damage"),
    EXPLOSION_DAMAGE("explosion_damage"),
    DROWNING_DAMAGE("drowning_damage"),
    FIRE_DAMAGE("fire_damage"),
    POISON_DAMAGE("poison_damage"),
    /** 玩家击杀生物。 */
    KILL_ENTITY("kill_entity"),
    /** 玩家破坏方块。 */
    BLOCK_BREAK("block_break"),
    /** 玩家手持物品消耗耐久。 */
    ITEM_DAMAGE("item_damage"), LOW_HEALTH("low_health"), PERIODIC("periodic"), SHIELD_BLOCK("shield_block"), SWAP_HAND("swap_hand"), LANDING("landing"), COMBAT_ENTER("combat_enter"), COMBAT_EXIT("combat_exit");

    private final String id;

    Trigger(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public boolean hasNoNativeEvent() {
        return this == LOW_HEALTH || this == PERIODIC || this == SHIELD_BLOCK || this == SWAP_HAND || this == LANDING || this == COMBAT_ENTER || this == COMBAT_EXIT;
    }

    public static Trigger parse(String raw) {
        if (raw == null) {
            return null;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        for (Trigger trigger : values()) {
            if (trigger.id.equals(key) || trigger.name().toLowerCase(Locale.ROOT).equals(key)) {
                return trigger;
            }
        }
        return null;
    }

    public static Set<Trigger> parseAll(List<String> raw) {
        Set<Trigger> triggers = EnumSet.noneOf(Trigger.class);
        if (raw == null) {
            return triggers;
        }
        for (String entry : raw) {
            Trigger trigger = parse(entry);
            if (trigger != null) {
                triggers.add(trigger);
            }
        }
        return triggers;
    }
}
