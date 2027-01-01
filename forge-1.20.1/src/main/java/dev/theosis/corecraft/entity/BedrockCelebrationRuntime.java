package dev.theosis.corecraft.entity;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.util.RandomSource;

/**
 * Executes the source-backed celebrate_survive component for dedicated entities
 * that expose the Bedrock event subject contract.
 */
final class BedrockCelebrationRuntime {
    static final String REMAINING_TICKS_TAG = "CoreCraftCelebrateRemainingTicks";
    static final String FIREWORK_COOLDOWN_TAG = "CoreCraftCelebrateFireworkCooldown";
    static final String COMPLETED_TAG = "CoreCraftCelebrateCompleted";
    static final String TICK_COUNT_TAG = "CoreCraftCelebrateTickCount";
    static final String FIREWORK_ATTEMPTS_TAG = "CoreCraftCelebrateFireworkAttempts";
    static final String FIREWORK_ADDED_TAG = "CoreCraftCelebrateFireworkAdded";
    static final String LAST_STATUS_TAG = "CoreCraftCelebrateLastStatus";
    static final String LAST_FIREWORK_POSITION_TAG = "CoreCraftCelebrateLastFireworkPosition";
    static final String LAST_FIREWORK_UUID_TAG = "CoreCraftCelebrateLastFireworkUuid";

    private static final String CELEBRATE_GROUP = "minecraft:celebrate";
    private static final String BEHAVIOR = "minecraft:behavior.celebrate_survive";
    private static final int TICKS_PER_SECOND = 20;
    private static final int MAX_DURATION_TICKS = 72_000;

    private BedrockCelebrationRuntime() {}

    static void tick(BedrockEntityEventSubject subject) {
        if (subject == null) return;
        Entity entity = subject.getBedrockEntity();
        if (entity == null || entity.level().isClientSide) return;

        CompoundTag state = subject.getBedrockRuntimeData();
        if (!subject.hasBedrockComponentGroup(CELEBRATE_GROUP)) {
            state.putString(LAST_STATUS_TAG, "inactive-component-group");
            clearState(state);
            return;
        }
        state.putInt(TICK_COUNT_TAG, state.getInt(TICK_COUNT_TAG) + 1);

        JsonElement group = BedrockEntityEventRegistry.getComponentGroup(
            subject.getBedrockEntityId(), CELEBRATE_GROUP);
        if (group == null || !group.isJsonObject()) {
            state.putString(LAST_STATUS_TAG, "missing-component-group-plan");
            return;
        }
        JsonElement behaviorValue = group.getAsJsonObject().get(BEHAVIOR);
        if (behaviorValue == null || !behaviorValue.isJsonObject()) {
            state.putString(LAST_STATUS_TAG, "missing-celebrate-survive-behavior");
            return;
        }

        JsonObject behavior = behaviorValue.getAsJsonObject();
        Integer durationTicks = readDurationTicks(behavior.get("duration"));
        Interval interval = readFireworkInterval(behavior.get("fireworks_interval"));
        if (durationTicks == null || interval == null) {
            state.putString(LAST_STATUS_TAG, "invalid-source-duration-or-fireworks-interval");
            return;
        }
        state.putString(LAST_STATUS_TAG, "active:remaining="
            + state.getInt(REMAINING_TICKS_TAG) + ",cooldown="
            + state.getInt(FIREWORK_COOLDOWN_TAG) + ",range="
            + interval.minTicks() + "-" + interval.maxTicks());

        if (state.getBoolean(COMPLETED_TAG)) return;
        if (!state.contains(REMAINING_TICKS_TAG)) {
            state.putInt(REMAINING_TICKS_TAG, durationTicks);
            state.putInt(FIREWORK_COOLDOWN_TAG, sampleIntervalTicks(RandomSource.create(), interval));
        }

        int remainingTicks = state.getInt(REMAINING_TICKS_TAG);
        if (remainingTicks <= 0) {
            finishCelebration(subject, behavior, state);
            return;
        }

        int fireworkCooldown = state.getInt(FIREWORK_COOLDOWN_TAG);
        if (fireworkCooldown <= 0) {
            state.putInt(FIREWORK_ATTEMPTS_TAG, state.getInt(FIREWORK_ATTEMPTS_TAG) + 1);
            boolean added = launchFirework(entity);
            if (added) {
                state.putInt(FIREWORK_ADDED_TAG, state.getInt(FIREWORK_ADDED_TAG) + 1);
                state.putString(LAST_STATUS_TAG, "firework-added");
            } else {
                state.putString(LAST_STATUS_TAG, "firework-add-rejected");
            }
            fireworkCooldown = sampleIntervalTicks(RandomSource.create(), interval);
        } else {
            fireworkCooldown--;
        }

        remainingTicks--;
        state.putInt(REMAINING_TICKS_TAG, remainingTicks);
        state.putInt(FIREWORK_COOLDOWN_TAG, fireworkCooldown);
        if (remainingTicks <= 0) finishCelebration(subject, behavior, state);
    }

