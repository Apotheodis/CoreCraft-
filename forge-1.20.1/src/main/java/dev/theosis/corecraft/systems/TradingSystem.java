package dev.theosis.corecraft.systems;

import dev.theosis.corecraft.entity.AdvancedVillager;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Custom villagers use the vanilla merchant screen. This hook only records the
 * interaction; it does not cancel vanilla trading.
 */
@Mod.EventBusSubscriber(modid = "corecraft")
public final class TradingSystem {
    private TradingSystem() {}

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof AdvancedVillager && event.getLevel().isClientSide) {
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}
