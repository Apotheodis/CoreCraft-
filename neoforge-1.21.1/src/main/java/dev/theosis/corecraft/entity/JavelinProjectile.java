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

/**
 * Shared runtime for the eight material javelin projectiles imported from Core Craft.
 *
 * A successful entity hit stops the projectile after one target; an invulnerable
 * target causes the source-configured bounce. Block hits embed the projectile.
 * The thrown item stack is synchronized by ThrowableItemProjectile.
 */
public final class JavelinProjectile extends ThrowableItemProjectile {
    public static final float SOURCE_GRAVITY = 0.1F;
    public static final float SOURCE_LAUNCH_POWER = 4.0F;
    public static final float SOURCE_UNCERTAINTY = 1.0F;
    public static final double SOURCE_LIQUID_INERTIA = 1.0D;
    public static final boolean SOURCE_BOUNCE_IF_INVULNERABLE = true;
    public static final boolean SOURCE_STOP_ON_HURT = true;
    public static final boolean SOURCE_MULTIPLE_TARGETS = false;
    public static final boolean SOURCE_STICK_IN_GROUND = true;
    private static final double DEFAULT_THROWN_INERTIA = 0.8D;
    private static final double KNOCKBACK_STRENGTH = 0.5D;

    public record Profile(String itemId, float impactDamage) {}

    private final String entityId;
    private final Profile profile;
    private boolean lodged;
    private boolean hasHitEntity;

    public JavelinProjectile(EntityType<? extends JavelinProjectile> type, Level level, String entityId) {
        super(type, level);
        this.entityId = entityId;
        this.profile = profileFor(entityId);
    }

    public static Profile profileFor(String entityId) {
        return switch (entityId) {
            case "thrown_copper_javelin" -> new Profile("copper_javelin", 8.0F);
            case "thrown_diamond_javelin" -> new Profile("diamond_javelin", 10.0F);
            case "thrown_gold_javelin" -> new Profile("golden_javelin", 7.0F);
            case "thrown_iron_javelin" -> new Profile("iron_javelin", 9.0F);
            case "thrown_netherite_javelin" -> new Profile("netherite_javelin", 11.0F);
            case "thrown_poison_javelin" -> new Profile("poison_javelin", 12.0F);
            case "thrown_stone_javelin" -> new Profile("stone_javelin", 8.0F);
            case "thrown_wooden_javelin" -> new Profile("wooden_javelin", 7.0F);
            default -> throw new IllegalArgumentException("Unknown Core Craft javelin projectile: " + entityId);
        };
    }

    @Override
    protected Item getDefaultItem() {
        ResourceLocation itemId = ResourceLocation.tryParse("corecraft:" + this.profile.itemId());
        return itemId == null ? net.minecraft.world.item.Items.TRIDENT : BuiltInRegistries.ITEM.get(itemId);
    }

    @Override
    protected double getDefaultGravity() {
        return SOURCE_GRAVITY;
    }

    @Override
    public boolean canHitEntity(Entity entity) {
        return !this.lodged && (SOURCE_MULTIPLE_TARGETS || !this.hasHitEntity)
            && super.canHitEntity(entity);
    }

    public static boolean shouldBounce(boolean invulnerableOrShieldBlocked) {
        return SOURCE_BOUNCE_IF_INVULNERABLE && invulnerableOrShieldBlocked;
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
            SOURCE_LAUNCH_POWER,
            SOURCE_UNCERTAINTY
        );
    }

    @Override
    public void tick() {
        if (this.lodged) {
            super.tick();
            return;
        }

        super.tick();
        // ThrowableProjectile applies 0.8 liquid drag; the source projectile specifies 1.0.
        if (!this.level().isClientSide && this.isInWater() && !this.isNoPhysics()) {
            this.setDeltaMovement(this.getDeltaMovement().scale(SOURCE_LIQUID_INERTIA / DEFAULT_THROWN_INERTIA));
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && SOURCE_STOP_ON_HURT) {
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

            if (shouldBounce(invulnerable)) {
                this.bounceFrom(target);
                return;
            }

            // multiple_targets=false: after the first non-bounced entity hit,
            // stop acquiring additional targets. Gravity remains active so the
            // javelin can fall and stick to a block as in the source component.
            this.hasHitEntity = !SOURCE_MULTIPLE_TARGETS;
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
        if (SOURCE_STICK_IN_GROUND) {
            this.lodgeAt(result.getLocation());
        }
    }

    private void lodgeAt(Vec3 position) {
        this.lodged = true;
        this.setPos(position);
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);
        this.setNoPhysics(true);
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
            this.setNoPhysics(true);
        }
    }
}
