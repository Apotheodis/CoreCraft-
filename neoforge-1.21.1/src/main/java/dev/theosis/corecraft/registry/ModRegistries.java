package dev.theosis.corecraft.registry;

import net.neoforged.bus.api.IEventBus;

public class ModRegistries {
    public static void register(IEventBus bus) {
        BlockRegistry.BLOCKS.register(bus);
        BlockRegistry.ARMOR_MATERIALS.register(bus);
        BlockRegistry.ITEMS.register(bus);
        EntityRegistry.ENTITIES.register(bus);
        ParticleRegistry.PARTICLES.register(bus);
        ModCreativeTabs.TABS.register(bus);
    }
}
