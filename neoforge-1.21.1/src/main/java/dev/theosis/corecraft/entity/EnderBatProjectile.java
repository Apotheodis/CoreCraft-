package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.systems.EnderBatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Dedicated projectile launched by the source Ender Bat shooter component. */
public final class EnderBatProjectile extends ThrowableItemProjectile {
    public EnderBatProjectile(EntityType<? extends EnderBatProjectile> type, Level level) {
        super(type, level);
    }

    @Override
    protected Item getDefaultItem() {
        // The Bedrock renderer supplies the source purple orb model and texture.
        return Items.ENDER_PEARL;
    }

    @Override
    protected double getDefaultGravity() {
        return EnderBatRules.PROJECTILE_GRAVITY;
    }

    /** The Bedrock damage sensor rejects every incoming damage cause. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    /** The source projectile remains pushable by entities and pistons. */
    @Override
    public boolean isPushable() {
        return true;
    }

    /**
     * Bedrock sets physics.has_collision=false on this projectile: it passes
     * through blocks but still performs swept entity-hit detection. Do not call
     * ThrowableProjectile.tick(), because its vanilla hit-result path includes
     * block raycasts.
     */
    @Override
    public void tick() {
        this.setOldPosAndRot();
        this.baseTick();

        Vec3 velocity = this.getDeltaMovement();
        Vec3 start = this.position();
        Vec3 end = start.add(velocity);

        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
            this.level(),
            this,
            start,
            end,
            this.getBoundingBox().expandTowards(velocity).inflate(1.0D),
            this::canHitEntity
        );
        if (hit != null) {
            Vec3 location = hit.getLocation();
            this.setPos(location.x, location.y, location.z);
            this.onHit(hit);
            if (!this.isAlive()) {
                return;
            }
        }

        this.setPos(end.x, end.y, end.z);
        ProjectileUtil.rotateTowardsMovement(this, 0.2F);
        this.setDeltaMovement(
            velocity.x,
            velocity.y - EnderBatRules.PROJECTILE_GRAVITY,
            velocity.z
        );
    }

    public void launchFrom(LivingEntity owner, LivingEntity target) {
        this.setOwner(owner);
        this.setPos(owner.getX(), owner.getEyeY(), owner.getZ());
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double dy = target.getY(0.5D) - this.getY();
        this.shoot(dx, dy + horizontal * 0.2D, dz,
            EnderBatRules.PROJECTILE_POWER, EnderBatRules.PROJECTILE_UNCERTAINTY);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (!this.level().isClientSide && result.getEntity() instanceof LivingEntity living) {
            DamageSource source = this.level().damageSources().thrown(this, this.getOwner());
            if (living.hurt(source, EnderBatRules.PROJECTILE_DAMAGE)) {
                var velocity = this.getDeltaMovement();
                living.knockback(EnderBatRules.PROJECTILE_KNOCKBACK, -velocity.x, -velocity.z);
            }
        }
        this.discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        this.discard();
    }
}
