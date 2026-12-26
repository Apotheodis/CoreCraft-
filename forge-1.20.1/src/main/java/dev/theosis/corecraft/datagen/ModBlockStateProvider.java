package dev.theosis.corecraft.datagen;

import dev.theosis.corecraft.registry.BlockRegistry;
import net.minecraft.data.PackOutput;
import net.minecraftforge.client.model.generators.BlockStateProvider;
import net.minecraftforge.common.data.ExistingFileHelper;

public class ModBlockStateProvider extends BlockStateProvider {
    public ModBlockStateProvider(PackOutput output, ExistingFileHelper exFileHelper) {
        super(output, "corecraft", exFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        // Example for one block; full gen will loop over BlockRegistry or a list
        simpleBlock(BlockRegistry.ACACIA_CANDLE_STAND.get());
        // simpleBlockItem(BlockRegistry.ACACIA_CANDLE_STAND.get(), models().getExistingFile(modLoc("block/acacia_candle_stand")));
    }
}
