package dev.theosis.corecraft.registry;

import net.minecraftforge.eventbus.api.IEventBus;

public class ModRegistries {
    public static void register(IEventBus bus) {
        BlockRegistryStub.BLOCKS.register(bus);
        BlockRegistryStub.ITEMS.register(bus);
        ModCreativeTabs.TABS.register(bus);
    }
}
