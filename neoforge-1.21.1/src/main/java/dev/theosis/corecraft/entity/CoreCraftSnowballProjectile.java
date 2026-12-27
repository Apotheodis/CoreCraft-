package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.systems.CoreCraftSnowballRules;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Dedicated implementation of Core Craft's custom snowball projectile.
 *
 * It uses vanilla snowball as its visible item, but follows Core Craft's
 * source damage, gravity, launch power, collision size and 12-particle impact.
 */
public final class CoreCraftSnowballProjectile extends ThrowableItemProjectile {
    private static final double KNOCKBACK_STRENGTH = 0.5D;

    public CoreCraftSnowballProjectile(EntityType<? extends CoreCraftSnowballProjectile> type, Level level) {
        super(type, level);
    }

    @Override
    protected Item getDefaultItem() {
        return net.minecraft.world.item.Items.SNOWBALL;
    }

    @Override
    protected double getDefaultGravity() {
        return CoreCraftSnowballRules.GRAVITY;
    }

    public void launchFrom(LivingEntity owner) {
        this.setOwner(owner);
        this.setPos(
            owner.getX(),
            owner.getEyeY() + CoreCraftSnowballRules.OFFSET_Y,
            owner.getZ()
        );
        this.shootFromRotation(
            owner,
            owner.getXRot(),
            owner.getYRot(),
            CoreCraftSnowballRules.ANGLE_OFFSET,
            CoreCraftSnowballRules.LAUNCH_POWER,
            CoreCraftSnowballRules.UNCERTAINTY
        );
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (!this.level().isClientSide) {
            DamageSource source = this.level().damageSources().thrown(this, this.getOwner());
            if (result.getEntity() instanceof LivingEntity living
                && living.hurt(source, CoreCraftSnowballRules.IMPACT_DAMAGE)
                && CoreCraftSnowballRules.KNOCKBACK) {
                var velocity = this.getDeltaMovement();
                living.knockback(KNOCKBACK_STRENGTH, -velocity.x, -velocity.z);
            }
        }
        if (CoreCraftSnowballRules.PARTICLES_ON_ENTITY_HIT) {
            this.emitImpactParticles(result.getLocation().x, result.getLocation().y, result.getLocation().z);
        }
        if (CoreCraftSnowballRules.REMOVE_ON_HIT) {
            this.discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (CoreCraftSnowballRules.PARTICLES_ON_BLOCK_HIT) {
            this.emitImpactParticles(result.getLocation().x, result.getLocation().y, result.getLocation().z);
        }
        if (CoreCraftSnowballRules.REMOVE_ON_HIT) {
            this.discard();
        }
    }

    private void emitImpactParticles(double x, double y, double z) {
        if (this.level().isClientSide) {
            return;
        }
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(
                ParticleTypes.ITEM_SNOWBALL,
                x, y, z,
                CoreCraftSnowballRules.IMPACT_PARTICLE_COUNT,
                0.08D, 0.08D, 0.08D,
                0.03D
            );
        }
    }
}
