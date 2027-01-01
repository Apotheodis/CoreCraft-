package dev.theosis.corecraft.systems;

import java.util.Collection;
import java.util.Locale;

/**
 * Pure, registry-free rules for villager soldier recruitment, armor upgrades, and goat horn rallying.
 * Kept free of Minecraft classes that need bootstrapping so the Gradle {@code selfTest} can verify them.
 */
public final class SoldierRules {
    public static final int RALLY_RADIUS_DEFAULT = 32;
    public static final int RALLY_RADIUS_MIN = 8;
    public static final int RALLY_RADIUS_MAX = 96;
    /** Ticks a rallied soldier keeps following the rallying player before returning to guard duty. */
    public static final int RALLY_FOLLOW_TICKS = 20 * 30;

    private SoldierRules() {}

    public static int clampRallyRadius(int radius) {
        return Math.max(RALLY_RADIUS_MIN, Math.min(RALLY_RADIUS_MAX, radius));
    }

    /**
     * Clamps the configured guard/patrol restriction radius to the supported 2–64 block range.
     * This setting is intentionally independent of the reserved natural-spawn weight multiplier.
     */
    public static int patrolRadius(int configuredRadius) {
        return Math.max(2, Math.min(64, configuredRadius));
    }

    /**
     * Weapon eligibility for recruiting an Advanced Villager into a soldier.
     *
     * @param itemId          registry id, e.g. {@code minecraft:iron_sword}
     * @param taggedWeapon    item is in {@code #corecraft:soldier_weapons}
     * @param legendaryTagged item is in {@code #corecraft:legendary_weapons}
     * @param legendaryData   item carries the {@code corecraft_legendary} custom data flag
     * @param legendaryIds    configured legendary item ids
     * @param extraWeaponIds  configured extra eligible weapon ids
     */
    public static boolean isEligibleWeapon(String itemId, boolean taggedWeapon, boolean legendaryTagged,
                                           boolean legendaryData, Collection<String> legendaryIds,
                                           Collection<String> extraWeaponIds) {
        if (itemId == null || itemId.isEmpty() || itemId.equals("minecraft:air")) {
            return false;
        }
        String id = itemId.toLowerCase(Locale.ROOT);
        if (legendaryTagged || legendaryData || containsId(legendaryIds, id)) {
            return false;
        }
        if (taggedWeapon || containsId(extraWeaponIds, id)) {
            return true;
        }
        return isBuiltinWeapon(id);
    }

    /** Vanilla and naming-convention weapons: bows, crossbows, swords, axes (not pickaxes), tridents, spears, slingshots. */
    public static boolean isBuiltinWeapon(String id) {
        String path = id;
        int colon = id.indexOf(':');
        if (colon >= 0) {
            path = id.substring(colon + 1);
        }
        if (path.contains("pickaxe")) {
            return false;
        }
        if (path.equals("bow") || path.equals("crossbow") || path.equals("trident")) {
            return true;
        }
        return path.endsWith("_sword") || path.equals("sword")
            || path.endsWith("_axe") || path.equals("axe") || path.endsWith("battleaxe") || path.endsWith("battle_axe")
            || path.endsWith("_spear") || path.equals("spear")
            || path.endsWith("_slingshot") || path.equals("slingshot")
            || path.endsWith("_bow");
    }

    private static boolean containsId(Collection<String> ids, String id) {
        if (ids == null) {
            return false;
        }
        for (String s : ids) {
            if (s != null && s.trim().toLowerCase(Locale.ROOT).equals(id)) {
                return true;
            }
        }
        return false;
    }

    /** Source-mapped Bedrock archer equipment: vanilla bow and Core Craft slingshots. */
    public static boolean isRangedWeaponId(String itemId) {
        if (itemId == null || itemId.isEmpty()) return false;
        String path = itemId.toLowerCase(Locale.ROOT);
        int colon = path.indexOf(':');
        if (colon >= 0) path = path.substring(colon + 1);
        return path.equals("bow") || path.endsWith("_bow") || isSlingshotId(path);
    }

    /**
     * Maps an exact Bedrock item identifier to the Java namespace used by this port.
     * The Core Craft pack uses namespace "cc", while registered Java items use "corecraft".
     */
    public static String javaItemIdForBedrockItem(String itemId) {
        if (itemId == null || itemId.isBlank()) return null;
        String normalized = itemId.toLowerCase(Locale.ROOT);
        int colon = normalized.indexOf(':');
        if (colon < 0) return "minecraft:" + normalized;
        String namespace = normalized.substring(0, colon);
        String path = normalized.substring(colon + 1);
        if (namespace.equals("cc")) return "corecraft:" + path;
        return normalized;
    }

    /** Identifies Bedrock's spear-specific swordsman branch independently from ordinary melee soldiers. */
    public static boolean isSpearWeaponId(String itemId) {
        if (itemId == null || itemId.isEmpty()) return false;
        String path = itemId.toLowerCase(Locale.ROOT);
        int colon = path.indexOf(':');
        if (colon >= 0) path = path.substring(colon + 1);
        return path.equals("spear") || path.endsWith("_spear");
    }

