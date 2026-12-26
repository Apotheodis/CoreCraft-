package dev.theosis.corecraft.datagen;

import net.neoforged.fml.common.EventBusSubscriber;

import net.minecraft.data.DataGenerator;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = "corecraft", bus = EventBusSubscriber.Bus.MOD)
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
