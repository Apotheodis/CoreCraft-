package dev.theosis.corecraft.datagen;

import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public class ModBlockStateProvider extends BlockStateProvider {
    public ModBlockStateProvider(PackOutput output, ExistingFileHelper exFileHelper) {
        super(output, "corecraft", exFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        // Mirror of Forge side: loop over BlockRegistry once generated
    }
}
