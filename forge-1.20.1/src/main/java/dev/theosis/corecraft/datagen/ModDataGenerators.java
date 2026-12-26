package dev.theosis.corecraft.datagen;

import net.minecraft.data.DataGenerator;
import net.minecraftforge.data.event.GatherDataEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "corecraft", bus = Mod.EventBusSubscriber.Bus.MOD)
public class ModDataGenerators {
    @SubscribeEvent
    public static void gatherData(GatherDataEvent event) {
        DataGenerator gen = event.getGenerator();
        var pack = gen.getVanillaPack(true);
        var existing = event.getExistingFileHelper();

        pack.addProvider(output -> new ModBlockStateProvider(output, existing));
        pack.addProvider(output -> new ModItemModelProvider(output, existing));
    }
}