    private record Interval(int minTicks, int maxTicks) {}

    private static Integer readDurationTicks(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return null;
        double seconds = value.getAsDouble();
        if (!Double.isFinite(seconds) || seconds <= 0.0D || seconds > MAX_DURATION_TICKS / 20.0D) return null;
        return Math.max(1, Math.min(MAX_DURATION_TICKS, (int) Math.ceil(seconds * TICKS_PER_SECOND)));
    }

    private static Interval readFireworkInterval(JsonElement value) {
        if (value == null || !value.isJsonObject()) return null;
        JsonObject range = value.getAsJsonObject();
        JsonElement minValue = range.get("range_min");
        JsonElement maxValue = range.get("range_max");
        if (minValue == null || maxValue == null
            || !minValue.isJsonPrimitive() || !minValue.getAsJsonPrimitive().isNumber()
            || !maxValue.isJsonPrimitive() || !maxValue.getAsJsonPrimitive().isNumber()) return null;

        double minSeconds = minValue.getAsDouble();
        double maxSeconds = maxValue.getAsDouble();
        if (!Double.isFinite(minSeconds) || !Double.isFinite(maxSeconds)
            || minSeconds < 0.0D || maxSeconds < minSeconds || maxSeconds > 60.0D) return null;

        int minTicks = (int) Math.ceil(minSeconds * TICKS_PER_SECOND);
        int maxTicks = (int) Math.floor(maxSeconds * TICKS_PER_SECOND);
        if (maxTicks < minTicks) maxTicks = minTicks;
        return new Interval(minTicks, maxTicks);
    }

    private static int sampleIntervalTicks(RandomSource random, Interval interval) {
        int range = interval.maxTicks() - interval.minTicks();
        return interval.minTicks() + (range <= 0 ? 0 : random.nextInt(range + 1));
    }

    private static boolean launchFirework(Entity entity) {
        RandomSource random = RandomSource.create();
        double x = entity.getX() + (random.nextDouble() - 0.5D) * 2.0D;
        // Spawn above the celebrating entity and assign it as the owner so
        // the rocket cannot immediately collide with the mob that launched it.
        double y = entity.getY() + entity.getBbHeight() + 0.35D;
        double z = entity.getZ() + (random.nextDouble() - 0.5D) * 2.0D;
        FireworkRocketEntity firework = new FireworkRocketEntity(
            entity.level(), entity, x, y, z, createFireworkStack());
        boolean added = entity.level().addFreshEntity(firework);
        // Persist position/result so a failed runtime GameTest explains whether the
        // source behavior ran and whether the current server accepted the projectile.
        if (entity instanceof BedrockEntityEventSubject subject) {
            subject.getBedrockRuntimeData().putString(
                LAST_FIREWORK_POSITION_TAG, x + "," + y + "," + z);
            subject.getBedrockRuntimeData().putString(
                LAST_FIREWORK_UUID_TAG, firework.getUUID().toString());
        }
        return added;
    }

    /** Creates a real multicolor burst on the 1.20.1 item-NBT format. */
    private static ItemStack createFireworkStack() {
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        CompoundTag fireworks = new CompoundTag();
        fireworks.putByte("Flight", (byte) 2);
        ListTag explosions = new ListTag();
        CompoundTag burst = new CompoundTag();
        burst.putByte("Type", (byte) 1);
        burst.putIntArray("Colors", new int[] {0xE63946, 0xF1C40F, 0x2EC4B6, 0x4895EF});
        burst.putIntArray("FadeColors", new int[] {0xFFFFFF});
        burst.putBoolean("Trail", true);
        burst.putBoolean("Flicker", true);
        explosions.add(burst);
        fireworks.put("Explosions", explosions);
        rocket.getOrCreateTagElement("Fireworks").merge(fireworks);
        return rocket;
    }

    private static void finishCelebration(BedrockEntityEventSubject subject,
                                          JsonObject behavior, CompoundTag state) {
        if (state.getBoolean(COMPLETED_TAG)) return;
        state.putBoolean(COMPLETED_TAG, true);
        JsonElement endEvent = behavior.get("on_celebration_end_event");
        if (endEvent == null || !endEvent.isJsonObject()) return;

        JsonObject event = endEvent.getAsJsonObject();
        JsonElement eventName = event.get("event");
        JsonElement target = event.get("target");
        if (eventName == null || !eventName.isJsonPrimitive()
            || !eventName.getAsJsonPrimitive().isString()
            || (target != null && (!target.isJsonPrimitive()
                || !target.getAsJsonPrimitive().isString()
                || !"self".equals(target.getAsString())))) {
            return;
        }
        subject.triggerBedrockEvent(eventName.getAsString());
    }

    private static void clearState(CompoundTag state) {
        state.remove(REMAINING_TICKS_TAG);
        state.remove(FIREWORK_COOLDOWN_TAG);
        state.remove(COMPLETED_TAG);
    }
}
