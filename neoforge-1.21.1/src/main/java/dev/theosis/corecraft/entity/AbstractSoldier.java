package dev.theosis.corecraft.entity;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.theosis.corecraft.config.CoreCraftConfig;
import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.ListTag;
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
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.UUID;

/**
 * Shared soldier behavior: guards and patrols around a persistent home position, retaliates
 * when hurt (alerting nearby soldiers), optionally engages hostile monsters, and applies the
 * configurable combat scaling from {@link CoreCraftConfig}.
 */
public abstract class AbstractSoldier extends PathfinderMob implements RangedAttackMob, BedrockVariantSubject, BedrockFamilySubject, BedrockEntityEventSubject {
    public static final double BASE_HEALTH = 24.0D;
    public static final double BASE_SPEED = 0.28D;
    public static final double BASE_DAMAGE = 4.0D;
    public static final double BASE_FOLLOW_RANGE = 24.0D;
    private static final String HOME_TAG = "CoreCraftHome";
    private static final String RALLY_OWNER_TAG = "CoreCraftRallyOwner";
    private static final String BEDROCK_EQUIPMENT_ROLE_TAG = "CoreCraftBedrockEquipmentRole";
    private static final String ROLE_NO_WEAPON = "no_weapon";
    private static final String ROLE_ARCHER = "archer";
    private static final String ROLE_SWORDSMAN = "swordsman";
    private static final String ROLE_SWORDSMAN_SPEAR = "swordsman_spear";
    private static final int ARMOR_SCAN_INTERVAL = 20;
    private static final double ARMOR_SCAN_RADIUS = 6.0D;
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private BlockPos home;
    private UUID rallyOwner;
    private int rallyTicks;
    private int armorScanCooldown;
    private String bedrockEquipmentRole = "";
    private boolean shieldBlocking;
    private int shieldTimerTicks;
    private int shieldNextBlockTicks = -1;
    private int shieldBlockTicks;
    private int shieldBlockDurationTicks;
    private double shieldOriginalMovementSpeed = Double.NaN;

    private static final String BEDROCK_GROUPS_TAG = "CoreCraftBedrockGroups";
    private static final String BEDROCK_PROPERTIES_TAG = "CoreCraftBedrockProperties";
    private final Set<String> bedrockComponentGroups = new LinkedHashSet<>();
    private final CompoundTag bedrockProperties = new CompoundTag();

    @Override
    public final Entity getBedrockEntity() {
        return this;
    }

