package dev.theosis.corecraft.registry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Minimal working registry that compiles and loads.
 * Replace the contents with the output of tools/generate_full_registry.py for the full 657 blocks.
 */
public class BlockRegistry {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, "corecraft");
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "corecraft");

    public static final RegistryObject<Block> ACACIA_CANDLE_STAND = BLOCKS.register("acacia_candle_stand", () -> new Block(Block.Properties.of()));
    public static final RegistryObject<Item> ACACIA_CANDLE_STAND_ITEM = ITEMS.register("acacia_candle_stand", () -> new BlockItem(ACACIA_CANDLE_STAND.get(), new Item.Properties()));

    /** Core Craft currency earned by turning in quests and spent at the Ruby Market. */
    public static final RegistryObject<Item> RUBY = ITEMS.register("ruby", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Block> ACACIA_CHAIR = BLOCKS.register("acacia_chair", () -> new Block(Block.Properties.of()));
    public static final RegistryObject<Item> ACACIA_CHAIR_ITEM = ITEMS.register("acacia_chair", () -> new BlockItem(ACACIA_CHAIR.get(), new Item.Properties()));
}
