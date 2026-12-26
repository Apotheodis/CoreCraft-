package dev.theosis.corecraft.systems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Skeleton for Bedrock quest / progression system.
 * Script contains extensive quest modules.
 */
@Mod.EventBusSubscriber(modid = "corecraft")
public class QuestSystem {
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // TODO: load dynamic properties equivalent (quest progress)
        }
    }
}
