package dev.theosis.corecraft.entity;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;

import com.google.gson.JsonElement;

/**
 * Shared component-group and property surface for entities that execute Bedrock events.
 * Implementations retain their native Java entity class and its gameplay systems.
 */
interface BedrockEntityEventSubject {
    Entity getBedrockEntity();

    String getBedrockEntityId();

    Set<String> getBedrockComponentGroups();

    Set<String> getBedrockComponentIds();

    boolean hasBedrockComponentGroup(String groupId);

    boolean addBedrockComponentGroup(String groupId);

    boolean removeBedrockComponentGroup(String groupId);

    Tag getBedrockProperty(String propertyId);

    void setBedrockProperty(String propertyId, Tag value);

    /** Mutable, entity-owned state reserved for server-side Bedrock behavior adapters. */
    CompoundTag getBedrockRuntimeData();

    default BedrockEntityEventRuntime.ExecutionResult triggerBedrockEvent(String eventName) {
        return triggerBedrockEvent(eventName, null);
    }

    default BedrockEntityEventRuntime.ExecutionResult triggerBedrockEvent(String eventName, Entity other) {
        Entity entity = getBedrockEntity();
        if (entity == null || entity.level().isClientSide || eventName == null || eventName.isBlank()) {
            return new BedrockEntityEventRuntime.ExecutionResult(0, 1);
        }
        JsonElement action = BedrockEntityEventRegistry.getEventAction(getBedrockEntityId(), eventName);
        return action == null
            ? new BedrockEntityEventRuntime.ExecutionResult(0, 1)
            : BedrockEntityEventRuntime.execute(this, other, action);
    }
}
