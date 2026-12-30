package dev.theosis.corecraft.entity;

import net.minecraft.nbt.CompoundTag;

/** Bridges the loader's InventoryCarrier NBT signature to the shared entity runtime. */
final class BedrockInventoryPersistence {
    private BedrockInventoryPersistence() {}

    static void write(CoreCraftEntity entity, CompoundTag tag) {
        entity.writeInventoryToTag(tag, entity.registryAccess());
    }

    static void read(CoreCraftEntity entity, CompoundTag tag) {
        entity.readInventoryFromTag(tag, entity.registryAccess());
    }
}
