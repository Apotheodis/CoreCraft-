package dev.theosis.corecraft.entity;

import net.minecraft.core.Direction;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;

/**
 * Core Craft's source-defined slingshot projectile: 0.25-block collision size,
 * 0.05 gravity, five-block launch speed, five impact damage, and a limited bounce.
 */
public final class SlingshotProjectile extends Snowball {
    private static final float IMPACT_DAMAGE = 5.0F;
    private static final int MAX_BOUNCES = 2;
    private static final double BOUNCE_DAMPING = 0.65D;
    private int bounceCount;

    public SlingshotProjectile(EntityType<? extends SlingshotProjectile> type, Level level) {
        super(type, level);
    }

    @Override
    public void tick() {
        super.tick();
        // Snowball's built-in gravity is 0.03; Bedrock's source projectile uses 0.05.
        if (!this.level().isClientSide && !this.isNoGravity() && !this.onGround() && this.isAlive()) {
            this.setDeltaMovement(this.getDeltaMovement().add(0.0D, -0.02D, 0.0D));
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (this.level().isClientSide) {
            return;
        }
        Entity target = result.getEntity();
        DamageSource source = this.level().damageSources().thrown(this, this.getOwner());
        if (target instanceof LivingEntity living && living.hurt(source, IMPACT_DAMAGE)) {
            Vec3 motion = this.getDeltaMovement();
            living.knockback(0.25D, -motion.x, -motion.z);
        }
        this.discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (this.level().isClientSide) {
            return;
        }
        if (bounceCount >= MAX_BOUNCES) {
            this.discard();
            return;
        }
        Direction direction = result.getDirection();
        Vec3 normal = new Vec3(direction.getStepX(), direction.getStepY(), direction.getStepZ());
        Vec3 velocity = this.getDeltaMovement();
        Vec3 reflected = velocity.subtract(normal.scale(2.0D * velocity.dot(normal))).scale(BOUNCE_DAMPING);
        if (reflected.lengthSqr() < 0.04D) {
            this.discard();
            return;
        }
        this.setDeltaMovement(reflected);
        this.setPos(this.getX() + normal.x * 0.03D, this.getY() + normal.y * 0.03D, this.getZ() + normal.z * 0.03D);
        bounceCount++;
    }
}
