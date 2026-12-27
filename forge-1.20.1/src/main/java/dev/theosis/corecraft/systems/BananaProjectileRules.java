package dev.theosis.corecraft.systems;

/**
 * Registry-free source profile for the Core Craft thrown banana.
 *
 * The source item remains edible. The Java interaction adapter uses sneaking
 * to trigger the projectile throw, leaving the ordinary use action as eating.
 */
public final class BananaProjectileRules {
    public static final String ENTITY_ID = "thrown_banana";
    public static final String ITEM_ID = "banana";
    public static final float IMPACT_DAMAGE = 3.0F;
    public static final float GRAVITY = 0.075F;
    public static final float LAUNCH_POWER = 0.5F;
    public static final float ANGLE_OFFSET = 0.0F;
    public static final float UNCERTAINTY = 0.0F;
    public static final double OFFSET_Y = -0.1D;
    public static final boolean KNOCKBACK = true;
    public static final boolean REMOVE_ON_HIT = true;
    public static final float COLLISION_WIDTH = 0.25F;
    public static final float COLLISION_HEIGHT = 0.25F;

    private BananaProjectileRules() {}
}
