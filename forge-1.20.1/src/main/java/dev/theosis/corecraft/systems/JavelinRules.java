package dev.theosis.corecraft.systems;

/**
 * Registry-free source rules for Core Craft's material javelin projectiles.
 * Kept separate from the Minecraft entity subclass so deterministic self-tests
 * can exercise projectile profiles without bootstrapping Minecraft registries.
 */
public final class JavelinRules {
    public static final float SOURCE_GRAVITY = 0.1F;
    public static final float SOURCE_LAUNCH_POWER = 4.0F;
    public static final float SOURCE_UNCERTAINTY = 1.0F;
    public static final double SOURCE_LIQUID_INERTIA = 1.0D;
    public static final boolean SOURCE_BOUNCE_IF_INVULNERABLE = true;
    public static final boolean SOURCE_STOP_ON_HURT = true;
    public static final boolean SOURCE_MULTIPLE_TARGETS = false;
    public static final boolean SOURCE_STICK_IN_GROUND = true;

    public record Profile(String itemId, float impactDamage) {}

    private JavelinRules() {}

    public static Profile profileFor(String entityId) {
        return switch (entityId) {
            case "thrown_copper_javelin" -> new Profile("copper_javelin", 8.0F);
            case "thrown_diamond_javelin" -> new Profile("diamond_javelin", 10.0F);
            case "thrown_gold_javelin" -> new Profile("golden_javelin", 7.0F);
            case "thrown_iron_javelin" -> new Profile("iron_javelin", 9.0F);
            case "thrown_netherite_javelin" -> new Profile("netherite_javelin", 11.0F);
            case "thrown_poison_javelin" -> new Profile("poison_javelin", 12.0F);
            case "thrown_stone_javelin" -> new Profile("stone_javelin", 8.0F);
            case "thrown_wooden_javelin" -> new Profile("wooden_javelin", 7.0F);
            default -> throw new IllegalArgumentException("Unknown Core Craft javelin projectile: " + entityId);
        };
    }

    /** Legacy Bedrock should_bounce=true maps to the if_invulnerable rule. */
    public static boolean shouldBounce(boolean invulnerableOrShieldBlocked) {
        return SOURCE_BOUNCE_IF_INVULNERABLE && invulnerableOrShieldBlocked;
    }
}
