package dev.theosis.corecraft.systems;

import java.util.Locale;

/**
 * Pure rules for Core Craft weapon secondary attacks, activated by holding Right-Click (no sneak required)
 * and releasing after the charge threshold. Registry-free so {@code selfTest} can verify it.
 */
public final class WeaponRules {
    public static final int USE_DURATION = 72000;
    public static final int CHARGE_THRESHOLD_TICKS = 10;
    public static final int COOLDOWN_TICKS = 40;

    public enum Archetype { SWEEP, LUNGE, HEAVY }

    private WeaponRules() {}

    public static Archetype archetype(String name) {
        if (name == null) {
            return null;
        }
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "sweep" -> Archetype.SWEEP;
            case "lunge" -> Archetype.LUNGE;
            case "heavy" -> Archetype.HEAVY;
            default -> null;
        };
    }

    /** Classifies by item path when the catalog has no explicit archetype. */
    public static Archetype classify(String path) {
        if (path == null) {
            return null;
        }
        String p = path.toLowerCase(Locale.ROOT);
        if (p.endsWith("_unusable") || p.contains("slingshot") || p.endsWith("_bow") || p.contains("watering_can")) {
            return null;
        }
        if (p.contains("javelin") || p.contains("spear")) {
            return Archetype.LUNGE;
        }
        if (p.contains("battle_axe") || p.contains("hammer") || p.contains("stormbreaker")
            || p.contains("fire_sword") || p.contains("ice_sword") || p.contains("staff")) {
            return Archetype.HEAVY;
        }
        if (p.contains("scythe") || p.contains("greatsword")) {
            return Archetype.SWEEP;
        }
        return null;
    }

    /** Returns whether a catalog item is recognized by the Core Craft weapon rules. */
    public static boolean isWeapon(dev.theosis.corecraft.data.ContentCatalog.Entry entry) {
        return entry != null && (archetype(entry.weapon()) != null || classify(entry.id()) != null);
    }

    /** Ticks the item was held, from vanilla use-duration accounting. */
    public static int heldTicks(int useDuration, int remainingUseTicks) {
        return Math.max(0, useDuration - remainingUseTicks);
    }

    public static boolean charged(int heldTicks) {
        return heldTicks >= CHARGE_THRESHOLD_TICKS;
    }

    /** Secondary attack damage for an archetype given the weapon's base attack damage. */
    public static float secondaryDamage(Archetype archetype, double baseAttackDamage) {
        double base = baseAttackDamage > 0 ? baseAttackDamage + 1.0D : 4.0D;
        return switch (archetype) {
            case SWEEP -> (float) (base * 0.8D);
            case LUNGE -> (float) (base * 1.0D);
            case HEAVY -> (float) (base * 1.5D);
        };
    }

    public static double radius(Archetype archetype) {
        return switch (archetype) {
            case SWEEP -> 3.0D;
            case LUNGE -> 1.5D;
            case HEAVY -> 4.0D;
        };
    }

    /** Recruitment trigger rule: sneak + attack on an Advanced Villager while holding an eligible weapon. */
    public static boolean shouldRecruitOnAttack(boolean sneaking, boolean targetIsAdvancedVillager, boolean eligibleWeapon) {
        return sneaking && targetIsAdvancedVillager && eligibleWeapon;
    }
}
