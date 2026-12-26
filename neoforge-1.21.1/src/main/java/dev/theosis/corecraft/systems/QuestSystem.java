package dev.theosis.corecraft.systems;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Quest progression is delegated to FTB Quests when that optional mod is installed.
 * No FTB classes are referenced, so the mod still loads when FTB Quests is absent.
 */
@EventBusSubscriber(modid = "corecraft")
public final class QuestSystem {
    private QuestSystem() {}

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer) {
            // FTB Quests owns chapter progress. Nothing to grant at login.
        }
    }
}