    /** Maps an equipped source weapon to the Bedrock component-group branch used for shareables. */
    public static String equipmentRoleForWeapon(String itemId) {
        if (itemId == null || itemId.isBlank() || itemId.equalsIgnoreCase("minecraft:air")) {
            return "no_weapon";
        }
        if (isRangedWeaponId(itemId)) {
            return "archer";
        }
        if (isSpearWeaponId(itemId)) {
            return "swordsman_spear";
        }
        return isBuiltinWeapon(itemId) ? "swordsman" : "no_weapon";
    }

    /** Core Craft's archer_slingshot group accepts the standard and end-stone slingshot variants. */
    public static boolean isSlingshotId(String itemId) {
        if (itemId == null || itemId.isEmpty()) return false;
        String path = itemId.toLowerCase(Locale.ROOT);
        int colon = path.indexOf(':');
        if (colon >= 0) path = path.substring(colon + 1);
        return path.equals("slingshot") || path.equals("slingshot_unusable")
            || path.equals("end_stone_slingshot") || path.equals("end_stone_slingshot_unusable");
    }

    /** Ranged soldiers switch to melee inside the eight-block minimum firing distance. */
    public static boolean shouldUseMelee(boolean rangedWeaponEquipped, double distanceSq) {
        return !rangedWeaponEquipped || (Double.isFinite(distanceSq) && distanceSq < 64.0D);
    }

    /** Preserve the configured follow range, but allow archers to acquire targets at their 30-block firing range. */
    public static double targetAcquisitionRange(double baseFollowRange, boolean rangedWeaponEquipped) {
        return rangedWeaponEquipped ? Math.max(baseFollowRange, 30.0D) : baseFollowRange;
    }

    /** Swordsmen enter the timed shield cycle only with an offhand shield, a target, and a melee weapon. */
    public static boolean shouldShieldBlock(boolean shieldEquipped, boolean rangedWeaponEquipped, boolean hasTarget) {
        return shieldEquipped && !rangedWeaponEquipped && hasTarget;
    }

    /** Source cc:hit_shield filters vanilla axes and Core Craft battle axes, but not pickaxes. */
    public static boolean isShieldBreakingWeaponId(String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return false;
        }
        String id = itemId.toLowerCase(Locale.ROOT);
        return switch (id) {
            case "minecraft:wooden_axe", "minecraft:golden_axe", "minecraft:stone_axe",
                "minecraft:copper_axe", "minecraft:iron_axe", "minecraft:diamond_axe",
                "minecraft:netherite_axe", "cc:wooden_battle_axe", "cc:golden_battle_axe",
                "cc:stone_battle_axe", "cc:copper_battle_axe", "cc:iron_battle_axe",
                "cc:diamond_battle_axe", "cc:netherite_battle_axe" -> true;
            default -> false;
        };
    }

    /**
     * Exact Bedrock reflection allowlist, plus Java registry aliases for equivalent
     * vanilla projectiles. Namespaced matching prevents another mod's same-named
     * projectile from inheriting vanilla shield behavior accidentally.
     */
    public static boolean isReflectableProjectileId(String entityId) {
        if (entityId == null || entityId.isEmpty()) {
            return false;
        }
        String id = entityId.toLowerCase(Locale.ROOT);
        return switch (id) {
            case "minecraft:xp_bottle", "minecraft:experience_bottle",
                "minecraft:thrown_trident", "minecraft:trident", "minecraft:shulker_bullet",
                "minecraft:dragon_fireball", "minecraft:arrow", "minecraft:snowball",
                "minecraft:egg", "minecraft:fireball", "minecraft:ender_pearl",
                "minecraft:wither_skull", "minecraft:wither_skull_dangerous",
                "minecraft:small_fireball", "minecraft:splash_potion", "minecraft:lingering_potion",
                "minecraft:llama_spit", "minecraft:fireworks_rocket", "minecraft:firework_rocket",
                "minecraft:fishing_hook", "minecraft:fishing_bobber" -> true;
            default -> false;
        };
    }

    /** Armor quality score: defense plus toughness. Empty slots score 0. */
    public static double armorScore(double defense, double toughness) {
        if (defense < 0.0D) {
            defense = 0.0D;
        }
        if (toughness < 0.0D) {
            toughness = 0.0D;
        }
        return defense + toughness;
    }

    /** A dropped piece is equipped only when strictly better than what the soldier wears. */
    public static boolean isArmorUpgrade(double currentScore, double candidateScore) {
        return candidateScore > currentScore + 1.0E-6D;
    }

    /** Rally distance filter (squared distances, no sqrt). */
    public static boolean withinRallyRadius(double distanceSq, int radius) {
        int r = clampRallyRadius(radius);
        return distanceSq >= 0.0D && distanceSq <= (double) r * (double) r;
    }
}
