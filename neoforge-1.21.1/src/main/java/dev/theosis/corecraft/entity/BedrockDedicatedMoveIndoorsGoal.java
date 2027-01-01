package dev.theosis.corecraft.entity;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

/**
 * Bounded adapter for source-defined Bedrock move_indoors on dedicated mobs.
 * The search is deliberately limited to loaded space and validates the actual
 * path endpoint, not merely the requested candidate.
 */
final class BedrockDedicatedMoveIndoorsGoal extends Goal {
    private static final int HORIZONTAL_RADIUS = 8;
    private static final int VERTICAL_RADIUS = 3;
    private static final int MAX_CANDIDATES = 64;
    private static final int MAX_TRAVEL_TICKS = 600;
    private static final int MAX_ATTEMPTS_PER_TICK = 1;

    private final Mob mob;
    private final Supplier<JsonObject> sourceOptions;
    private final List<BlockPos> candidates = new ArrayList<>();
    private BlockPos destination;
    private BlockPos lastSelectedDestination;
    private Path destinationPath;
    private int candidateIndex;
    private int attemptsThisTick;
    private int cooldownTicks;
    private int timeoutCooldownTicks = 160;
    private int travelTicks;
    private double speedMultiplier = 0.8D;
    private boolean searchPrepared;
    private boolean completed;
    private boolean failed;
    private String lastFailureReason = "not-active";
    private String lastPathEnd = "none";

    BedrockDedicatedMoveIndoorsGoal(Mob mob, Supplier<JsonObject> sourceOptions) {
        this.mob = mob;
        this.sourceOptions = sourceOptions;
        this.setFlags(java.util.EnumSet.of(Flag.MOVE));
    }

    private boolean readSourceOptions() {
        JsonObject options = this.sourceOptions.get();
        if (options == null) return false;
        double speed = readNumber(options, "speed_multiplier", 0.8D);
        double timeoutSeconds = readNumber(options, "timeout_cooldown", 8.0D);
        if (!Double.isFinite(speed) || speed <= 0.0D || speed > 16.0D
            || !Double.isFinite(timeoutSeconds) || timeoutSeconds < 0.0D || timeoutSeconds > 120.0D) {
            this.lastFailureReason = "invalid-source-options";
            return false;
        }
        this.speedMultiplier = speed;
        this.timeoutCooldownTicks = (int) Math.ceil(timeoutSeconds * 20.0D);
        return true;
    }

