package dev.theosis.corecraft.entity;

import java.util.Set;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;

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
}
