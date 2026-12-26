package dev.theosis.corecraft.client;

import dev.theosis.corecraft.registry.ParticleRegistry;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = "corecraft", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientEvents {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var engine = Minecraft.getInstance().particleEngine;
            // Register particle factories for portal VFX
            // engine.register(ParticleRegistry.PORTAL_FIRE_FLY.get(), SpriteParticleRegistration.create(ParticleTypes.FLAME.getType()));
            // Full factories go here once textures are mapped
        });
    }
}
