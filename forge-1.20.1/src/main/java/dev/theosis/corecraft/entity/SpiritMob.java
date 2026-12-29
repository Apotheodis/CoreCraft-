package dev.theosis.corecraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.UUID;

/**
 * Shared source-mapped runtime for the six Bedrock spirit variants.
 *
 * These Bedrock entities use a shared non-gravity hover profile with a short-range player gaze,
 * panic response, and bounded random-hover movement. It has no target or attack
 * components, so this class deliberately does not add hostile combat behavior.
 */
public class SpiritMob extends PathfinderMob implements OwnableEntity {
    private static final String BEDROCK_OWNER_TAG = "CoreCraftBedrockOwner";
    private UUID bedrockOwnerUUID;
    public static final double BASE_HEALTH = 15.0D;
    public static final double BASE_MOVEMENT_SPEED = 0.1D;
    public static final double BASE_FLYING_SPEED = 0.1D;
    public static final double BASE_FOLLOW_RANGE = 1024.0D;

    public static final int HOVER_INTERVAL_TICKS = 1;
    public static final int HOVER_XZ_DISTANCE = 8;
    public static final int HOVER_Y_DISTANCE = 8;
    public static final int MIN_HOVER_HEIGHT = 1;
    public static final int MAX_HOVER_HEIGHT = 4;
    public static final int HOVER_Y_OFFSET = -1;
    public static final boolean AVOID_WATER = true;

    public SpiritMob(EntityType<? extends SpiritMob> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
        this.setNoGravity(true);
    }

    @Override
    public final UUID getOwnerUUID() {
        return this.bedrockOwnerUUID;
    }

    /** Sets the source-backed owner reference used by Bedrock owner filters. */
    public final void setBedrockOwnerUUID(UUID ownerUUID) {
        this.bedrockOwnerUUID = ownerUUID;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.bedrockOwnerUUID != null) {
            tag.putUUID(BEDROCK_OWNER_TAG, this.bedrockOwnerUUID);
        } else {
            tag.remove(BEDROCK_OWNER_TAG);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.bedrockOwnerUUID = tag.hasUUID(BEDROCK_OWNER_TAG)
            ? tag.getUUID(BEDROCK_OWNER_TAG) : null;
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
        this.goalSelector.addGoal(7, new FloatGoal(this));
        this.goalSelector.addGoal(1, new PanicGoal(this, 2.0D));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 6.0F, 0.02F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.goalSelector.addGoal(9, new RandomHoverGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        // Keep the Bedrock no-gravity component authoritative after entity loading.
        if (!this.isNoGravity()) {
            this.setNoGravity(true);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, BASE_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, BASE_MOVEMENT_SPEED)
            .add(Attributes.FLYING_SPEED, BASE_FLYING_SPEED)
            .add(Attributes.FOLLOW_RANGE, BASE_FOLLOW_RANGE);
    }

    /**
     * Bounded adapter for Bedrock minecraft:behavior.random_hover. Candidates
     * stay within the source x/z and y search bounds; the height interval and
     * y-offset bias the spirit slightly upward rather than making it walk.
     */
    private static final class RandomHoverGoal extends Goal {
        private final SpiritMob spirit;
        private Vec3 destination;

        private RandomHoverGoal(SpiritMob spirit) {
            this.spirit = spirit;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!this.spirit.getNavigation().isDone()
                || this.spirit.getRandom().nextInt(HOVER_INTERVAL_TICKS) != 0) {
                return false;
            }

            for (int attempt = 0; attempt < 10; attempt++) {
                var random = this.spirit.getRandom();
                double dx = (random.nextDouble() * 2.0D - 1.0D) * HOVER_XZ_DISTANCE;
                double dz = (random.nextDouble() * 2.0D - 1.0D) * HOVER_XZ_DISTANCE;
                int verticalSearch = random.nextInt(HOVER_Y_DISTANCE * 2 + 1) - HOVER_Y_DISTANCE;
                int hoverHeight = MIN_HOVER_HEIGHT + random.nextInt(MAX_HOVER_HEIGHT - MIN_HOVER_HEIGHT + 1);
                double dy = verticalSearch + hoverHeight + HOVER_Y_OFFSET;

                AABB destinationBounds = this.spirit.getBoundingBox().move(dx, dy, dz);
                if (!this.spirit.level().noCollision(this.spirit, destinationBounds)) {
                    continue;
                }

                BlockPos destinationBlock = BlockPos.containing(
                    this.spirit.getX() + dx,
                    this.spirit.getY() + dy,
                    this.spirit.getZ() + dz
                );
                if (AVOID_WATER && !this.spirit.level().getFluidState(destinationBlock).isEmpty()) {
                    continue;
                }
                this.destination = Vec3.atBottomCenterOf(destinationBlock);
                return true;
            }
            return false;
        }

        @Override
        public void start() {
            if (this.destination != null) {
                this.spirit.getNavigation().moveTo(
                    this.destination.x,
                    this.destination.y,
                    this.destination.z,
                    1.0D
                );
            }
        }

        @Override
        public boolean canContinueToUse() {
            return this.destination != null
                && this.spirit.isAlive()
                && !this.spirit.getNavigation().isDone();
        }

        @Override
        public void stop() {
            this.spirit.getNavigation().stop();
            this.destination = null;
        }
    }
}
