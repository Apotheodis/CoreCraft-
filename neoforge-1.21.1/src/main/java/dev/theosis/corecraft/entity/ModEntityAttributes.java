package dev.theosis.corecraft.entity;

import net.neoforged.fml.common.EventBusSubscriber;

import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = "corecraft", bus = EventBusSubscriber.Bus.MOD)
public final class ModEntityAttributes {
    private ModEntityAttributes() {}

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(EntityRegistry.ADVANCED_ARCTIC_SOLDIER.get(), AdvancedSoldier.createAttributes().build());
        event.put(EntityRegistry.ANIMATED_SOLDIER.get(), AnimatedSoldier.createAttributes().build());
        event.put(EntityRegistry.ADVANCED_ARCTIC_VILLAGER.get(), Villager.createAttributes().build());
        event.put(EntityRegistry.ADVANCED_MESA_VILLAGER.get(), Villager.createAttributes().build());
    }
}
