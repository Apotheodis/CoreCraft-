package dev.theosis.corecraft.systems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Quest system now uses FTB Quests instead of the original Bedrock quest modules.
 * FTB Quests is a hard dependency.
 * Quest chapters, tasks, and rewards are defined in config/ftbquests/ or via the FTB Quests editor.
 */
@Mod.EventBusSubscriber(modid = "corecraft")
public class QuestSystem {
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // FTB Quests handles progression automatically.
            // Optional: grant starting quests or check chapter progress via FTB Quests API.
        }
    }
}
