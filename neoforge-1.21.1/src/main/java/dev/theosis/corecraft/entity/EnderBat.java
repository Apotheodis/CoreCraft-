package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.registry.EntityRegistry;
import dev.theosis.corecraft.systems.EnderBatRules;
import mod.azure.azurelib.common.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.common.animation.play_behavior.AzPlayBehaviors;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Dedicated runtime for the source Ender Bat. The source definition makes it
 * fire-immune, gravity-free, mobile in flight, and hostile to players,
 * iron golems, and wandering traders within its 30-block attack range.
 */
public final class EnderBat extends PathfinderMob implements RangedAttackMob {
    private static final int WANDER_XZ_RANGE = 8;
    private static final int WANDER_Y_RANGE = 7;
    private static final int WANDER_Y_OFFSET = -5;

    private int pendingShotTicks;
    private LivingEntity pendingShotTarget;
    private boolean deadGroupActive;
    private int deadGroupTicks;

    public EnderBat(EntityType<? extends EnderBat> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
        this.setNoGravity(true);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(false);
        navigation.setCanPassDoors(false);
        return navigation;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1,
            new RangedAttackGoal(this, 1.0D, EnderBatRules.ATTACK_INTERVAL_TICKS, EnderBatRules.ATTACK_RADIUS));
        this.goalSelector.addGoal(2, new FloatWanderGoal(this));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 6.0F, 0.02F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        // The Bedrock target filter is an explicit family allowlist. Use a
        // dedicated goal so loader-specific TargetingConditions defaults cannot
        // silently reject a listed family such as WanderingTrader.
        this.targetSelector.addGoal(3, new SourceTargetGoal(this));
    }

    @Override
    public void performRangedAttack(LivingEntity target, float distanceFactor) {
        if (this.level().isClientSide || this.deadGroupActive || this.isNoAi()
            || this.isDeadOrDying() || target == null || !target.isAlive()
            || this.pendingShotTicks > 0) {
            return;
        }

        // The source shoot clip has a one-second particle/spawn cue. Trigger the
        // exact Bedrock clip and release the matching orb at that cue, not at wind-up.
        this.pendingShotTarget = target;
        this.pendingShotTicks = EnderBatRules.ATTACK_CHARGE_TICKS;
        AzCommand.create("base_controller", EnderBatRules.SHOOT_ANIMATION, AzPlayBehaviors.PLAY_ONCE)
            .sendForEntity(this);
    }

    private void releaseChargedShot() {
        LivingEntity target = this.pendingShotTarget;
        this.pendingShotTarget = null;
        if (target == null || !target.isAlive() || this.deadGroupActive
            || this.isNoAi() || this.isDeadOrDying()) {
            return;
        }

        EnderBatProjectile projectile = new EnderBatProjectile(
            EntityRegistry.ENDER_BAT_PROJECTILE.get(), this.level()
        );
        projectile.launchFrom(this, target);
        this.level().addFreshEntity(projectile);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // The alive component group explicitly suppresses fall damage.
        if (source.is(DamageTypeTags.IS_FALL)) {
            return false;
        }
        // The Bedrock health component has min=1. Clamp incoming damage before
        // vanilla can kill the entity, then enter the non-lethal dead group at one.
        if (this.deadGroupActive || this.isDeadOrDying() || !(amount > 0.0F)) {
            return false;
        }
        float damageCap = Math.max(0.0F, this.getHealth() - EnderBatRules.DEATH_HEALTH_THRESHOLD);
        if (damageCap <= 0.0F) {
            if (!this.level().isClientSide) {
                enterDeadGroup();
            }
            return false;
        }
        float appliedDamage = Math.min(amount, damageCap);
        boolean accepted = super.hurt(source, appliedDamage);
        if (accepted && !this.level().isClientSide
            && this.getHealth() <= EnderBatRules.DEATH_HEALTH_THRESHOLD) {
            enterDeadGroup();
        }
        return accepted;
    }

    private void enterDeadGroup() {
        if (this.deadGroupActive || this.isDeadOrDying()) {
            return;
        }
        this.deadGroupActive = true;
        this.deadGroupTicks = 0;
        this.setNoAi(true);
        this.setTarget(null);
        this.getNavigation().stop();
        // Bedrock's dead group restores normal gravity but keeps health at its one-point minimum.
        this.setNoGravity(false);
        this.pendingShotTicks = 0;
        this.pendingShotTarget = null;
        this.setHealth(EnderBatRules.DEATH_HEALTH_THRESHOLD);
        // Play the source's one-second, hold-on-last-frame death clip without invoking vanilla death/loot.
        AzCommand.create("base_controller", EnderBatRules.DEATH_ANIMATION, AzPlayBehaviors.HOLD_ON_LAST_FRAME)
            .sendForEntity(this);
    }

    @Override
    public void tick() {
        if (!this.level().isClientSide && !this.deadGroupActive && this.pendingShotTicks > 0) {
            this.pendingShotTicks--;
            if (this.pendingShotTicks == 0) {
                releaseChargedShot();
            }
        }
        if (!this.level().isClientSide && !this.deadGroupActive
            && !this.isDeadOrDying()
            && this.getHealth() <= EnderBatRules.DEATH_HEALTH_THRESHOLD) {
            enterDeadGroup();
        }
        boolean removeAfterTick = false;
        if (this.deadGroupActive || this.isNoAi()) {
            this.setNoAi(true);
            this.setTarget(null);
            this.getNavigation().stop();
            this.setNoGravity(false);
            if (!this.level().isClientSide && this.deadGroupActive) {
                removeAfterTick = ++this.deadGroupTicks >= EnderBatRules.DEATH_REMOVE_TICKS;
            }
        } else if (this.isDeadOrDying()) {
            this.setNoGravity(false);
        } else {
            this.setNoGravity(true);
        }
        super.tick();
        if (removeAfterTick) {
            this.discard();
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, EnderBatRules.MAX_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, EnderBatRules.MOVEMENT_SPEED)
            .add(Attributes.FLYING_SPEED, EnderBatRules.FLYING_SPEED)
            .add(Attributes.FOLLOW_RANGE, EnderBatRules.FOLLOW_RANGE);
    }

    /**
     * Source target allowlist: players, iron golems and wandering traders.
     * The goal performs its own source-family check and nearest-distance
     * selection instead of relying on loader-version-specific target defaults.
     */
    private static final class SourceTargetGoal extends Goal {
        private final EnderBat bat;
        private LivingEntity selectedTarget;

        private SourceTargetGoal(EnderBat bat) {
            this.bat = bat;
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        private boolean isValidSourceTarget(LivingEntity target) {
            if (target == null || target == this.bat || !target.isAlive()) return false;
            double range = this.bat.getAttributeValue(Attributes.FOLLOW_RANGE);
            if (this.bat.distanceToSqr(target) > range * range) return false;
            return EnderBatRules.isValidTarget(
                target instanceof Player,
                target instanceof IronGolem,
                target instanceof WanderingTrader
            );
        }

        @Override
        public boolean canUse() {
            if (this.bat.isNoAi() || this.bat.deadGroupActive || !this.bat.isAlive()) {
                return false;
            }
            LivingEntity current = this.bat.getTarget();
            if (this.isValidSourceTarget(current)) return false;
            if (current != null) this.bat.setTarget(null);

            double range = this.bat.getAttributeValue(Attributes.FOLLOW_RANGE);
            AABB bounds = this.bat.getBoundingBox().inflate(range);
            this.selectedTarget = this.bat.level().getEntitiesOfClass(
                LivingEntity.class, bounds, this::isValidSourceTarget
            ).stream().min(java.util.Comparator.comparingDouble(this.bat::distanceToSqr))
                .orElse(null);
            return this.selectedTarget != null;
        }

        @Override
        public boolean canContinueToUse() {
            return this.isValidSourceTarget(this.selectedTarget)
                && this.bat.getTarget() == this.selectedTarget;
        }

        @Override
        public void start() {
            this.bat.setTarget(this.selectedTarget);
        }

        @Override
        public void stop() {
            if (this.bat.getTarget() == this.selectedTarget) {
                this.bat.setTarget(null);
            }
            this.selectedTarget = null;
        }
    }

    /**
     * Source minecraft:behavior.float_wander uses a downward-biased vertical
     * search (y_dist=7, y_offset=-5). This bounded goal keeps destinations
     * reachable and prevents the generic walking fallback.
     */
    private static final class FloatWanderGoal extends Goal {
        private final EnderBat bat;
        private Vec3 destination;

        private FloatWanderGoal(EnderBat bat) {
            this.bat = bat;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!this.bat.getNavigation().isDone() || this.bat.getRandom().nextInt(5) != 0) {
                return false;
            }
            for (int attempt = 0; attempt < 10; attempt++) {
                var random = this.bat.getRandom();
                double dx = (random.nextDouble() * 2.0D - 1.0D) * WANDER_XZ_RANGE;
                double dz = (random.nextDouble() * 2.0D - 1.0D) * WANDER_XZ_RANGE;
                int dy = random.nextInt(WANDER_Y_RANGE * 2 + 1) - WANDER_Y_RANGE + WANDER_Y_OFFSET;
                AABB bounds = this.bat.getBoundingBox().move(dx, dy, dz);
                if (!this.bat.level().noCollision(this.bat, bounds)) {
                    continue;
                }
                BlockPos block = BlockPos.containing(
                    this.bat.getX() + dx, this.bat.getY() + dy, this.bat.getZ() + dz
                );
                this.destination = Vec3.atBottomCenterOf(block);
                return true;
            }
            return false;
        }

        @Override
        public void start() {
            if (this.destination != null) {
                this.bat.getNavigation().moveTo(
                    this.destination.x, this.destination.y, this.destination.z, 1.0D
                );
            }
        }

        @Override
        public boolean canContinueToUse() {
            return this.destination != null && this.bat.isAlive()
                && !this.bat.getNavigation().isDone();
        }

        @Override
        public void stop() {
            this.bat.getNavigation().stop();
            this.destination = null;
        }
    }
}
