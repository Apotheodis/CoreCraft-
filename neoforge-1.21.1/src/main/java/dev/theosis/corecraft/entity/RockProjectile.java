package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.systems.RockProjectileRules;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Shared runtime for Core Craft's normal, Ice, and Mesa rock projectiles.
 * Entity IDs choose their own source damage and fallback item; rendering uses
 * the original Bedrock geometry, texture, and spin/rotate animation mapping.
 */
public final class RockProjectile extends ThrowableItemProjectile {
    private static final double KNOCKBACK_STRENGTH = 0.5D;

    private final String entityId;
    private final RockProjectileRules.Profile profile;

    public RockProjectile(EntityType<? extends RockProjectile> type, Level level, String entityId) {
        super(type, level);
        this.entityId = entityId;
        this.profile = RockProjectileRules.profileFor(entityId);
    }

    @Override
    protected Item getDefaultItem() {
        ResourceLocation itemId = ResourceLocation.tryParse(this.profile.fallbackItem());
        return itemId == null ? net.minecraft.world.item.Items.STONE : BuiltInRegistries.ITEM.get(itemId);
    }

    @Override
    protected double getDefaultGravity() {
        return RockProjectileRules.GRAVITY;
    }

    public void launchFrom(LivingEntity owner) {
        this.setOwner(owner);
        this.setPos(owner.getX(), owner.getEyeY() + RockProjectileRules.OFFSET_Y, owner.getZ());
        this.shootFromRotation(
            owner,
            owner.getXRot(),
            owner.getYRot(),
            RockProjectileRules.ANGLE_OFFSET,
            RockProjectileRules.LAUNCH_POWER,
            RockProjectileRules.UNCERTAINTY
        );
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (!this.level().isClientSide
            && result.getEntity() instanceof LivingEntity living) {
            DamageSource source = this.level().damageSources().thrown(this, this.getOwner());
            if (living.hurt(source, this.profile.impactDamage()) && RockProjectileRules.KNOCKBACK) {
                var velocity = this.getDeltaMovement();
                living.knockback(KNOCKBACK_STRENGTH, -velocity.x, -velocity.z);
            }
        }
        if (RockProjectileRules.REMOVE_ON_HIT) {
            this.discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (RockProjectileRules.REMOVE_ON_HIT) {
            this.discard();
        }
    }
}
