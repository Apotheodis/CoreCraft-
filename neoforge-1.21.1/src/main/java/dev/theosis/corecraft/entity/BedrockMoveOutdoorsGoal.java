package dev.theosis.corecraft.entity;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

/**
 * Bounded Java adapter for Bedrock move_outdoors. Source-defined values override
 * documented defaults where supplied; omitted search fields use Bedrock's
 * documented defaults. Hard validation caps are Java safety limits, and the
 * nearest-first candidate ordering is a deterministic adapter rather than a
 * claim of identical Bedrock random-position selection.
 */
final class BedrockMoveOutdoorsGoal extends Goal {
    private static final int DEFAULT_SEARCH_HORIZONTAL_RANGE = 15;
    private static final int DEFAULT_SEARCH_VERTICAL_HEIGHT = 5;
    private static final int DEFAULT_SEARCH_COUNT = 10;
    private static final int MAX_PATH_CANDIDATES = 64;
    // Hard per-attempt world-query budget; source options cannot raise this limit.
    private static final int MAX_SCANNED_POSITIONS = 8192;
    private static final int MAX_SEARCH_HORIZONTAL_RANGE = 32;
    private static final int MAX_SEARCH_VERTICAL_HEIGHT = 16;
    private static final double DEFAULT_GOAL_RADIUS = 2.0D;
    private static final int MAX_TRAVEL_TICKS = 600;

    private final Mob mob;
    private final Supplier<JsonObject> sourceOptions;
    private BlockPos destination;
    private BlockPos lastSelectedDestination;
    private Path destinationPath;
    private int unsafePathEndpoints;
    private String firstRejectedPathEnd = "none";
    private int lastScannedPositions;
    private int lastCandidateCount;
    private int lastPathAttempts;
    private int lastNullPathCount;
    private String firstAttemptedCandidate = "none";
    private int cooldownTicks;
    private int timeoutCooldownTicks = 160;
    private int searchHorizontalRange = DEFAULT_SEARCH_HORIZONTAL_RANGE;
    private int searchVerticalHeight = DEFAULT_SEARCH_VERTICAL_HEIGHT;
    private int searchCount = DEFAULT_SEARCH_COUNT;
    private double goalRadius = DEFAULT_GOAL_RADIUS;
    private int travelTicks;
    private double speedMultiplier = 0.8D;
    private boolean completed;
    private boolean failed;
    private String lastFailureReason = "not-active";

    BedrockMoveOutdoorsGoal(Mob mob, Supplier<JsonObject> sourceOptions) {
        this.mob = mob;
        this.sourceOptions = sourceOptions;
        this.setFlags(java.util.EnumSet.of(Flag.MOVE));
    }

    private boolean readSourceOptions() {
        JsonObject options = this.sourceOptions.get();
        if (options == null) return false;
        double speed = readNumber(options, "speed_multiplier", 0.8D);
        double timeoutSeconds = readNumber(options, "timeout_cooldown", 8.0D);
        double goalRadius = readNumber(options, "goal_radius", DEFAULT_GOAL_RADIUS);
        double searchRange = readNumber(options, "search_range", DEFAULT_SEARCH_HORIZONTAL_RANGE);
        double searchHeight = readNumber(options, "search_height", DEFAULT_SEARCH_VERTICAL_HEIGHT);
        double searchCount = readNumber(options, "search_count", DEFAULT_SEARCH_COUNT);
        if (!Double.isFinite(speed) || speed <= 0.0D || speed > 16.0D
            || !Double.isFinite(timeoutSeconds) || timeoutSeconds < 0.0D || timeoutSeconds > 120.0D
            || !Double.isFinite(goalRadius) || goalRadius <= 0.0D || goalRadius > 8.0D
            || !Double.isFinite(searchRange) || searchRange != Math.rint(searchRange)
                || searchRange < 1.0D || searchRange > MAX_SEARCH_HORIZONTAL_RANGE
            || !Double.isFinite(searchHeight) || searchHeight != Math.rint(searchHeight)
                || searchHeight < 0.0D || searchHeight > MAX_SEARCH_VERTICAL_HEIGHT
            || !Double.isFinite(searchCount) || searchCount != Math.rint(searchCount)
                || searchCount < 1.0D || searchCount > MAX_PATH_CANDIDATES) {
            this.lastFailureReason = "invalid-source-options";
            return false;
        }
        this.speedMultiplier = speed;
        this.timeoutCooldownTicks = (int) Math.ceil(timeoutSeconds * 20.0D);
        this.goalRadius = goalRadius;
        this.searchHorizontalRange = (int) searchRange;
        this.searchVerticalHeight = (int) searchHeight;
        this.searchCount = (int) searchCount;
        return true;
    }

    private static double readNumber(JsonObject options, String key, double fallback) {
        JsonElement value = options.get(key);
        if (value == null) return fallback;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return Double.NaN;
        try {
            return value.getAsDouble();
        } catch (RuntimeException exception) {
            return Double.NaN;
        }
    }

