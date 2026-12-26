package dev.theosis.corecraft.registry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;

public class BlockRegistry {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "corecraft");
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "corecraft");

    public static final DeferredHolder<Block, Block> ACACIA_CANDLE_STAND = BLOCKS.register("acacia_candle_stand", () -> new Block(Block.Properties.of()));
    public static final DeferredHolder<Item, BlockItem> ACACIA_CANDLE_STAND_ITEM = ITEMS.register("acacia_candle_stand", () -> new BlockItem(ACACIA_CANDLE_STAND.get(), new Item.Properties()));
    // NeoForge uses DeferredHolder; full generation follows same pattern
}
