package dev.theosis.corecraft.entity;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import dev.theosis.corecraft.systems.JavelinRules;

/**
 * Shared runtime for the eight material javelin projectiles imported from Core Craft.
 *
 * A successful entity hit stops the projectile after one target; an invulnerable
 * target causes the source-configured bounce. Block hits embed the projectile.
 * The thrown item stack is synchronized by ThrowableItemProjectile.
 */
public final class JavelinProjectile extends ThrowableItemProjectile {
    private static final double DEFAULT_THROWN_INERTIA = 0.8D;
    private static final double KNOCKBACK_STRENGTH = 0.5D;

    private final String entityId;
    private final JavelinRules.Profile profile;
    private boolean lodged;
    private boolean hasHitEntity;

    public JavelinProjectile(EntityType<? extends JavelinProjectile> type, Level level, String entityId) {
        super(type, level);
        this.entityId = entityId;
        this.profile = JavelinRules.profileFor(entityId);
    }

    @Override
    protected Item getDefaultItem() {
        ResourceLocation itemId = ResourceLocation.tryParse("corecraft:" + this.profile.itemId());
        return itemId == null ? net.minecraft.world.item.Items.TRIDENT : BuiltInRegistries.ITEM.get(itemId);
    }

    @Override
    protected double getDefaultGravity() {
        return JavelinRules.SOURCE_GRAVITY;
    }

    @Override
    public boolean canHitEntity(Entity entity) {
        return !this.lodged && (JavelinRules.SOURCE_MULTIPLE_TARGETS || !this.hasHitEntity)
            && super.canHitEntity(entity);
    }

    /** Launch adapter for player and mob callers. */
    public void launchFrom(LivingEntity owner) {
        this.setOwner(owner);
        this.setPos(owner.getX(), owner.getEyeY() - 0.1D, owner.getZ());
        this.shootFromRotation(
            owner,
            owner.getXRot(),
            owner.getYRot(),
            0.0F,
            JavelinRules.SOURCE_LAUNCH_POWER,
            JavelinRules.SOURCE_UNCERTAINTY
        );
    }

    @Override
    public void tick() {
        if (this.lodged) {
            return;
        }

        super.tick();
        // ThrowableProjectile applies 0.8 liquid drag; the source projectile specifies 1.0.
        if (!this.level().isClientSide && this.isInWater()) {
            this.setDeltaMovement(this.getDeltaMovement().scale(JavelinRules.SOURCE_LIQUID_INERTIA / DEFAULT_THROWN_INERTIA));
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && JavelinRules.SOURCE_STOP_ON_HURT) {
            this.setDeltaMovement(Vec3.ZERO);
        }
        return hurt;
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (this.lodged || this.hasHitEntity) {
            return;
        }

        Entity target = result.getEntity();
        DamageSource source = this.level().damageSources().thrown(this, this.getOwner());
        if (!this.level().isClientSide) {
            boolean invulnerable = target.isInvulnerableTo(source)
                || (target instanceof LivingEntity living && living.isDamageSourceBlocked(source));
            boolean damageDealt = target instanceof LivingEntity living
                && living.hurt(source, this.profile.impactDamage());

            if (damageDealt && target instanceof LivingEntity living) {
                Vec3 velocity = this.getDeltaMovement();
                living.knockback(KNOCKBACK_STRENGTH, -velocity.x, -velocity.z);
            }

            this.level().playSound(
                null, result.getLocation().x, result.getLocation().y, result.getLocation().z,
                SoundEvents.TRIDENT_HIT, SoundSource.NEUTRAL, 1.0F, 1.0F
            );

            if (JavelinRules.shouldBounce(invulnerable)) {
                this.bounceFrom(target);
                return;
            }

            // multiple_targets=false: after the first non-bounced entity hit,
            // stop acquiring additional targets. Gravity remains active so the
            // javelin can fall and stick to a block as in the source component.
            this.hasHitEntity = !JavelinRules.SOURCE_MULTIPLE_TARGETS;
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    private void bounceFrom(Entity target) {
        Vec3 normal = this.position().subtract(target.position()).normalize();
        if (normal.lengthSqr() < 1.0E-6D) {
            normal = this.getDeltaMovement().scale(-1.0D).normalize();
            if (normal.lengthSqr() < 1.0E-6D) {
                normal = new Vec3(0.0D, 1.0D, 0.0D);
            }
        }
        Vec3 velocity = this.getDeltaMovement();
        Vec3 reflected = velocity.subtract(normal.scale(2.0D * velocity.dot(normal)));
        this.setDeltaMovement(reflected);
        this.setPos(this.position().add(normal.scale(0.03D)));
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (!this.level().isClientSide) {
            this.level().playSound(
                null, result.getLocation().x, result.getLocation().y, result.getLocation().z,
                SoundEvents.TRIDENT_HIT_GROUND, SoundSource.NEUTRAL, 1.0F, 1.0F
            );
        }
        if (JavelinRules.SOURCE_STICK_IN_GROUND) {
            this.lodgeAt(result.getLocation());
        }
    }

    private void lodgeAt(Vec3 position) {
        this.lodged = true;
        this.setPos(position);
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("CoreCraftJavelinId", this.entityId);
        tag.putBoolean("CoreCraftJavelinLodged", this.lodged);
        tag.putBoolean("CoreCraftJavelinHitEntity", this.hasHitEntity);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.lodged = tag.getBoolean("CoreCraftJavelinLodged");
        this.hasHitEntity = tag.getBoolean("CoreCraftJavelinHitEntity");
        if (this.lodged) {
            this.setDeltaMovement(Vec3.ZERO);
            this.setNoGravity(true);
        }
    }
}
