package dev.theosis.corecraft.systems;

/** Registry-free source rules for Core Craft's shared rock projectile family. */
public final class RockProjectileRules {
    public static final float GRAVITY = 0.03F;
    public static final float LAUNCH_POWER = 1.5F;
    public static final float ANGLE_OFFSET = 0.0F;
    public static final float UNCERTAINTY = 0.0F;
    public static final double OFFSET_Y = -0.1D;
    public static final boolean KNOCKBACK = true;
    public static final boolean REMOVE_ON_HIT = true;
    public static final float COLLISION_WIDTH = 0.25F;
    public static final float COLLISION_HEIGHT = 0.25F;

    public record Profile(float impactDamage, String fallbackItem) {}

    private RockProjectileRules() {}

    public static Profile profileFor(String entityId) {
        return switch (entityId) {
            case "rock_projectile" -> new Profile(7.0F, "minecraft:stone");
            case "ice_rock_projectile" -> new Profile(12.0F, "minecraft:packed_ice");
            case "mesa_rock_projectile" -> new Profile(7.0F, "minecraft:red_sandstone");
            default -> throw new IllegalArgumentException("Unknown Core Craft rock projectile: " + entityId);
        };
    }
}
