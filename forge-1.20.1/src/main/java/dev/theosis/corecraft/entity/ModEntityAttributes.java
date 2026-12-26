package dev.theosis.corecraft.entity;

import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "corecraft", bus = Mod.EventBusSubscriber.Bus.MOD)
public class ModEntityAttributes {
    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(EntityRegistry.ADVANCED_ARCTIC_SOLDIER.get(), AdvancedSoldier.createAttributes().build());
        // Add remaining soldier/villager types once fully generated
    }
}
