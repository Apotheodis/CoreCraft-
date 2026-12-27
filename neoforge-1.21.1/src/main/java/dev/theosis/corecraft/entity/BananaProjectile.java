package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.systems.BananaProjectileRules;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Source-mapped runtime for the Core Craft thrown banana projectile. */
public final class BananaProjectile extends ThrowableItemProjectile {
    private static final double KNOCKBACK_STRENGTH = 0.5D;

    public BananaProjectile(EntityType<? extends BananaProjectile> type, Level level) {
        super(type, level);
    }

    @Override
    protected Item getDefaultItem() {
        ResourceLocation id = ResourceLocation.tryParse("corecraft:" + BananaProjectileRules.ITEM_ID);
        return id == null ? net.minecraft.world.item.Items.SNOWBALL : BuiltInRegistries.ITEM.get(id);
    }

    @Override
    protected double getDefaultGravity() {
        return BananaProjectileRules.GRAVITY;
    }

    /** Spawns at the source eye offset, then applies the Bedrock launch power. */
    public void launchFrom(LivingEntity owner) {
        this.setOwner(owner);
        this.setPos(
            owner.getX(),
            owner.getEyeY() + BananaProjectileRules.OFFSET_Y,
            owner.getZ()
        );
        this.shootFromRotation(
            owner,
            owner.getXRot(),
            owner.getYRot(),
            BananaProjectileRules.ANGLE_OFFSET,
            BananaProjectileRules.LAUNCH_POWER,
            BananaProjectileRules.UNCERTAINTY
        );
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (this.level().isClientSide) {
            return;
        }

        Entity target = result.getEntity();
        DamageSource source = this.level().damageSources().thrown(this, this.getOwner());
        if (target instanceof LivingEntity living
            && living.hurt(source, BananaProjectileRules.IMPACT_DAMAGE)
            && BananaProjectileRules.KNOCKBACK) {
            Vec3 velocity = this.getDeltaMovement();
            living.knockback(KNOCKBACK_STRENGTH, -velocity.x, -velocity.z);
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (BananaProjectileRules.REMOVE_ON_HIT) {
            this.discard();
        }
    }
}
