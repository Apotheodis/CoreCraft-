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
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shared runtime for the eight material javelin projectiles imported from Core Craft.
 *
 * Source values are kept per projectile ID: each variant resolves to its matching
 * held-item model and impact damage. The projectile uses the Bedrock launch power,
 * gravity, inaccuracy, one-target collision, stop-on-hurt, and stick-in-ground rules.
 */
public final class JavelinProjectile extends Snowball {
    public static final float SOURCE_GRAVITY = 0.1F;
    public static final float SOURCE_LAUNCH_POWER = 4.0F;
    public static final float SOURCE_UNCERTAINTY = 1.0F;
    public static final double SOURCE_LIQUID_INERTIA = 1.0D;
    public static final int STUCK_LIFETIME_TICKS = 1200;
    private static final double DEFAULT_THROWN_INERTIA = 0.8D;
    private static final double KNOCKBACK_STRENGTH = 0.5D;

    public record Profile(String itemId, float impactDamage) {}

    private final String entityId;
    private final Profile profile;
    private boolean lodged;
    private int lodgedTicks;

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
    protected float getGravity() {
        return SOURCE_GRAVITY;
    }

    /** Launch adapter for item and mob callers; owner filtering remains vanilla Projectile behavior. */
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
            if (!this.level().isClientSide && ++this.lodgedTicks >= STUCK_LIFETIME_TICKS) {
                this.discard();
            }
            return;
        }

        super.tick();
        // ThrowableProjectile applies 0.8 liquid drag; the source projectile specifies 1.0.
        if (!this.level().isClientSide && this.isInWater() && !this.isNoPhysics()) {
            this.setDeltaMovement(this.getDeltaMovement().scale(SOURCE_LIQUID_INERTIA / DEFAULT_THROWN_INERTIA));
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (this.lodged) {
            return;
        }

        Entity target = result.getEntity();
        if (!this.level().isClientSide) {
            DamageSource source = this.level().damageSources().thrown(this, this.getOwner());
            if (target instanceof LivingEntity living && living.hurt(source, this.profile.impactDamage())) {
                Vec3 velocity = this.getDeltaMovement();
                living.knockback(KNOCKBACK_STRENGTH, -velocity.x, -velocity.z);
            }
            this.level().playSound(
                null, result.getLocation().x, result.getLocation().y, result.getLocation().z,
                SoundEvents.TRIDENT_HIT, SoundSource.NEUTRAL, 1.0F, 1.0F
            );
        }
        this.lodgeAt(result.getLocation());
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (!this.level().isClientSide) {
            this.level().playSound(
                null, result.getLocation().x, result.getLocation().y, result.getLocation().z,
                SoundEvents.TRIDENT_HIT_GROUND, SoundSource.NEUTRAL, 1.0F, 1.0F
            );
        }
        this.lodgeAt(result.getLocation());
    }

    private void lodgeAt(Vec3 position) {
        this.lodged = true;
        this.setPos(position);
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);
        this.setNoPhysics(true);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("CoreCraftJavelinId", this.entityId);
        tag.putBoolean("CoreCraftJavelinLodged", this.lodged);
        tag.putInt("CoreCraftJavelinLodgedTicks", this.lodgedTicks);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.lodged = tag.getBoolean("CoreCraftJavelinLodged");
        this.lodgedTicks = Math.max(0, tag.getInt("CoreCraftJavelinLodgedTicks"));
        if (this.lodged) {
            this.setDeltaMovement(Vec3.ZERO);
            this.setNoGravity(true);
            this.setNoPhysics(true);
        }
    }
}
