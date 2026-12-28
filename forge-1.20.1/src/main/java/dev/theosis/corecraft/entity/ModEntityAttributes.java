package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.world.entity.npc.Villager;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

public final class ModEntityAttributes {
    private ModEntityAttributes() {}

    @Mod.EventBusSubscriber(modid = "corecraft", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void registerAttributes(EntityAttributeCreationEvent event) {
            event.put(EntityRegistry.ADVANCED_ARCTIC_SOLDIER.get(), AdvancedSoldier.createAttributes().build());
            event.put(EntityRegistry.ANIMATED_SOLDIER.get(), AnimatedSoldier.createAttributes().build());
            event.put(EntityRegistry.ADVANCED_ARCTIC_VILLAGER.get(), Villager.createAttributes().build());
            event.put(EntityRegistry.ADVANCED_MESA_VILLAGER.get(), Villager.createAttributes().build());
            event.put(EntityRegistry.QUEST_MASTER.get(), Villager.createAttributes().build());
            event.put(EntityRegistry.ENDER_BAT.get(), EnderBat.createAttributes().build());
            event.put(EntityRegistry.END_SPIRIT.get(), SpiritMob.createAttributes().build());
            event.put(EntityRegistry.FIRE_SPIRIT.get(), SpiritMob.createAttributes().build());
            event.put(EntityRegistry.ICE_SPIRIT.get(), SpiritMob.createAttributes().build());
            event.put(EntityRegistry.LIGHTNING_SPIRIT.get(), SpiritMob.createAttributes().build());
            event.put(EntityRegistry.POISON_SPIRIT.get(), SpiritMob.createAttributes().build());
            event.put(EntityRegistry.SOUL_SPIRIT.get(), SpiritMob.createAttributes().build());
            for (var e : EntityRegistry.GENERATED_SOLDIERS) event.put(e.get(), AdvancedSoldier.createAttributes().build());
            for (var e : EntityRegistry.GENERATED_VILLAGERS) event.put(e.get(), Villager.createAttributes().build());
            for (var e : EntityRegistry.GENERATED_BULK) event.put(e.get(), CoreCraftEntity.createAttributes(e.getId().getPath()).build());
        }
    }

    @Mod.EventBusSubscriber(modid = "corecraft")
    public static final class GameBus {
        private GameBus() {}

        @SubscribeEvent
        public static void onJoin(EntityJoinLevelEvent event) {
            if (!event.getLevel().isClientSide() && event.getEntity() instanceof AbstractSoldier soldier) {
                soldier.applyConfiguredStats();
            }
        }
    }
}
