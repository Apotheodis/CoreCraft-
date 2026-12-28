package dev.theosis.corecraft.systems;

/** Registry-free source rules for Core Craft's normal, Fire and Ice web projectiles. */
public final class WebProjectileRules {
    public static final float GRAVITY = 0.05F;
    public static final float LAUNCH_POWER = 1.5F;
    public static final float ANGLE_OFFSET = -20.0F;
    public static final float UNCERTAINTY = 0.0F;
    public static final double OFFSET_Y = -0.1D;
    public static final float IMPACT_DAMAGE = 0.0F;
    public static final boolean KNOCKBACK = false;
    public static final boolean REMOVE_ON_ENTITY_HIT = true;
    public static final boolean STICK_IN_GROUND = true;
    public static final double SHAKE_TIME_SECONDS = 0.35D;
    public static final int SHAKE_TICKS = 7;
    public static final float COLLISION_WIDTH = 0.25F;
    public static final float COLLISION_HEIGHT = 0.25F;

    public static final String[] ENTITY_IDS = {
        "web_projectile",
        "fire_web_projectile",
        "ice_web_projectile"
    };

    private WebProjectileRules() {}
}
