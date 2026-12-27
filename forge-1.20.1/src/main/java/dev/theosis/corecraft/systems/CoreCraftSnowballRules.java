package dev.theosis.corecraft.systems;

/** Registry-free source behavior for Core Craft's custom snowball projectile. */
public final class CoreCraftSnowballRules {
    public static final String ENTITY_ID = "snowball";
    public static final float IMPACT_DAMAGE = 7.0F;
    public static final float GRAVITY = 0.03F;
    public static final float LAUNCH_POWER = 1.5F;
    public static final float ANGLE_OFFSET = 0.0F;
    public static final float UNCERTAINTY = 0.0F;
    public static final double OFFSET_Y = -0.1D;
    public static final int IMPACT_PARTICLE_COUNT = 12;
    public static final boolean PARTICLES_ON_ENTITY_HIT = true;
    public static final boolean PARTICLES_ON_BLOCK_HIT = true;
    public static final boolean KNOCKBACK = true;
    public static final boolean REMOVE_ON_HIT = true;
    public static final float COLLISION_WIDTH = 0.25F;
    public static final float COLLISION_HEIGHT = 0.25F;

    private CoreCraftSnowballRules() {}
}
