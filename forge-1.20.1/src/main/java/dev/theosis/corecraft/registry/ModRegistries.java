package dev.theosis.corecraft.registry;

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

public class ModRegistries {
    public static void register(IEventBus bus) {
        BlockRegistryStub.BLOCKS.register(bus);
        BlockRegistryStub.ITEMS.register(bus);
        // Items, entities, etc. follow
    }
}
