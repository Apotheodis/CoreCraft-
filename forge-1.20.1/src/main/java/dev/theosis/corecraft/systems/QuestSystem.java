package dev.theosis.corecraft.systems;

import dev.theosis.corecraft.CoreCraftMod;
import dev.theosis.corecraft.compat.FtbQuestsBridge;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Progression entry point. Standalone progression uses vanilla advancements under
 * {@code data/corecraft/advancements/}. FTB Quests is optional and reached only through
 * {@link FtbQuestsBridge}.
 */
@Mod.EventBusSubscriber(modid = "corecraft")
public final class QuestSystem {
    private QuestSystem() {}

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer) {
            CoreCraftMod.LOGGER.debug("Core Craft progression active (advancements; FTB Quests bridge: {})", FtbQuestsBridge.state());
        }
    }
}
