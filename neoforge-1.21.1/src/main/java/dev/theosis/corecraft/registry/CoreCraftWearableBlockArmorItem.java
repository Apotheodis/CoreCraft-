package dev.theosis.corecraft.registry;

import net.minecraft.core.Holder;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;

/**
 * Armor-slot wearable that is also a Bedrock placeable block item.
 * The delegate reuses vanilla BlockItem placement while BY_BLOCK points to this registered ArmorItem.
 */
public final class CoreCraftWearableBlockArmorItem extends ArmorItem {
    private final BlockItem placementDelegate;

    public CoreCraftWearableBlockArmorItem(
        Holder<ArmorMaterial> material, Type type, Item.Properties properties, Block block
    ) {
        super(material, type, properties);
        if (block == null) throw new IllegalArgumentException("Wearable block item requires its source block");
        this.placementDelegate = new BlockItem(block, new Item.Properties());
        Item.BY_BLOCK.put(block, this);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return placementDelegate.useOn(context);
    }
}
