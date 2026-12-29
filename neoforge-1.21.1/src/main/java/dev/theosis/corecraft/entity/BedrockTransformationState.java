package dev.theosis.corecraft.entity;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.npc.Villager;

/** Persists and executes source-defined minecraft:transformation component groups. */
final class BedrockTransformationState {
    private static final String TARGET_TAG = "CoreCraftBedrockTransformTarget";
    private static final String TICKS_TAG = "CoreCraftBedrockTransformTicks";
    private static final String KEEP_LEVEL_TAG = "CoreCraftBedrockTransformKeepLevel";

    private String target;
    private int remainingTicks = -1;
    private boolean keepLevel;

    void scheduleFromGroup(Mob mob, String groupId) {
        if (this.target != null || mob == null || groupId == null || groupId.isBlank()) return;
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
        if (group == null || !group.isJsonObject()) return;
        JsonElement transformation = group.getAsJsonObject().get("minecraft:transformation");
        if (transformation == null || !transformation.isJsonObject()) return;
        JsonObject object = transformation.getAsJsonObject();
        JsonElement intoValue = object.get("into");
        if (intoValue == null || !intoValue.isJsonPrimitive()
            || !intoValue.getAsJsonPrimitive().isString()) return;
        String into = intoValue.getAsString();
        ResourceLocation targetId = ResourceLocation.tryParse(into);
        if (targetId == null || !("minecraft".equals(targetId.getNamespace()))) return;

        double delaySeconds = 0.0D;
        JsonElement delayValue = object.get("delay");
        if (delayValue != null) {
            if (!delayValue.isJsonPrimitive() || !delayValue.getAsJsonPrimitive().isNumber()) return;
            delaySeconds = delayValue.getAsDouble();
            if (!Double.isFinite(delaySeconds) || delaySeconds < 0.0D) return;
        }
        this.target = targetId.toString();
        this.remainingTicks = Math.max(1, (int) Math.ceil(delaySeconds * 20.0D));
        JsonElement keepLevelValue = object.get("keep_level");
        this.keepLevel = keepLevelValue != null && keepLevelValue.isJsonPrimitive()
            && keepLevelValue.getAsJsonPrimitive().isBoolean() && keepLevelValue.getAsBoolean();
    }

    void tick(Mob source) {
        if (source == null || source.level().isClientSide || this.target == null) return;
        if (this.remainingTicks > 0) this.remainingTicks--;
        if (this.remainingTicks > 0) return;

        ResourceLocation targetId = ResourceLocation.tryParse(this.target);
        if (targetId == null) {
            clear();
            return;
        }
        boolean zombieVillagerTarget = "minecraft:zombie_villager_v2".equals(this.target);
        EntityType<?> targetType = zombieVillagerTarget
            ? EntityType.ZOMBIE_VILLAGER : BuiltInRegistries.ENTITY_TYPE.get(targetId);
        if (targetType == null) {
            clear();
            return;
        }
        ResourceLocation registeredTargetId = BuiltInRegistries.ENTITY_TYPE.getKey(targetType);
        if (registeredTargetId == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(registeredTargetId)) {
            clear();
            return;
        }

        float health = source.getHealth();
        Entity convertedEntity = convert(source, targetType, true);
        if (!(convertedEntity instanceof Mob converted)) {
            clear();
            return;
        }
        if (converted.getMaxHealth() > 0.0F) {
            converted.setHealth(Math.min(health, converted.getMaxHealth()));
        }
        if (this.keepLevel && source instanceof Villager villager
            && converted instanceof ZombieVillager zombieVillager) {
            zombieVillager.setVillagerData(villager.getVillagerData());
            zombieVillager.setVillagerXp(villager.getVillagerXp());
        }
        clear();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Entity convert(Mob source, EntityType<?> targetType, boolean keepEquipment) {
        return source.convertTo((EntityType) targetType, keepEquipment);
    }

    void save(CompoundTag tag) {
        if (this.target == null) {
            tag.remove(TARGET_TAG);
            tag.remove(TICKS_TAG);
            tag.remove(KEEP_LEVEL_TAG);
            return;
        }
        tag.putString(TARGET_TAG, this.target);
        tag.putInt(TICKS_TAG, this.remainingTicks);
        tag.putBoolean(KEEP_LEVEL_TAG, this.keepLevel);
    }

    void load(CompoundTag tag) {
        this.target = tag.contains(TARGET_TAG, Tag.TAG_STRING)
            ? tag.getString(TARGET_TAG) : null;
        this.remainingTicks = this.target == null ? -1
            : Math.max(0, tag.getInt(TICKS_TAG));
        this.keepLevel = this.target != null && tag.getBoolean(KEEP_LEVEL_TAG);
    }

    boolean isPending() {
        return this.target != null;
    }

    private void clear() {
        this.target = null;
        this.remainingTicks = -1;
        this.keepLevel = false;
    }
}
