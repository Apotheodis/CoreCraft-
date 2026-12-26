package dev.theosis.corecraft.datagen;

import dev.theosis.corecraft.registry.BlockRegistry;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public class ModItemModelProvider extends ItemModelProvider {
    public ModItemModelProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, "corecraft", existingFileHelper);
    }

    @Override
    protected void registerModels() {
        BlockRegistry.ITEMS.getEntries().forEach(ro -> {
            withExistingParent(ro.getId().getPath(), modLoc("block/" + ro.getId().getPath()));
        });
    }
}
