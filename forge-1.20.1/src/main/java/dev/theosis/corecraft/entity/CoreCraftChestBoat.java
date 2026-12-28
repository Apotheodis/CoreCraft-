package dev.theosis.corecraft.entity;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Vanilla chest-boat inventory and rowing behavior with Core Craft item identity. */
public class CoreCraftChestBoat extends ChestBoat {
    public CoreCraftChestBoat(EntityType<? extends Boat> type, Level level) {
        super(type, level);
    }

    @Override
    public Item getDropItem() {
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType());
        if (key == null) return Items.OAK_CHEST_BOAT;
        Item item = BuiltInRegistries.ITEM.get(key);
        return item == Items.AIR ? Items.OAK_CHEST_BOAT : item;
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(getDropItem());
    }
}
