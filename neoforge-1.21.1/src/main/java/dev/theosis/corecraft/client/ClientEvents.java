package dev.theosis.corecraft.client;

import net.neoforged.fml.common.EventBusSubscriber;

import dev.theosis.corecraft.client.BedrockEntityAssets;
import dev.theosis.corecraft.client.model.AnimatedSoldierAnimator;
import dev.theosis.corecraft.client.renderer.AdvancedSoldierRenderer;
import dev.theosis.corecraft.client.renderer.BedrockEntityRenderer;
import dev.theosis.corecraft.client.renderer.AnimatedSoldierRenderer;
import dev.theosis.corecraft.client.renderer.CoreCraftEntityRenderer;
import dev.theosis.corecraft.client.renderer.QuestMasterRenderer;
import dev.theosis.corecraft.registry.EntityRegistry;
import dev.theosis.corecraft.registry.ParticleRegistry;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = "corecraft", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (BedrockEntityAssets.contains(EntityRegistry.ADVANCED_ARCTIC_SOLDIER.getId().getPath())) {
            event.registerEntityRenderer(EntityRegistry.ADVANCED_ARCTIC_SOLDIER.get(), ctx -> new BedrockEntityRenderer<>(ctx, "advanced_arctic_soldier"));
        } else {
            event.registerEntityRenderer(EntityRegistry.ADVANCED_ARCTIC_SOLDIER.get(), AdvancedSoldierRenderer::new);
        }
        event.registerEntityRenderer(EntityRegistry.ANIMATED_SOLDIER.get(), AnimatedSoldierRenderer::new);
        if (BedrockEntityAssets.contains(EntityRegistry.ADVANCED_ARCTIC_VILLAGER.getId().getPath())) {
            event.registerEntityRenderer(EntityRegistry.ADVANCED_ARCTIC_VILLAGER.get(), ctx -> new BedrockEntityRenderer<>(ctx, "advanced_arctic_villager"));
        } else {
            event.registerEntityRenderer(EntityRegistry.ADVANCED_ARCTIC_VILLAGER.get(), VillagerRenderer::new);
        }
        if (BedrockEntityAssets.contains(EntityRegistry.ADVANCED_MESA_VILLAGER.getId().getPath())) {
            event.registerEntityRenderer(EntityRegistry.ADVANCED_MESA_VILLAGER.get(), ctx -> new BedrockEntityRenderer<>(ctx, "advanced_mesa_villager"));
        } else {
            event.registerEntityRenderer(EntityRegistry.ADVANCED_MESA_VILLAGER.get(), VillagerRenderer::new);
        }
        event.registerEntityRenderer(EntityRegistry.QUEST_MASTER.get(), QuestMasterRenderer::new);
        event.registerEntityRenderer(EntityRegistry.SLINGSHOT_PROJECTILE.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(EntityRegistry.THROWN_BANANA.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(EntityRegistry.SNOWBALL.get(), ThrownItemRenderer::new);
        if (BedrockEntityAssets.contains("rock_projectile")) {
            event.registerEntityRenderer(EntityRegistry.ROCK_PROJECTILE.get(), ctx -> new BedrockEntityRenderer<>(ctx, "rock_projectile"));
        } else {
            event.registerEntityRenderer(EntityRegistry.ROCK_PROJECTILE.get(), ThrownItemRenderer::new);
        }
        if (BedrockEntityAssets.contains("ice_rock_projectile")) {
            event.registerEntityRenderer(EntityRegistry.ICE_ROCK_PROJECTILE.get(), ctx -> new BedrockEntityRenderer<>(ctx, "ice_rock_projectile"));
        } else {
            event.registerEntityRenderer(EntityRegistry.ICE_ROCK_PROJECTILE.get(), ThrownItemRenderer::new);
        }
        if (BedrockEntityAssets.contains("mesa_rock_projectile")) {
            event.registerEntityRenderer(EntityRegistry.MESA_ROCK_PROJECTILE.get(), ctx -> new BedrockEntityRenderer<>(ctx, "mesa_rock_projectile"));
        } else {
            event.registerEntityRenderer(EntityRegistry.MESA_ROCK_PROJECTILE.get(), ThrownItemRenderer::new);
        }
        event.registerEntityRenderer(EntityRegistry.THROWN_COPPER_JAVELIN.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(EntityRegistry.THROWN_DIAMOND_JAVELIN.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(EntityRegistry.THROWN_GOLD_JAVELIN.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(EntityRegistry.THROWN_IRON_JAVELIN.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(EntityRegistry.THROWN_NETHERITE_JAVELIN.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(EntityRegistry.THROWN_POISON_JAVELIN.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(EntityRegistry.THROWN_STONE_JAVELIN.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(EntityRegistry.THROWN_WOODEN_JAVELIN.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(EntityRegistry.END_SPIRIT.get(), ctx -> new BedrockEntityRenderer<>(ctx, "end_spirit"));
        event.registerEntityRenderer(EntityRegistry.FIRE_SPIRIT.get(), ctx -> new BedrockEntityRenderer<>(ctx, "fire_spirit"));
        event.registerEntityRenderer(EntityRegistry.ICE_SPIRIT.get(), ctx -> new BedrockEntityRenderer<>(ctx, "ice_spirit"));
        event.registerEntityRenderer(EntityRegistry.LIGHTNING_SPIRIT.get(), ctx -> new BedrockEntityRenderer<>(ctx, "lightning_spirit"));
        event.registerEntityRenderer(EntityRegistry.POISON_SPIRIT.get(), ctx -> new BedrockEntityRenderer<>(ctx, "poison_spirit"));
        event.registerEntityRenderer(EntityRegistry.SOUL_SPIRIT.get(), ctx -> new BedrockEntityRenderer<>(ctx, "soul_spirit"));

        for (var e : EntityRegistry.GENERATED_SOLDIERS) {
            if (BedrockEntityAssets.contains(e.getId().getPath())) {
                event.registerEntityRenderer(e.get(), ctx -> new BedrockEntityRenderer<>(ctx, e.getId().getPath()));
            } else {
                event.registerEntityRenderer(e.get(), AdvancedSoldierRenderer::new);
            }
        }
        for (var e : EntityRegistry.GENERATED_VILLAGERS) {
            if (BedrockEntityAssets.contains(e.getId().getPath())) {
                event.registerEntityRenderer(e.get(), ctx -> new BedrockEntityRenderer<>(ctx, e.getId().getPath()));
            } else {
                event.registerEntityRenderer(e.get(), net.minecraft.client.renderer.entity.VillagerRenderer::new);
            }
        }
        if (BedrockEntityAssets.contains("web_projectile")) {
            event.registerEntityRenderer(EntityRegistry.WEB_PROJECTILE.get(), ctx -> new BedrockEntityRenderer<>(ctx, "web_projectile"));
        } else {
            event.registerEntityRenderer(EntityRegistry.WEB_PROJECTILE.get(), ThrownItemRenderer::new);
        }

        if (BedrockEntityAssets.contains("fire_web_projectile")) {
            event.registerEntityRenderer(EntityRegistry.FIRE_WEB_PROJECTILE.get(), ctx -> new BedrockEntityRenderer<>(ctx, "fire_web_projectile"));
        } else {
            event.registerEntityRenderer(EntityRegistry.FIRE_WEB_PROJECTILE.get(), ThrownItemRenderer::new);
        }

        if (BedrockEntityAssets.contains("ice_web_projectile")) {
            event.registerEntityRenderer(EntityRegistry.ICE_WEB_PROJECTILE.get(), ctx -> new BedrockEntityRenderer<>(ctx, "ice_web_projectile"));
        } else {
            event.registerEntityRenderer(EntityRegistry.ICE_WEB_PROJECTILE.get(), ThrownItemRenderer::new);
        }

        event.registerEntityRenderer(EntityRegistry.ENDER_BAT.get(), ctx -> new BedrockEntityRenderer<>(ctx, "ender_bat"));
        event.registerEntityRenderer(EntityRegistry.ENDER_BAT_PROJECTILE.get(), ctx -> new BedrockEntityRenderer<>(ctx, "ender_bat_projectile"));

        registerBoatRenderer(event, EntityRegistry.CACTUS_BOAT.get(), "cactus_boat", false);
        registerBoatRenderer(event, EntityRegistry.END_SPIRE_BOAT.get(), "end_spire_boat", false);
        registerBoatRenderer(event, EntityRegistry.PALM_BOAT.get(), "palm_boat", false);
        registerBoatRenderer(event, EntityRegistry.UMBRAL_END_SPIRE_BOAT.get(), "umbral_end_spire_boat", false);
        registerBoatRenderer(event, EntityRegistry.CACTUS_CHEST_BOAT.get(), "cactus_chest_boat", true);
        registerBoatRenderer(event, EntityRegistry.END_SPIRE_CHEST_BOAT.get(), "end_spire_chest_boat", true);
        registerBoatRenderer(event, EntityRegistry.PALM_CHEST_BOAT.get(), "palm_chest_boat", true);
        registerBoatRenderer(event, EntityRegistry.UMBRAL_END_SPIRE_CHEST_BOAT.get(), "umbral_end_spire_chest_boat", true);

        for (var e : EntityRegistry.GENERATED_BULK) {
            if (BedrockEntityAssets.contains(e.getId().getPath())) {
                event.registerEntityRenderer(e.get(), ctx -> new BedrockEntityRenderer<>(ctx, e.getId().getPath()));
            } else {
                event.registerEntityRenderer(e.get(), dev.theosis.corecraft.client.renderer.CoreCraftEntityRenderer::new);
            }
        }
    }

    private static void registerBoatRenderer(EntityRenderersEvent.RegisterRenderers event,
                                              EntityType<Boat> entityType, String entityId, boolean chestBoat) {
        if (BedrockEntityAssets.contains(entityId)) {
            event.registerEntityRenderer(entityType, ctx -> new BedrockEntityRenderer<>(ctx, entityId));
        } else {
            event.registerEntityRenderer(entityType, ctx -> new BoatRenderer(ctx, chestBoat));
        }
    }

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ParticleRegistry.PORTAL_FIRE_FLY.get(), FlameParticle.Provider::new);
        event.registerSpriteSet(ParticleRegistry.PORTAL_X.get(), FlameParticle.Provider::new);
        event.registerSpriteSet(ParticleRegistry.PORTAL_Z.get(), FlameParticle.Provider::new);
    }
}
