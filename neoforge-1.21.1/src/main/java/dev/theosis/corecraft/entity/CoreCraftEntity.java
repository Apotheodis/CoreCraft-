package dev.theosis.corecraft.entity;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/**
 * Transitional registered entity implementation for source-catalogued entities
 * that do not yet have a dedicated Java runtime class. Its dimensions, spawn
 * category and basic combat attributes are sourced per identifier; entity-specific
 * projectile physics, vehicle behavior, AI and models remain separate work.
 *
 * Bedrock component-group membership and entity properties are persisted as
 * source state. Component payload adapters and event dispatch are separate layers.
 */
public class CoreCraftEntity extends PathfinderMob {
    private static final String BEDROCK_GROUPS_TAG = "CoreCraftBedrockGroups";
    private static final String BEDROCK_PROPERTIES_TAG = "CoreCraftBedrockProperties";

    private final Set<String> bedrockComponentGroups = new LinkedHashSet<>();
    private final CompoundTag bedrockProperties = new CompoundTag();

    public CoreCraftEntity(EntityType<? extends CoreCraftEntity> type, Level level) {
        super(type, level);
    }

    /**
     * Dispatches a named event from the packaged Bedrock source plan.
     * Callers should invoke this on the logical server after the corresponding
     * Bedrock trigger condition has been established.
     */
    public final BedrockEntityEventRuntime.ExecutionResult triggerBedrockEvent(String eventName) {
        if (this.level().isClientSide || eventName == null || eventName.isBlank()) {
            return new BedrockEntityEventRuntime.ExecutionResult(0, 1);
        }
        String javaEntityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        com.google.gson.JsonElement action =
            BedrockEntityEventRegistry.getEventAction(javaEntityId, eventName);
        if (action == null) {
            return new BedrockEntityEventRuntime.ExecutionResult(0, 1);
        }
        return BedrockEntityEventRuntime.execute(this, action);
    }

    /**
     * Adds a Bedrock component group to this entity's state.
     *
     * @return true when the group was not already active
     */
    public final boolean addBedrockComponentGroup(String groupId) {
        return this.bedrockComponentGroups.add(requireBedrockKey(groupId));
    }

    /**
     * Removes a Bedrock component group from this entity's state.
     *
     * @return true when the group was active
     */
    public final boolean removeBedrockComponentGroup(String groupId) {
        return this.bedrockComponentGroups.remove(requireBedrockKey(groupId));
    }

    public final boolean hasBedrockComponentGroup(String groupId) {
        return this.bedrockComponentGroups.contains(requireBedrockKey(groupId));
    }

    public final Set<String> getBedrockComponentGroups() {
        return Collections.unmodifiableSet(this.bedrockComponentGroups);
    }

    /** Stores a typed NBT value; callers are responsible for Molang evaluation. */
    public final void setBedrockProperty(String propertyId, Tag value) {
        this.bedrockProperties.put(requireBedrockKey(propertyId), value.copy());
    }

    /** Returns a defensive copy so callers cannot mutate entity state indirectly. */
    public final Tag getBedrockProperty(String propertyId) {
        Tag value = this.bedrockProperties.get(requireBedrockKey(propertyId));
        return value == null ? null : value.copy();
    }

    public final boolean removeBedrockProperty(String propertyId) {
        String key = requireBedrockKey(propertyId);
        if (!this.bedrockProperties.contains(key)) {
            return false;
        }
        this.bedrockProperties.remove(key);
        return true;
    }

    private static String requireBedrockKey(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Bedrock group/property identifiers must not be blank");
        }
        return value;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);

        ListTag groups = new ListTag();
        for (String group : this.bedrockComponentGroups) {
            groups.add(StringTag.valueOf(group));
        }
        tag.put(BEDROCK_GROUPS_TAG, groups);
        tag.put(BEDROCK_PROPERTIES_TAG, this.bedrockProperties.copy());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);

        this.bedrockComponentGroups.clear();
        ListTag groups = tag.getList(BEDROCK_GROUPS_TAG, Tag.TAG_STRING);
        for (int index = 0; index < groups.size(); index++) {
            String group = groups.getString(index);
            if (!group.isBlank()) {
                this.bedrockComponentGroups.add(group);
            }
        }

        for (String key : this.bedrockProperties.getAllKeys()) {
            this.bedrockProperties.remove(key);
        }
        if (tag.contains(BEDROCK_PROPERTIES_TAG, Tag.TAG_COMPOUND)) {
            this.bedrockProperties.merge(tag.getCompound(BEDROCK_PROPERTIES_TAG).copy());
        }
    }

    public static AttributeSupplier.Builder createAttributes(String id) {
        CoreCraftEntityProfiles.Profile profile = CoreCraftEntityProfiles.get(id);
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, profile.maxHealth())
            .add(Attributes.MOVEMENT_SPEED, 0.25F)
            .add(Attributes.ATTACK_DAMAGE, profile.attackDamage());
    }

    /** Compatibility fallback for non-catalogue callers. */
    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 20.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.25F)
            .add(Attributes.ATTACK_DAMAGE, 1.0D);
    }
}
