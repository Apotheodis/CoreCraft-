package dev.theosis.corecraft.client;

import dev.theosis.corecraft.client.model.AnimatedSoldierAnimator;
import dev.theosis.corecraft.client.renderer.AdvancedSoldierRenderer;
import dev.theosis.corecraft.client.renderer.AnimatedSoldierRenderer;
import dev.theosis.corecraft.client.renderer.QuestMasterRenderer;
import dev.theosis.corecraft.registry.EntityRegistry;
import dev.theosis.corecraft.registry.ParticleRegistry;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "corecraft", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EntityRegistry.ADVANCED_ARCTIC_SOLDIER.get(), AdvancedSoldierRenderer::new);
        event.registerEntityRenderer(EntityRegistry.ANIMATED_SOLDIER.get(), AnimatedSoldierRenderer::new);
        event.registerEntityRenderer(EntityRegistry.ADVANCED_ARCTIC_VILLAGER.get(), VillagerRenderer::new);
        event.registerEntityRenderer(EntityRegistry.ADVANCED_MESA_VILLAGER.get(), VillagerRenderer::new);
        event.registerEntityRenderer(EntityRegistry.QUEST_MASTER.get(), QuestMasterRenderer::new);
    }

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ParticleRegistry.PORTAL_FIRE_FLY.get(), FlameParticle.Provider::new);
        event.registerSpriteSet(ParticleRegistry.PORTAL_X.get(), FlameParticle.Provider::new);
        event.registerSpriteSet(ParticleRegistry.PORTAL_Z.get(), FlameParticle.Provider::new);
    }
}
