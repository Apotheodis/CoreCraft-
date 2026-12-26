package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.config.CoreCraftConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Shared soldier behavior: guards and patrols around a persistent home position, retaliates
 * when hurt (alerting nearby soldiers), optionally engages hostile monsters, and applies the
 * configurable combat scaling from {@link CoreCraftConfig}.
 */
public abstract class AbstractSoldier extends PathfinderMob {
    public static final double BASE_HEALTH = 24.0D;
    public static final double BASE_SPEED = 0.28D;
    public static final double BASE_DAMAGE = 4.0D;
    public static final double BASE_FOLLOW_RANGE = 24.0D;
    private static final String HOME_TAG = "CoreCraftHome";

    private BlockPos home;

    protected AbstractSoldier(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1D, true));
        this.goalSelector.addGoal(3, new MoveTowardsRestrictionGoal(this, 0.9D));
        this.goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.7D));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, AbstractSoldier.class).setAlertOthers());
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false,
            target -> CoreCraftConfig.get().soldierGuardHostiles));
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
        if (!this.level().isClientSide && home == null) {
            setHome(this.blockPosition());
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (home != null) {
            tag.putLong(HOME_TAG, home.asLong());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(HOME_TAG)) {
            this.home = BlockPos.of(tag.getLong(HOME_TAG));
            applyRestriction();
        }
        applyConfiguredStats();
    }
}