    @Override
    public final String getBedrockEntityId() {
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType());
        return key == null ? "" : key.toString();
    }

    @Override
    public final Set<String> getBedrockComponentGroups() {
        return java.util.Collections.unmodifiableSet(this.bedrockComponentGroups);
    }

    @Override
    public final Set<String> getBedrockComponentIds() {
        Set<String> componentIds = new java.util.LinkedHashSet<>(
            BedrockEntityEventRegistry.getRootComponentKeys(getBedrockEntityId()));
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(getBedrockEntityId(), groupId);
            if (group != null && group.isJsonObject()) {
                componentIds.addAll(group.getAsJsonObject().keySet());
            }
        }
        return java.util.Collections.unmodifiableSet(componentIds);
    }

    @Override
    public final boolean hasBedrockComponentGroup(String groupId) {
        return groupId != null && this.bedrockComponentGroups.contains(groupId);
    }

    @Override
    public final boolean addBedrockComponentGroup(String groupId) {
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("Bedrock component-group identifiers must not be blank");
        }
        return this.bedrockComponentGroups.add(groupId);
    }

    @Override
    public final boolean removeBedrockComponentGroup(String groupId) {
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("Bedrock component-group identifiers must not be blank");
        }
        return this.bedrockComponentGroups.remove(groupId);
    }

    @Override
    public final void setBedrockProperty(String propertyId, Tag value) {
        if (propertyId == null || propertyId.isBlank() || value == null) {
            throw new IllegalArgumentException("Bedrock properties require a non-blank id and value");
        }
        this.bedrockProperties.put(propertyId, value.copy());
    }

    @Override
    public final Tag getBedrockProperty(String propertyId) {
        if (propertyId == null || propertyId.isBlank()) return null;
        Tag value = this.bedrockProperties.get(propertyId);
        return value == null ? null : value.copy();
    }

    public final boolean removeBedrockProperty(String propertyId) {
        if (propertyId == null || propertyId.isBlank() || !this.bedrockProperties.contains(propertyId)) return false;
        this.bedrockProperties.remove(propertyId);
        return true;
    }

    @Override
    public final Set<String> getBedrockFamilies() {
        Set<String> families = new java.util.LinkedHashSet<>();
        JsonElement rootTypeFamily = BedrockEntityEventRegistry.getRootComponent(
            getBedrockEntityId(), "minecraft:type_family");
        if (rootTypeFamily != null) {
            JsonObject rootComponents = new JsonObject();
            rootComponents.add("minecraft:type_family", rootTypeFamily);
            CoreCraftEntity.collectBedrockFamilies(families, rootComponents);
        }
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(getBedrockEntityId(), groupId);
            CoreCraftEntity.collectBedrockFamilies(families, group);
        }
        return java.util.Collections.unmodifiableSet(families);
    }

    @Override
    public final Integer getBedrockVariant() {
        return getBedrockIntegerComponent("minecraft:variant");
    }

    @Override
    public final Integer getBedrockSkinId() {
        return getBedrockIntegerComponent("minecraft:skin_id");
    }

    @Override
    public final Integer getBedrockMarkVariant() {
        return getBedrockIntegerComponent("minecraft:mark_variant");
    }

    private Integer getBedrockIntegerComponent(String componentId) {
        List<JsonElement> activeGroupComponents = new ArrayList<>();
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(getBedrockEntityId(), groupId);
            if (group != null) activeGroupComponents.add(group);
        }
        JsonElement rootComponent = BedrockEntityEventRegistry.getRootComponent(
            getBedrockEntityId(), componentId);
        return CoreCraftEntity.resolveBedrockIntegerComponent(
            rootComponent, activeGroupComponents, componentId);
    }

    public final BedrockEntityEventRuntime.ExecutionResult triggerBedrockEvent(String eventName) {
        return triggerBedrockEvent(eventName, null);
    }

    public final BedrockEntityEventRuntime.ExecutionResult triggerBedrockEvent(String eventName, Entity other) {
        if (this.level().isClientSide || eventName == null || eventName.isBlank()) {
            return new BedrockEntityEventRuntime.ExecutionResult(0, 1);
        }
        JsonElement action = BedrockEntityEventRegistry.getEventAction(getBedrockEntityId(), eventName);
        return action == null
            ? new BedrockEntityEventRuntime.ExecutionResult(0, 1)
            : BedrockEntityEventRuntime.execute(this, other, action);
    }

    private JsonObject getActiveBedrockMoveOutdoorsOptions() {
        JsonElement behavior = BedrockEntityEventRegistry.getRootComponent(
            getBedrockEntityId(), "minecraft:behavior.move_outdoors");
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(getBedrockEntityId(), groupId);
            if (group == null || !group.isJsonObject()) continue;
            JsonElement groupBehavior = group.getAsJsonObject().get("minecraft:behavior.move_outdoors");
            if (groupBehavior != null) behavior = groupBehavior;
        }
        return behavior != null && behavior.isJsonObject() ? behavior.getAsJsonObject() : null;
    }


    private JsonObject getActiveBedrockMoveIndoorsOptions() {
        JsonElement behavior = BedrockEntityEventRegistry.getRootComponent(
            getBedrockEntityId(), "minecraft:behavior.move_indoors");
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(getBedrockEntityId(), groupId);
            if (group == null || !group.isJsonObject()) continue;
            JsonElement groupBehavior = group.getAsJsonObject().get("minecraft:behavior.move_indoors");
            if (groupBehavior != null) behavior = groupBehavior;
        }
        return behavior != null && behavior.isJsonObject() ? behavior.getAsJsonObject() : null;
    }


    private int getBedrockMoveIndoorsPriority() {
        // registerGoals() can run from the superclass constructor, before this
        // class's component-group collection has been initialized. Read only the
        // immutable root source payload here; group options remain dynamic in the supplier.
        JsonElement behavior = BedrockEntityEventRegistry.getRootComponent(
            getBedrockEntityId(), "minecraft:behavior.move_indoors");
        if (behavior == null || !behavior.isJsonObject()) return 2;
        JsonObject options = behavior.getAsJsonObject();
        if (!options.has("priority")) return 2;
        JsonElement priority = options.get("priority");
        if (priority == null || !priority.isJsonPrimitive()
            || !priority.getAsJsonPrimitive().isNumber()) return 2;
        try {
            int value = priority.getAsInt();
            return value >= 0 && value <= 100 ? value : 2;
        } catch (RuntimeException ignored) {
            return 2;
        }
    }

    final boolean hasActiveBedrockMoveIndoorsBehavior() {
        return getActiveBedrockMoveIndoorsOptions() != null;
    }


    /** Observable combat state used by runtime GameTests and debugging. */
    public final boolean isShieldBlocking() {
        return this.shieldBlocking;
    }

    /** Sets the source equipment role when a soldier is recruited or equips its first weapon. */
    public final void setBedrockEquipmentRole(ItemStack weapon) {
        if (weapon == null || weapon.isEmpty()) {
            this.bedrockEquipmentRole = ROLE_NO_WEAPON;
            return;
        }
        var itemId = BuiltInRegistries.ITEM.getKey(weapon.getItem());
        this.bedrockEquipmentRole = SoldierRules.equipmentRoleForWeapon(itemId == null ? null : itemId.toString());
    }

    /** Current Bedrock equipment group, exposed for runtime tests and diagnostics. */
    public final String getBedrockEquipmentRole() {
        ensureBedrockEquipmentRole();
        return this.bedrockEquipmentRole;
    }

    /** On-demand equipment diagnostics for deterministic GameTests and support reports. */
    public final String getBedrockEquipmentDebugState() {
        ensureBedrockEquipmentRole();
        var entityKey = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType());
        String entityId = entityKey == null ? "unknown" : entityKey.toString();
        java.util.Map<String, Integer> preferences =
            readEquipmentPreferences(getEffectiveBedrockEquipmentShareables(entityId));
        List<String> nearby = this.level().getEntitiesOfClass(ItemEntity.class,
            this.getBoundingBox().inflate(ARMOR_SCAN_RADIUS, 2.0D, ARMOR_SCAN_RADIUS),
            drop -> drop.isAlive() && !drop.getItem().isEmpty()).stream()
            .map(drop -> {
                var key = BuiltInRegistries.ITEM.getKey(drop.getItem().getItem());
                String id = key == null ? "unknown" : key.toString();
                return id + " x" + drop.getItem().getCount()
                    + " priority=" + preferences.get(id)
                    + " slot=" + equipmentSlotFor(drop.getItem(), id)
                    + " pickupDelay=" + drop.hasPickUpDelay();
            }).toList();
        return "role=" + this.bedrockEquipmentRole
            + ", preferences=" + preferences
            + ", head=" + this.getItemBySlot(EquipmentSlot.HEAD)
            + ", offhand=" + this.getOffhandItem()
            + ", nearby=" + nearby;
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

    final String getBedrockMoveOutdoorsDebugState() {
        for (var wrapped : this.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof BedrockMoveOutdoorsGoal moveOutdoors) {
                return moveOutdoors.getDebugState();
            }
        }
        return "move-outdoors-goal-not-registered";
    }

    final net.minecraft.core.BlockPos getBedrockMoveOutdoorsLastSelectedDestination() {
        for (var wrapped : this.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof BedrockMoveOutdoorsGoal moveOutdoors) {
                return moveOutdoors.getLastSelectedDestination();
            }
        }
        return null;
    }


    final String getBedrockMoveIndoorsDebugState() {
        for (var wrapped : this.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof BedrockDedicatedMoveIndoorsGoal moveIndoors) {
                return moveIndoors.getDebugState();
            }
        }
        return "move-indoors-goal-not-registered";
    }

    final BlockPos getBedrockMoveIndoorsLastSelectedDestination() {
        for (var wrapped : this.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof BedrockDedicatedMoveIndoorsGoal moveIndoors) {
                return moveIndoors.getLastSelectedDestination();
            }
        }
        return null;
    }
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2,
            new BedrockMoveOutdoorsGoal(this, this::getActiveBedrockMoveOutdoorsOptions));
        this.goalSelector.addGoal(getBedrockMoveIndoorsPriority(),
            new BedrockDedicatedMoveIndoorsGoal(this, this::getActiveBedrockMoveIndoorsOptions));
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
            if (!scanForBedrockEquipment()) {
                scanForArmor();
            }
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

    /**
     * Applies the AdvancedSoldier source's active shareables list to dropped equipment.
     * Unsupported tag/wildcard/crafting entries fail closed; one exact item is equipped
     * per scan, and displaced equipment is returned to the world rather than discarded.
     *
     * @return true when this entity has a source equip_item profile (even if no supported
     *         shareables are active), preventing the legacy armor heuristic from bypassing it.
     */
    private boolean scanForBedrockEquipment() {
        var entityKey = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType());
        if (entityKey == null) {
            return false;
        }
        String entityId = entityKey.toString();
        if (BedrockEntityEventRegistry.getRootComponent(entityId, "minecraft:behavior.equip_item") == null) {
            return false;
        }

        ensureBedrockEquipmentRole();
        JsonObject shareables = getEffectiveBedrockEquipmentShareables(entityId);
        if (shareables == null) {
            return true;
        }
        java.util.Map<String, Integer> preferences = readEquipmentPreferences(shareables);
        if (preferences.isEmpty()) {
            return true;
        }

        List<ItemEntity> drops = this.level().getEntitiesOfClass(ItemEntity.class,
            this.getBoundingBox().inflate(ARMOR_SCAN_RADIUS, 2.0D, ARMOR_SCAN_RADIUS),
            drop -> drop.isAlive() && !drop.hasPickUpDelay() && !drop.getItem().isEmpty());

        ItemEntity bestDrop = null;
        EquipmentSlot bestSlot = null;
        int bestPriority = Integer.MAX_VALUE;
        double bestDistance = Double.MAX_VALUE;
        for (ItemEntity drop : drops) {
            ItemStack candidate = drop.getItem();
            var itemKey = BuiltInRegistries.ITEM.getKey(candidate.getItem());
            if (itemKey == null) {
                continue;
            }
            Integer priority = preferences.get(itemKey.toString());
            if (priority == null) {
                continue;
            }
            EquipmentSlot slot = equipmentSlotFor(candidate, itemKey.toString());
            if (slot == null || !canReplaceWithSourcePreference(slot, candidate, priority, preferences)) {
                continue;
            }
            double distance = this.distanceToSqr(drop);
            if (priority < bestPriority || (priority == bestPriority && distance < bestDistance)) {
                bestDrop = drop;
                bestSlot = slot;
                bestPriority = priority;
                bestDistance = distance;
            }
        }

        if (bestDrop == null || bestSlot == null) {
            return true;
        }

        ItemStack sourceStack = bestDrop.getItem();
        ItemStack equipped = sourceStack.copy();
        equipped.setCount(1);
        ItemStack previous = this.getItemBySlot(bestSlot).copy();
        this.setItemSlot(bestSlot, equipped);
        sourceStack.shrink(1);
        if (sourceStack.isEmpty()) {
            bestDrop.discard();
        } else {
            bestDrop.setItem(sourceStack);
        }
        if (!previous.isEmpty()) {
            this.spawnAtLocation(previous, 0.5F);
        }
        if (bestSlot == EquipmentSlot.MAINHAND) {
            setBedrockEquipmentRole(equipped);
        }
        this.playSound(net.minecraft.sounds.SoundEvents.ITEM_PICKUP, 0.4F, 1.2F);
        return true;
    }

    private void ensureBedrockEquipmentRole() {
        if (this.bedrockEquipmentRole != null && !this.bedrockEquipmentRole.isBlank()) {
            return;
        }
        ItemStack held = this.getMainHandItem();
        if (held.isEmpty()) {
            this.bedrockEquipmentRole = ROLE_NO_WEAPON;
            return;
        }
        var itemKey = BuiltInRegistries.ITEM.getKey(held.getItem());
        String inferred = SoldierRules.equipmentRoleForWeapon(itemKey == null ? null : itemKey.toString());
        this.bedrockEquipmentRole = ROLE_NO_WEAPON.equals(inferred) ? ROLE_NO_WEAPON : inferred;
    }

    private JsonObject getEffectiveBedrockEquipmentShareables(String entityId) {
        JsonElement root = BedrockEntityEventRegistry.getRootComponent(entityId, "minecraft:shareables");
        JsonObject effective = root != null && root.isJsonObject()
            ? root.getAsJsonObject().deepCopy() : new JsonObject();
        com.google.gson.JsonArray mergedItems = new com.google.gson.JsonArray();
        JsonElement rootItems = effective.get("items");
        if (rootItems != null && rootItems.isJsonArray()) {
            rootItems.getAsJsonArray().forEach(item -> mergedItems.add(item.deepCopy()));
        }
        for (String groupId : bedrockEquipmentGroups()) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (group == null || !group.isJsonObject()) {
                continue;
            }
            JsonElement shareables = group.getAsJsonObject().get("minecraft:shareables");
            if (shareables == null || !shareables.isJsonObject()) {
                continue;
            }
            JsonObject groupShareables = shareables.getAsJsonObject();
            for (var entry : groupShareables.entrySet()) {
                if ("items".equals(entry.getKey())) {
                    if (entry.getValue().isJsonArray()) {
                        entry.getValue().getAsJsonArray().forEach(item -> mergedItems.add(item.deepCopy()));
                    }
                } else {
                    effective.add(entry.getKey(), entry.getValue().deepCopy());
                }
            }
        }
        if (mergedItems.size() > 0) {
            effective.add("items", mergedItems);
        }
        return effective;
    }

    private List<String> bedrockEquipmentGroups() {
        return switch (this.bedrockEquipmentRole) {
            case ROLE_ARCHER -> List.of("can_pickup_armor");
            case ROLE_SWORDSMAN -> List.of("can_pickup_armor", "swordsman_pickup");
            case ROLE_SWORDSMAN_SPEAR -> List.of("can_pickup_armor");
            default -> List.of("no_weapon");
        };
    }

    private static java.util.Map<String, Integer> readEquipmentPreferences(JsonObject shareables) {
        // Ignore the catch-all all_items bucket. Preserve first-match order: Bedrock shareables entries shadow later duplicates.
        JsonElement entries = shareables.get("items");
        if (entries == null || !entries.isJsonArray()) {
            return java.util.Map.of();
        }
        java.util.Map<String, Integer> preferences = new java.util.LinkedHashMap<>();
        for (JsonElement entry : entries.getAsJsonArray()) {
            if (!entry.isJsonObject()) {
                continue;
            }
            JsonObject definition = entry.getAsJsonObject();
            if (definition.has("tags") || definition.has("craft_into")) {
                continue;
            }
            JsonElement pickupOnly = definition.get("pickup_only");
            if (pickupOnly != null && pickupOnly.isJsonPrimitive() && pickupOnly.getAsBoolean()) {
                continue;
            }
            JsonElement item = definition.get("item");
            JsonElement maxAmount = definition.get("max_amount");
            JsonElement priority = definition.get("priority");
            if (item == null || !item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()
                || maxAmount == null || !maxAmount.isJsonPrimitive()
                || priority == null || !priority.isJsonPrimitive()) {
                continue;
            }
            int maximum;
            int rank;
            try {
                maximum = maxAmount.getAsInt();
                rank = priority.getAsInt();
            } catch (NumberFormatException exception) {
                continue;
            }
            // This adapter equips into a single equipment slot; inventory storage and
            // multi-count shareables remain unsupported rather than being approximated.
            if (maximum != 1 || rank < 0) {
                continue;
            }
            String itemId = SoldierRules.javaItemIdForBedrockItem(item.getAsString());
            if (itemId != null && net.minecraft.resources.ResourceLocation.tryParse(itemId) != null) {
                preferences.putIfAbsent(itemId, rank);
            }
        }
        return preferences;
    }

    private static EquipmentSlot equipmentSlotFor(ItemStack stack, String itemId) {
        if (stack.getItem() instanceof ArmorItem armor) {
            return isArmorSlot(armor.getEquipmentSlot()) ? armor.getEquipmentSlot() : null;
        }
        if (stack.getItem() instanceof ShieldItem) {
            return EquipmentSlot.OFFHAND;
        }

        // Imported Bedrock wearable items currently register as plain Items rather
        // than ArmorItems. Preserve their source equipment slot by identifier so
        // equip_item can still place them into the correct entity equipment slot.
        String path = itemId;
        int namespaceSeparator = path.indexOf(':');
        if (namespaceSeparator >= 0) path = path.substring(namespaceSeparator + 1);
        if (path.endsWith("_helmet") || path.endsWith("_headgear")) return EquipmentSlot.HEAD;
        if (path.endsWith("_chestplate")) return EquipmentSlot.CHEST;
        if (path.endsWith("_leggings")) return EquipmentSlot.LEGS;
        if (path.endsWith("_boots")) return EquipmentSlot.FEET;

        return SoldierRules.isBuiltinWeapon(itemId) || SoldierRules.isSlingshotId(itemId)
            ? EquipmentSlot.MAINHAND : null;
    }

    private ItemStack getItemBySlotForEquipment(EquipmentSlot slot) {
        return this.getItemBySlot(slot);
    }

    private boolean canReplaceWithSourcePreference(EquipmentSlot slot, ItemStack candidate, int candidatePriority,
                                                    java.util.Map<String, Integer> preferences) {
        ItemStack current = getItemBySlotForEquipment(slot);
        if (current.isEmpty()) {
            return true;
        }
        var currentKey = BuiltInRegistries.ITEM.getKey(current.getItem());
        if (currentKey == null) {
            return false;
        }
        Integer currentPriority = preferences.get(currentKey.toString());
        if (currentPriority == null || currentKey.toString().equals(
            BuiltInRegistries.ITEM.getKey(candidate.getItem()).toString())) {
            return false;
        }
        return candidatePriority < currentPriority;
    }

    /** Picks up nearby dropped armor for soldier types without a Bedrock equip_item profile. */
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
        ListTag bedrockGroups = new ListTag();
        for (String group : this.bedrockComponentGroups) {
            bedrockGroups.add(StringTag.valueOf(group));
        }
        tag.put(BEDROCK_GROUPS_TAG, bedrockGroups);
        tag.put(BEDROCK_PROPERTIES_TAG, this.bedrockProperties.copy());
        if (home != null) {
            tag.putLong(HOME_TAG, home.asLong());
        }
        if (bedrockEquipmentRole != null && !bedrockEquipmentRole.isBlank()) {
            tag.putString(BEDROCK_EQUIPMENT_ROLE_TAG, bedrockEquipmentRole);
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
        this.bedrockComponentGroups.clear();
        ListTag bedrockGroups = tag.getList(BEDROCK_GROUPS_TAG, Tag.TAG_STRING);
        for (int index = 0; index < bedrockGroups.size(); index++) {
            String group = bedrockGroups.getString(index);
            if (!group.isBlank()) this.bedrockComponentGroups.add(group);
        }
        for (String key : Set.copyOf(this.bedrockProperties.getAllKeys())) {
            this.bedrockProperties.remove(key);
        }
        if (tag.contains(BEDROCK_PROPERTIES_TAG, Tag.TAG_COMPOUND)) {
            this.bedrockProperties.merge(tag.getCompound(BEDROCK_PROPERTIES_TAG).copy());
        }
        if (tag.contains(HOME_TAG)) {
            this.home = BlockPos.of(tag.getLong(HOME_TAG));
            applyRestriction();
        }
        this.bedrockEquipmentRole = tag.getString(BEDROCK_EQUIPMENT_ROLE_TAG);
        if (!ROLE_NO_WEAPON.equals(this.bedrockEquipmentRole)
            && !ROLE_ARCHER.equals(this.bedrockEquipmentRole)
            && !ROLE_SWORDSMAN.equals(this.bedrockEquipmentRole)
            && !ROLE_SWORDSMAN_SPEAR.equals(this.bedrockEquipmentRole)) {
            this.bedrockEquipmentRole = "";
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
