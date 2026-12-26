package dev.theosis.corecraft.systems;

import net.minecraft.world.entity.npc.Villager;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Skeleton for Bedrock trading / quest / villager economy systems.
 * Script contains extensive trading/cc/villagers/ and quest modules.
 */
@Mod.EventBusSubscriber(modid = "corecraft")
public class TradingSystem {
    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof Villager villager) {
            // TODO: open custom trade UI or quest dialogue based on villager type (arctic, mesa, etc.)
        }
    }
}
