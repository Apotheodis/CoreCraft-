package dev.theosis.corecraft.datagen;

import net.minecraft.data.PackOutput;
import net.minecraftforge.client.model.generators.BlockStateProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.registries.RegistryObject;

public class ModBlockStateProvider extends BlockStateProvider {
    public ModBlockStateProvider(PackOutput output, ExistingFileHelper exFileHelper) {
        super(output, "corecraft", exFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        // Example: simple cube for generated blocks
        // simpleBlock(BlockRegistry.ACACIA_CANDLE_STAND.get());
        // Full data gen will loop over registry or generated list
    }
}
