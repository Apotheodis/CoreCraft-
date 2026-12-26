package dev.theosis.corecraft.systems;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Skeleton for the Bedrock portal system (end portal tracking + particle VFX).
 * From script: tracks end_portal positions via dynamic properties and spawns cc:portal_* particles.
 */
@Mod.EventBusSubscriber(modid = "corecraft")
public class PortalSystem {
    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getPlacedBlock().getBlock() == Blocks.END_PORTAL) {
            BlockPos pos = event.getPos();
            if (event.getLevel() instanceof ServerLevel level) {
                // TODO: track portal, spawn particles (PORTAL_FIRE_FLY, PORTAL_X, PORTAL_Z)
                // level.sendParticles(...)
            }
        }
    }
}
