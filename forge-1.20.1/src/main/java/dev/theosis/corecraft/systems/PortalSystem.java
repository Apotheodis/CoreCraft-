package dev.theosis.corecraft.systems;

import dev.theosis.corecraft.registry.ParticleRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.TickEvent;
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
            spawnPortalParticles(level, pos);
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level && level.getGameTime() % 10 == 0) {
            for (BlockPos pos : ACTIVE_PORTALS) {
                spawnPortalParticles(level, pos);
            }
        }
    }

    private static void spawnPortalParticles(ServerLevel level, BlockPos pos) {
        level.sendParticles(ParticleRegistry.PORTAL_FIRE_FLY.get(), pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 3, 0.2, 0.2, 0.2, 0.01);
    }
}
