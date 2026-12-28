package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.config.CoreCraftConfig;
import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import dev.theosis.corecraft.systems.SoldierRules;

import java.util.List;
import java.util.UUID;

/**
 * Shared soldier behavior: guards and patrols around a persistent home position, retaliates
 * when hurt (alerting nearby soldiers), optionally engages hostile monsters, and applies the
 * configurable combat scaling from {@link CoreCraftConfig}.
 */
public abstract class AbstractSoldier extends PathfinderMob implements RangedAttackMob {
    public static final double BASE_HEALTH = 24.0D;
    public static final double BASE_SPEED = 0.28D;
    public static final double BASE_DAMAGE = 4.0D;
    public static final double BASE_FOLLOW_RANGE = 24.0D;
    private static final String HOME_TAG = "CoreCraftHome";
    private static final String RALLY_OWNER_TAG = "CoreCraftRallyOwner";
    private static final int ARMOR_SCAN_INTERVAL = 20;
    private static final double ARMOR_SCAN_RADIUS = 6.0D;
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private BlockPos home;
    private UUID rallyOwner;
    private int rallyTicks;
    private int armorScanCooldown;
    private boolean shieldBlocking;
    private int shieldTimerTicks;
    private int shieldNextBlockTicks = -1;
    private int shieldBlockTicks;
    private int shieldBlockDurationTicks;
    private double shieldOriginalMovementSpeed = Double.NaN;

    /** Observable combat state used by runtime GameTests and debugging. */
    public final boolean isShieldBlocking() {
        return this.shieldBlocking;
    }