    private static double readNumber(JsonObject options, String key, double fallback) {
        if (!options.has(key)) return fallback;
        var value = options.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            return Double.NaN;
        }
        try {
            return value.getAsDouble();
        } catch (RuntimeException ignored) {
            return Double.NaN;
        }
    }

    private boolean isSafeIndoorPosition(BlockPos position) {
        if (!this.mob.level().hasChunkAt(position)
            || !this.mob.level().hasChunkAt(position.below())
            || !this.mob.level().getFluidState(position).isEmpty()
            || this.mob.level().canSeeSky(position)) return false;

        BlockState floor = this.mob.level().getBlockState(position.below());
        if (!floor.isFaceSturdy(this.mob.level(), position.below(), Direction.UP)) return false;

        double halfWidth = this.mob.getBbWidth() * 0.5D;
        AABB box = new AABB(
            position.getX() + 0.5D - halfWidth, position.getY(), position.getZ() + 0.5D - halfWidth,
            position.getX() + 0.5D + halfWidth, position.getY() + this.mob.getBbHeight(),
            position.getZ() + 0.5D + halfWidth);
        return this.mob.level().noCollision(this.mob, box);
    }

    private void prepareCandidates() {
        this.lastSelectedDestination = null;
        this.lastPathEnd = "none";
        this.destination = null;
        this.destinationPath = null;
        this.candidates.clear();
        this.candidateIndex = 0;
        this.attemptsThisTick = 0;
        BlockPos origin = this.mob.blockPosition();
        for (int dy = -VERTICAL_RADIUS; dy <= VERTICAL_RADIUS; dy++) {
            for (int dx = -HORIZONTAL_RADIUS; dx <= HORIZONTAL_RADIUS; dx++) {
                for (int dz = -HORIZONTAL_RADIUS; dz <= HORIZONTAL_RADIUS; dz++) {
                    BlockPos candidate = origin.offset(dx, dy, dz);
                    if (!candidate.equals(origin) && isSafeIndoorPosition(candidate)) {
                        this.candidates.add(candidate.immutable());
                    }
                }
            }
        }
        this.candidates.sort(Comparator.comparingDouble(pos ->
            this.mob.distanceToSqr(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D)));
        if (this.candidates.size() > MAX_CANDIDATES) {
            this.candidates.subList(MAX_CANDIDATES, this.candidates.size()).clear();
        }
        this.searchPrepared = true;
    }

    private boolean findDestination() {
        if (!this.searchPrepared) prepareCandidates();
        while (this.candidateIndex < this.candidates.size()
            && this.attemptsThisTick < MAX_ATTEMPTS_PER_TICK) {
            BlockPos candidate = this.candidates.get(this.candidateIndex++);
            this.attemptsThisTick++;
            Path path = this.mob.getNavigation().createPath(candidate, 0);
            if (path == null || !path.canReach()) continue;
            Node end = path.getEndNode();
            BlockPos pathEnd = end == null ? null : new BlockPos(end.x, end.y, end.z);
            if (pathEnd == null || !isSafeIndoorPosition(pathEnd)
                || Math.abs(pathEnd.getX() - candidate.getX())
                    + Math.abs(pathEnd.getY() - candidate.getY())
                    + Math.abs(pathEnd.getZ() - candidate.getZ()) > 2) {
                this.lastPathEnd = pathEnd == null ? "missing-end-node" : "unsafe:" + pathEnd;
                continue;
            }
            this.destination = pathEnd.immutable();
            this.destinationPath = path;
            this.lastSelectedDestination = pathEnd.immutable();
            this.lastPathEnd = end.toString();
            this.lastFailureReason = "reachable-covered-endpoint";
            return true;
        }
        if (this.candidateIndex >= this.candidates.size()) {
            this.lastFailureReason = this.candidates.isEmpty()
                ? "no-loaded-covered-stand-position" : "no-safe-reachable-path-endpoint";
            this.cooldownTicks = this.timeoutCooldownTicks;
            clearSearch();
        } else {
            this.lastFailureReason = "searching-covered-position";
        }
        return false;
    }

    private void clearSearch() {
        this.candidates.clear();
        this.candidateIndex = 0;
        this.attemptsThisTick = 0;
        this.searchPrepared = false;
    }

    private boolean isAtDestination() {
        if (this.destination == null) return false;
        BlockPos current = this.mob.blockPosition();
        return this.mob.distanceToSqr(
            this.destination.getX() + 0.5D, this.destination.getY(), this.destination.getZ() + 0.5D)
            <= 2.25D && !this.mob.level().canSeeSky(current);
    }

    @Override
    public boolean canUse() {
        if (!readSourceOptions() || this.mob.isPassenger() || this.mob.isLeashed()
            || !this.mob.level().hasChunkAt(this.mob.blockPosition())
            || !this.mob.level().canSeeSky(this.mob.blockPosition())) {
            clearSearch();
            return false;
        }
        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
            return false;
        }
        this.attemptsThisTick = 0;
        return findDestination();
    }

    @Override
    public void start() {
        this.completed = false;
        this.failed = false;
        this.travelTicks = 0;
        Path path = this.destinationPath;
        this.destinationPath = null;
        if (path == null || !this.mob.getNavigation().moveTo(path, this.speedMultiplier)) {
            this.failed = true;
            this.cooldownTicks = this.timeoutCooldownTicks;
            this.lastFailureReason = "navigation-rejected-path";
        } else {
            this.lastFailureReason = "navigating-to-covered-position";
        }
    }

    @Override
    public boolean canContinueToUse() {
        if (this.completed || this.failed) return false;
        if (isAtDestination()) {
            this.completed = true;
            this.mob.getNavigation().stop();
            this.lastFailureReason = "reached-covered-position";
            return false;
        }
        if (this.mob.getNavigation().isDone() || ++this.travelTicks >= MAX_TRAVEL_TICKS) {
            this.failed = true;
            this.cooldownTicks = this.timeoutCooldownTicks;
            this.lastFailureReason = "navigation-ended-before-indoor-arrival";
            return false;
        }
        return true;
    }

    @Override
    public void tick() {
        if (isAtDestination()) {
            this.completed = true;
            this.mob.getNavigation().stop();
            this.lastFailureReason = "reached-covered-position";
        }
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
        if (!this.completed && !this.failed) {
            this.cooldownTicks = this.timeoutCooldownTicks;
            this.lastFailureReason = "goal-interrupted";
        }
        this.destination = null;
        this.destinationPath = null;
        clearSearch();
        this.travelTicks = 0;
    }

    BlockPos getLastSelectedDestination() {
        return this.lastSelectedDestination == null ? null : this.lastSelectedDestination.immutable();
    }

    String getDebugState() {
        return "destination=" + this.destination + ", lastDestination=" + this.lastSelectedDestination
            + ", pathEnd=" + this.lastPathEnd + ", cooldownTicks=" + this.cooldownTicks
            + ", travelTicks=" + this.travelTicks + ", completed=" + this.completed
            + ", failed=" + this.failed + ", reason=" + this.lastFailureReason;
    }
}