    private boolean isSafeOutdoorPosition(BlockPos position) {
        if (!this.mob.level().hasChunkAt(position)
            || !this.mob.level().hasChunkAt(position.below())
            || !this.mob.level().getFluidState(position).isEmpty()
            || !this.mob.level().canSeeSky(position)) {
            return false;
        }
        BlockState floor = this.mob.level().getBlockState(position.below());
        if (!floor.isFaceSturdy(this.mob.level(), position.below(), Direction.UP)) return false;
        double halfWidth = this.mob.getBbWidth() * 0.5D;
        AABB bounds = new AABB(
            position.getX() + 0.5D - halfWidth, position.getY(), position.getZ() + 0.5D - halfWidth,
            position.getX() + 0.5D + halfWidth, position.getY() + this.mob.getBbHeight(), position.getZ() + 0.5D + halfWidth
        );
        return this.mob.level().noCollision(this.mob, bounds);
    }

    private boolean findOutdoorDestination() {
        // Clear per-attempt diagnostics so a failed retry cannot expose a stale
        // destination from an earlier successful navigation attempt.
        this.lastSelectedDestination = null;
        this.destination = null;
        this.destinationPath = null;
        this.unsafePathEndpoints = 0;
        this.firstRejectedPathEnd = "none";
        this.lastScannedPositions = 0;
        this.lastCandidateCount = 0;
        this.lastPathAttempts = 0;
        this.lastNullPathCount = 0;
        this.firstAttemptedCandidate = "none";
        BlockPos origin = this.mob.blockPosition();
        List<BlockPos> candidates = new ArrayList<>();
        int scannedPositions = 0;
        boolean scanBudgetReached = false;

        // Expand by horizontal Chebyshev rings so nearby positions are considered
        // first. Within each ring, inspect the current level before alternating
        // above/below levels. This avoids allocating and sorting the full search
        // volume and bounds expensive world queries on large source ranges.
        search:
        for (int radius = 0; radius <= this.searchHorizontalRange; radius++) {
            for (int verticalIndex = 0; verticalIndex <= this.searchVerticalHeight * 2; verticalIndex++) {
                int dy = verticalIndex == 0 ? 0
                    : ((verticalIndex + 1) / 2) * (verticalIndex % 2 == 1 ? -1 : 1);
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                        if (scannedPositions >= MAX_SCANNED_POSITIONS) {
                            scanBudgetReached = true;
                            break search;
                        }
                        scannedPositions++;
                        BlockPos candidate = origin.offset(dx, dy, dz);
                        if (candidate.equals(origin) || !isSafeOutdoorPosition(candidate)) continue;
                        candidates.add(candidate.immutable());
                        if (candidates.size() >= MAX_PATH_CANDIDATES) break search;
                    }
                }
            }
        }

        this.lastScannedPositions = scannedPositions;
        this.lastCandidateCount = candidates.size();

        // Bedrock search_count is a limit on attempts, not a reason to test ten
        // adjacent points behind the same wall. Spread those bounded attempts
        // across the surrounding directions so an available doorway/route is not
        // starved by geometrically-close but unreachable locations.
        List<BlockPos> orderedCandidates = orderCandidatesAcrossDirections(candidates, origin);
        for (int index = 0; index < orderedCandidates.size() && index < this.searchCount; index++) {
            BlockPos candidate = orderedCandidates.get(index);
            this.lastPathAttempts++;
            if ("none".equals(this.firstAttemptedCandidate)) {
                this.firstAttemptedCandidate = String.valueOf(candidate);
            }
            Path path = this.mob.getNavigation().createPath(candidate, 1);
            if (path == null) {
                this.lastNullPathCount++;
                continue;
            }
            net.minecraft.world.level.pathfinder.Node endNode = path.getEndNode();
            BlockPos pathEnd = endNode == null ? null
                : new BlockPos(endNode.x, endNode.y, endNode.z);
            if (pathEnd == null || !isSafeOutdoorPosition(pathEnd)
                || pathEnd.distManhattan(candidate) > 2) {
                this.unsafePathEndpoints++;
                if ("none".equals(this.firstRejectedPathEnd)) {
                    this.firstRejectedPathEnd = String.valueOf(pathEnd);
                }
                continue;
            }
            this.destination = pathEnd.immutable();
            this.lastSelectedDestination = this.destination;
            this.destinationPath = path;
            this.lastFailureReason = "reachable-outdoor-position";
            return true;
        }
        this.destination = null;
        this.destinationPath = null;
        this.lastFailureReason = candidates.isEmpty()
            ? (scanBudgetReached ? "scan-budget-exhausted-no-safe-outdoor-position"
                : "no-loaded-safe-outdoor-position")
            : "no-reachable-outdoor-position";
        return false;
    }

    private List<BlockPos> orderCandidatesAcrossDirections(List<BlockPos> candidates, BlockPos origin) {
        int bucketCount = Math.min(8, Math.max(1, this.searchCount));
        List<List<BlockPos>> sectors = new ArrayList<>(bucketCount);
        for (int i = 0; i < bucketCount; i++) sectors.add(new ArrayList<>());

        for (BlockPos candidate : candidates) {
            double dx = candidate.getX() + 0.5D - this.mob.getX();
            double dz = candidate.getZ() + 0.5D - this.mob.getZ();
            double angle = Math.atan2(dz, dx);
            int bucket = (int) Math.floor((angle + Math.PI) / (Math.PI * 2.0D) * bucketCount);
            bucket = Math.max(0, Math.min(bucketCount - 1, bucket));
            sectors.get(bucket).add(candidate);
        }

        java.util.Comparator<BlockPos> preference = java.util.Comparator
            .comparingInt((BlockPos candidate) -> Math.abs(candidate.getY() - origin.getY()))
            .thenComparingDouble(candidate -> this.mob.distanceToSqr(
                candidate.getX() + 0.5D, candidate.getY(), candidate.getZ() + 0.5D));
        for (List<BlockPos> sector : sectors) sector.sort(preference);

        List<BlockPos> ordered = new ArrayList<>(candidates.size());
        for (int round = 0; ordered.size() < candidates.size(); round++) {
            boolean added = false;
            for (List<BlockPos> sector : sectors) {
                if (round < sector.size()) {
                    ordered.add(sector.get(round));
                    added = true;
                }
            }
            if (!added) break;
        }
        return ordered;
    }

    private boolean isAtOutdoorDestination() {
        if (this.destination == null) return false;
        BlockPos current = this.mob.blockPosition();
        return this.mob.distanceToSqr(
            this.destination.getX() + 0.5D, this.destination.getY(), this.destination.getZ() + 0.5D
        ) <= this.goalRadius * this.goalRadius && this.mob.level().canSeeSky(current);
    }

    @Override
    public boolean canUse() {
        if (this.mob.isPassenger() || this.mob.isLeashed()
            || !this.mob.level().hasChunkAt(this.mob.blockPosition())
            || this.mob.level().canSeeSky(this.mob.blockPosition())) {
            return false;
        }
        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
            return false;
        }
        if (!readSourceOptions()) return false;
        if (!findOutdoorDestination()) {
            this.cooldownTicks = this.timeoutCooldownTicks;
            return false;
        }
        return true;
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
            this.lastFailureReason = "navigating-to-outdoor-position";
        }
    }

    @Override
    public boolean canContinueToUse() {
        if (this.completed || this.failed || this.sourceOptions.get() == null) return false;
        if (isAtOutdoorDestination()) {
            this.completed = true;
            this.lastFailureReason = "reached-outdoor-position";
            return false;
        }
        if (this.mob.getNavigation().isDone()) {
            this.failed = true;
            this.cooldownTicks = this.timeoutCooldownTicks;
            this.lastFailureReason = "navigation-ended-under-cover";
            return false;
        }
        if (++this.travelTicks >= MAX_TRAVEL_TICKS) {
            this.failed = true;
            this.cooldownTicks = this.timeoutCooldownTicks;
            this.lastFailureReason = "travel-timeout";
            return false;
        }
        return true;
    }

    @Override
    public void tick() {
        if (isAtOutdoorDestination()) {
            this.completed = true;
            this.mob.getNavigation().stop();
            this.lastFailureReason = "reached-outdoor-position";
        }
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
        if (!this.completed && !this.failed && this.sourceOptions.get() != null) {
            this.cooldownTicks = this.timeoutCooldownTicks;
            this.lastFailureReason = "goal-interrupted";
        } else if (!this.completed && !this.failed) {
            this.lastFailureReason = "source-behavior-removed";
        }
        this.destination = null;
        this.destinationPath = null;
        this.travelTicks = 0;
    }

    BlockPos getLastSelectedDestination() {
        return this.lastSelectedDestination;
    }

    String getDebugState() {
        return "destination=" + this.destination
            + ", selectedDestination=" + this.lastSelectedDestination
            + ", unsafePathEndpoints=" + this.unsafePathEndpoints
            + ", firstRejectedPathEnd=" + this.firstRejectedPathEnd
            + ", scannedPositions=" + this.lastScannedPositions
            + ", candidates=" + this.lastCandidateCount
            + ", pathAttempts=" + this.lastPathAttempts
            + ", nullPaths=" + this.lastNullPathCount
            + ", firstAttemptedCandidate=" + this.firstAttemptedCandidate
            + ", cooldownTicks=" + this.cooldownTicks
            + ", travelTicks=" + this.travelTicks
            + ", completed=" + this.completed
            + ", failed=" + this.failed
            + ", lastFailureReason=" + this.lastFailureReason;
    }
}
