package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.world.entity.npc.Villager;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "corecraft", bus = Mod.EventBusSubscriber.Bus.MOD)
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
