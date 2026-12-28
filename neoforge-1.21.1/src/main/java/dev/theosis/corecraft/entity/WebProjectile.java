package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.systems.WebProjectileRules;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shared runtime for Core Craft's normal, Fire and Ice web projectiles.
 *
 * Entity hits remove the projectile without dealing damage. Block hits leave
 * the projectile embedded at the impact point for the source shake interval.
 * Variant-specific geometry, texture and spin/rotate animations are supplied
 * by the existing BedrockEntityRenderer mappings.
 */
public final class WebProjectile extends ThrowableItemProjectile {
    private boolean stuckInGround;
    private int shakeTicksRemaining;
    private float stuckYaw;

    public WebProjectile(EntityType<? extends WebProjectile> type, Level level) {
        super(type, level);
    }

    @Override
    protected Item getDefaultItem() {
        ResourceLocation id = ResourceLocation.tryParse("minecraft:cobweb");
        return BuiltInRegistries.ITEM.get(id);
    }

    @Override
    protected double getDefaultGravity() {
        return WebProjectileRules.GRAVITY;
    }

    public void launchFrom(LivingEntity owner) {
        this.setOwner(owner);
        this.setPos(owner.getX(), owner.getEyeY() + WebProjectileRules.OFFSET_Y, owner.getZ());
        this.shootFromRotation(
            owner,
            owner.getXRot(),
            owner.getYRot(),
            WebProjectileRules.ANGLE_OFFSET,
            WebProjectileRules.LAUNCH_POWER,
            WebProjectileRules.UNCERTAINTY
        );
    }

    @Override
    public void tick() {
        if (this.stuckInGround) {
            if (this.shakeTicksRemaining > 0) {
                float offset = (this.shakeTicksRemaining % 2 == 0) ? 2.0F : -2.0F;
                this.setYRot(this.stuckYaw + offset);
                this.shakeTicksRemaining--;
            } else {
                this.setYRot(this.stuckYaw);
            }
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        super.tick();
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (WebProjectileRules.REMOVE_ON_ENTITY_HIT) {
            this.discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (!WebProjectileRules.STICK_IN_GROUND) {
            this.discard();
            return;
        }

        this.stuckInGround = true;
        this.shakeTicksRemaining = WebProjectileRules.SHAKE_TICKS;
        this.stuckYaw = this.getYRot();
        this.setPos(result.getLocation());
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("CoreCraftWebStuck", this.stuckInGround);
        tag.putInt("CoreCraftWebShakeTicks", this.shakeTicksRemaining);
        tag.putFloat("CoreCraftWebStuckYaw", this.stuckYaw);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.stuckInGround = tag.getBoolean("CoreCraftWebStuck");
        this.shakeTicksRemaining = Math.max(0, tag.getInt("CoreCraftWebShakeTicks"));
        this.stuckYaw = tag.getFloat("CoreCraftWebStuckYaw");
        if (this.stuckInGround) {
            this.setDeltaMovement(Vec3.ZERO);
            this.setNoGravity(true);
        }
    }
}