    protected AbstractSoldier(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    private boolean isRangedWeaponEquipped() {
        var itemId = BuiltInRegistries.ITEM.getKey(this.getMainHandItem().getItem());
        return itemId != null && SoldierRules.isRangedWeaponId(itemId.toString());
    }

    private boolean isSlingshotEquipped() {
        var itemId = BuiltInRegistries.ITEM.getKey(this.getMainHandItem().getItem());
        return itemId != null && SoldierRules.isSlingshotId(itemId.toString());
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // Bedrock archer groups use a 30-block attack radius and a minimum range of 8 blocks.
        this.goalSelector.addGoal(1, new RangedAttackGoal(this, 1.0D, 30, 30.0F) {
            @Override
            public boolean canUse() {
                LivingEntity target = AbstractSoldier.this.getTarget();
                if (!AbstractSoldier.this.isRangedWeaponEquipped() || target == null) return false;
                double distance = AbstractSoldier.this.distanceToSqr(target);
                return distance >= 64.0D && distance <= 900.0D && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                LivingEntity target = AbstractSoldier.this.getTarget();
                if (!AbstractSoldier.this.isRangedWeaponEquipped() || target == null) return false;
                double distance = AbstractSoldier.this.distanceToSqr(target);
                return distance >= 64.0D && distance <= 1024.0D && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1D, true) {
            @Override
            public boolean canUse() {
                LivingEntity target = AbstractSoldier.this.getTarget();
                return target != null
                    && SoldierRules.shouldUseMelee(AbstractSoldier.this.isRangedWeaponEquipped(), AbstractSoldier.this.distanceToSqr(target))
                    && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                LivingEntity target = AbstractSoldier.this.getTarget();
                return target != null
                    && SoldierRules.shouldUseMelee(AbstractSoldier.this.isRangedWeaponEquipped(), AbstractSoldier.this.distanceToSqr(target))
                    && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(3, new MoveTowardsRestrictionGoal(this, 0.9D));
        this.goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.7D));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, AbstractSoldier.class).setAlertOthers());
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false,
            target -> CoreCraftConfig.get().soldierGuardHostiles) {
            @Override
            protected double getFollowDistance() {
                return SoldierRules.targetAcquisitionRange(
                    super.getFollowDistance(),
                    AbstractSoldier.this.isRangedWeaponEquipped()
                );
            }
        });
    }

    /** Implements the Bedrock archer_bow and archer_slingshot groups for recruited soldiers. */
    @Override
    public void performRangedAttack(LivingEntity target, float distanceFactor) {
        if (this.level().isClientSide || target == null || !target.isAlive()) return;
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        double dy;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (this.isSlingshotEquipped()) {
            SlingshotProjectile projectile = new SlingshotProjectile(EntityRegistry.SLINGSHOT_PROJECTILE.get(), this.level());
            projectile.setOwner(this);
            projectile.setPos(this.getX(), this.getEyeY() - 0.1D, this.getZ());
            dy = target.getY(0.3333333333333333D) - projectile.getY();
            projectile.shoot(dx, dy + horizontal * 0.2D, dz, 5.0F, 0.0F);
            this.level().addFreshEntity(projectile);
        } else {
            Arrow arrow = new Arrow(EntityType.ARROW, this.level());
            arrow.setOwner(this);
            dy = target.getY(0.3333333333333333D) - arrow.getY();
            arrow.shoot(dx, dy + horizontal * 0.2D, dz, 1.6F,
                14.0F - (float) this.level().getDifficulty().getId() * 4.0F);
            this.level().addFreshEntity(arrow);
        }
        this.level().playSound(null, this.blockPosition(), SoundEvents.SKELETON_SHOOT, SoundSource.HOSTILE, 1.0F, 1.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, BASE_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, BASE_SPEED)
            .add(Attributes.ATTACK_DAMAGE, BASE_DAMAGE)
            .add(Attributes.FOLLOW_RANGE, BASE_FOLLOW_RANGE);
    }

    public BlockPos getHome() {
        return home;
    }

    public void setHome(BlockPos pos) {
        this.home = pos.immutable();
        applyRestriction();
    }

    private void applyRestriction() {
        if (home != null) {
            this.restrictTo(home, patrolRadius());
        }
    }

    public static int patrolRadius() {
        CoreCraftConfig.Values cfg = CoreCraftConfig.get();
        return Math.max(2, (int) Math.round(cfg.soldierPatrolRadius * Math.max(0.25D, cfg.soldierSpawnScaling)));
    }

    /** Applies configured combat multipliers to base values; idempotent across reloads. */
    public void applyConfiguredStats() {
        CoreCraftConfig.Values cfg = CoreCraftConfig.get();
        AttributeInstance health = this.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            float ratio = this.getMaxHealth() > 0.0F ? this.getHealth() / this.getMaxHealth() : 1.0F;
            health.setBaseValue(BASE_HEALTH * cfg.soldierHealthMultiplier);
            this.setHealth((float) (this.getMaxHealth() * ratio));
        }
        AttributeInstance damage = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage != null) {
            damage.setBaseValue(BASE_DAMAGE * cfg.soldierDamageMultiplier);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        tickShieldBehavior();
        if (home == null) {
            setHome(this.blockPosition());
        }
        if (rallyTicks > 0) {
            tickRally();
        }
        if (--armorScanCooldown <= 0) {
            armorScanCooldown = ARMOR_SCAN_INTERVAL;
            scanForArmor();
        }
    }

    /**
     * Mirrors the source swordsman timer/block cycle: wait 1–2 seconds, then
     * block for 1–3 seconds. An active block completes its interval if the
     * target disappears, matching the source component-group timer.
     */
    private void tickShieldBehavior() {
        boolean shieldEquipped = this.getOffhandItem().getItem() instanceof ShieldItem;
        if (!shieldEquipped || isRangedWeaponEquipped()) {
            setShieldBlocking(false);
            shieldTimerTicks = 0;
            shieldNextBlockTicks = -1;
            shieldBlockTicks = 0;
            return;
        }
        if (shieldBlocking) {
            if (++shieldBlockTicks >= shieldBlockDurationTicks) {
                setShieldBlocking(false);
                shieldTimerTicks = 0;
                shieldNextBlockTicks = 20 + this.getRandom().nextInt(21);
            }
            return;
        }
        if (!SoldierRules.shouldShieldBlock(shieldEquipped, false, this.getTarget() != null)) {
            shieldTimerTicks = 0;
            shieldNextBlockTicks = -1;
            return;
        }
        if (shieldNextBlockTicks < 0) {
            shieldNextBlockTicks = 20 + this.getRandom().nextInt(21);
        }
        if (++shieldTimerTicks >= shieldNextBlockTicks) {
            setShieldBlocking(true);
            shieldBlockTicks = 0;
            shieldBlockDurationTicks = 20 + this.getRandom().nextInt(41);
        }
    }

    private void setShieldBlocking(boolean blocking) {
        if (shieldBlocking == blocking) {
            return;
        }
        shieldBlocking = blocking;
        AttributeInstance movement = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement == null) {
            return;
        }
        if (blocking) {
            shieldOriginalMovementSpeed = movement.getBaseValue();
            movement.setBaseValue(0.115D);
        } else if (Double.isFinite(shieldOriginalMovementSpeed)) {
            movement.setBaseValue(shieldOriginalMovementSpeed);
            shieldOriginalMovementSpeed = Double.NaN;
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide
            && shieldBlocking
            && this.getOffhandItem().getItem() instanceof ShieldItem) {
            Entity direct = source.getDirectEntity();
            if (direct instanceof Projectile projectile) {
                var projectileId = BuiltInRegistries.ENTITY_TYPE.getKey(projectile.getType());
                if (projectileId != null
                    && SoldierRules.isReflectableProjectileId(projectileId.toString())) {
                    reflectProjectile(projectile);
                    return false;
                }
                // Bedrock's blocking damage sensor suppresses every projectile cause;
                // only the reflect_projectiles allowlist is redirected back at its source.
                return false;
            }
            if (source.getEntity() instanceof LivingEntity attacker) {
                String weaponId = BuiltInRegistries.ITEM.getKey(attacker.getMainHandItem().getItem()).toString();
                if (SoldierRules.isShieldBreakingWeaponId(weaponId)) {
                    setShieldBlocking(false);
                    shieldTimerTicks = 0;
                    shieldNextBlockTicks = 20 + this.getRandom().nextInt(21);
                }
                return false;
            }
        }
        return super.hurt(source, amount);
    }

    private void reflectProjectile(Projectile projectile) {
        Vec3 velocity = projectile.getDeltaMovement();
        if (velocity.lengthSqr() < 1.0E-6D) {
            return;
        }
        projectile.setOwner(this);
        projectile.setDeltaMovement(velocity.scale(-0.15D));
        projectile.setPos(this.getX(), this.getEyeY() - 0.1D, this.getZ());
    }

    /** Goat horn rally: guard anchor moves to the player's position and the soldier follows briefly. */
    public void rallyTo(Player player) {
        setHome(player.blockPosition());
        this.rallyOwner = player.getUUID();
        this.rallyTicks = SoldierRules.RALLY_FOLLOW_TICKS;
        this.setTarget(null);
    }

    public boolean isRallying() {
        return rallyTicks > 0;
    }

    private void tickRally() {
        rallyTicks--;
        if (rallyTicks <= 0 || rallyOwner == null) {
            rallyOwner = null;
            rallyTicks = 0;
            return;
        }
        if (this.getTarget() != null || this.tickCount % 10 != 0) {
            return;
        }
        Player owner = this.level().getPlayerByUUID(rallyOwner);
        if (owner == null || !owner.isAlive()) {
            rallyOwner = null;
            rallyTicks = 0;
            return;
        }
        if (this.distanceToSqr(owner) > 9.0D) {
            this.getNavigation().moveTo(owner, 1.15D);
        }
        setHome(owner.blockPosition());
    }

    /** Picks up nearby dropped armor and equips it when it is strictly better than the worn piece. */
    private void scanForArmor() {
        List<ItemEntity> drops = this.level().getEntitiesOfClass(ItemEntity.class,
            this.getBoundingBox().inflate(ARMOR_SCAN_RADIUS, 2.0D, ARMOR_SCAN_RADIUS),
            e -> e.isAlive() && !e.hasPickUpDelay() && e.getItem().getItem() instanceof ArmorItem);
        for (ItemEntity drop : drops) {
            tryEquipArmor(drop);
        }
    }

    private void tryEquipArmor(ItemEntity drop) {
        ItemStack stack = drop.getItem();
        if (!(stack.getItem() instanceof ArmorItem armor) || stack.isEmpty()) {
            return;
        }
        EquipmentSlot slot = armor.getEquipmentSlot();
        if (!isArmorSlot(slot)) {
            return;
        }
        ItemStack current = this.getItemBySlot(slot);
        double currentScore = armorScore(current);
        double candidateScore = armorScore(stack);
        if (!SoldierRules.isArmorUpgrade(currentScore, candidateScore)) {
            return;
        }
        ItemStack equipped = stack.copy();
        equipped.setCount(1);
        ItemStack previous = current.copy();
        this.setItemSlot(slot, equipped);
        stack.shrink(1);
        if (stack.isEmpty()) {
            drop.discard();
        } else {
            drop.setItem(stack);
        }
        if (!previous.isEmpty()) {
            this.spawnAtLocation(previous, 0.5F);
        }
        this.playSound(net.minecraft.sounds.SoundEvents.ITEM_PICKUP, 0.4F, 1.2F);
    }

    private static boolean isArmorSlot(EquipmentSlot slot) {
        for (EquipmentSlot s : ARMOR_SLOTS) {
            if (s == slot) {
                return true;
            }
        }
        return false;
    }

    public static double armorScore(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof ArmorItem armor)) {
            return 0.0D;
        }
        return SoldierRules.armorScore(armor.getDefense(), armor.getToughness());
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (home != null) {
            tag.putLong(HOME_TAG, home.asLong());
        }
        if (rallyOwner != null && rallyTicks > 0) {
            tag.putUUID(RALLY_OWNER_TAG, rallyOwner);
            tag.putInt("CoreCraftRallyTicks", rallyTicks);
        }
        tag.putBoolean("CoreCraftShieldBlocking", shieldBlocking);
        tag.putInt("CoreCraftShieldTimerTicks", shieldTimerTicks);
        tag.putInt("CoreCraftShieldNextBlockTicks", shieldNextBlockTicks);
        tag.putInt("CoreCraftShieldBlockTicks", shieldBlockTicks);
        tag.putInt("CoreCraftShieldBlockDurationTicks", shieldBlockDurationTicks);
        if (Double.isFinite(shieldOriginalMovementSpeed)) {
            tag.putDouble("CoreCraftShieldOriginalMovementSpeed", shieldOriginalMovementSpeed);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(HOME_TAG)) {
            this.home = BlockPos.of(tag.getLong(HOME_TAG));
            applyRestriction();
        }
        if (tag.hasUUID(RALLY_OWNER_TAG)) {
            this.rallyOwner = tag.getUUID(RALLY_OWNER_TAG);
            this.rallyTicks = Math.max(0, tag.getInt("CoreCraftRallyTicks"));
        }
        this.shieldBlocking = tag.getBoolean("CoreCraftShieldBlocking");
        this.shieldTimerTicks = Math.max(0, tag.getInt("CoreCraftShieldTimerTicks"));
        this.shieldNextBlockTicks = tag.getInt("CoreCraftShieldNextBlockTicks");
        this.shieldBlockTicks = Math.max(0, tag.getInt("CoreCraftShieldBlockTicks"));
        this.shieldBlockDurationTicks = Math.max(0, tag.getInt("CoreCraftShieldBlockDurationTicks"));
        this.shieldOriginalMovementSpeed = tag.contains("CoreCraftShieldOriginalMovementSpeed")
            ? tag.getDouble("CoreCraftShieldOriginalMovementSpeed") : Double.NaN;
        // Re-apply configured baseline attributes before restoring the saved shield slowdown.
        applyConfiguredStats();
        if (this.shieldBlocking) {
            AttributeInstance movement = this.getAttribute(Attributes.MOVEMENT_SPEED);
            if (Double.isFinite(this.shieldOriginalMovementSpeed) && movement != null) {
                movement.setBaseValue(0.115D);
            } else {
                this.shieldBlocking = false;
                this.shieldOriginalMovementSpeed = Double.NaN;
            }
        }
    }
}
