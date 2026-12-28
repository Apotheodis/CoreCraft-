package dev.theosis.corecraft.systems;

/** Registry-free source constants and target-family rules for the Bedrock Ender Bat. */
public final class EnderBatRules {
    public static final double MAX_HEALTH = 10.0D;
    public static final float DEATH_HEALTH_THRESHOLD = 1.0F;
    public static final int DEATH_REMOVE_TICKS = 20;
    public static final String DEATH_ANIMATION = "animation.cc.ender_bat.death";
    public static final double MOVEMENT_SPEED = 0.02D;
    public static final double FLYING_SPEED = 0.35D;
    public static final double FOLLOW_RANGE = 30.0D;
    public static final float PROJECTILE_DAMAGE = 12.0F;
    public static final float PROJECTILE_GRAVITY = 0.03F;
    public static final float PROJECTILE_POWER = 0.75F;
    public static final float PROJECTILE_UNCERTAINTY = 0.0F;
    public static final double PROJECTILE_KNOCKBACK = 0.5D;
    public static final float PROJECTILE_WIDTH = 0.25F;
    public static final float PROJECTILE_HEIGHT = 0.25F;
    public static final int ATTACK_INTERVAL_TICKS = 40;
    public static final int ATTACK_CHARGE_TICKS = 20;
    public static final String SHOOT_ANIMATION = "animation.cc.ender_bat.shoot";
    public static final float ATTACK_RADIUS = 30.0F;

    private EnderBatRules() {}

    /** The source target filter names exactly these three families. */
    public static boolean isValidTarget(boolean player, boolean ironGolem, boolean wanderingTrader) {
        return player || ironGolem || wanderingTrader;
    }
}
