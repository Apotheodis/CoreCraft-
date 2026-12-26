package dev.theosis.corecraft.systems;

import dev.theosis.corecraft.registry.ParticleRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;

@Mod.EventBusSubscriber(modid = "corecraft")
public class PortalSystem {
    private static final Set<BlockPos> ACTIVE_PORTALS = new HashSet<>();

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getPlacedBlock().getBlock() == Blocks.END_PORTAL && event.getLevel() instanceof ServerLevel level) {
            BlockPos pos = event.getPos();
            ACTIVE_PORTALS.add(pos);
            level.sendParticles(ParticleRegistry.PORTAL_FIRE_FLY.get(), pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 5, 0.2, 0.2, 0.2, 0.01);
            level.sendParticles(ParticleRegistry.PORTAL_X.get(), pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 2, 3, 0, 0, 0, 0);
            level.sendParticles(ParticleRegistry.PORTAL_Z.get(), pos.getX() + 2, pos.getY() + 1, pos.getZ() + 0.5, 3, 0, 0, 0, 0);
        }
    }
}
