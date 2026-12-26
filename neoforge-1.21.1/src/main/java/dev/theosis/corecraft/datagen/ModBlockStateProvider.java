package dev.theosis.corecraft.datagen;

import dev.theosis.corecraft.registry.BlockRegistry;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public class ModBlockStateProvider extends BlockStateProvider {
    public ModBlockStateProvider(PackOutput output, ExistingFileHelper exFileHelper) {
        super(output, "corecraft", exFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        // Auto-generate simple cube models for all registered blocks
        BlockRegistry.BLOCKS.getEntries().forEach(ro -> {
            simpleBlock(ro.get());
        });
    }
}
