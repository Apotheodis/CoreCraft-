package dev.theosis.corecraft.systems;

import net.neoforged.fml.common.EventBusSubscriber;

import dev.theosis.corecraft.registry.ParticleRegistry;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Tracks placed end-portal blocks per dimension and emits portal particles.
 * Positions are packed longs so the tick path does not allocate BlockPos instances.
 */
@EventBusSubscriber(modid = "corecraft")
public final class PortalSystem {
    private static final Map<ResourceKey<Level>, LongOpenHashSet> ACTIVE_PORTALS = new HashMap<>();
    private static final BlockPos.MutableBlockPos CURSOR = new BlockPos.MutableBlockPos();

    private PortalSystem() {}

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getPlacedBlock().getBlock() == Blocks.END_PORTAL && event.getLevel() instanceof ServerLevel level) {
            portals(level).add(event.getPos().asLong());
            spawnPortalParticles(level, event.getPos().getX(), event.getPos().getY(), event.getPos().getZ());
        }
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getState().getBlock() == Blocks.END_PORTAL && event.getLevel() instanceof ServerLevel level) {
            LongOpenHashSet set = ACTIVE_PORTALS.get(level.dimension());
            if (set != null) {
                set.remove(event.getPos().asLong());
            }
        }
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (level.getGameTime() % 10L != 0L) {
            return;
        }
        LongOpenHashSet set = ACTIVE_PORTALS.get(level.dimension());
        if (set == null || set.isEmpty()) {
            return;
        }
        LongIterator it = set.iterator();
        while (it.hasNext()) {
            long packed = it.nextLong();
            CURSOR.set(BlockPos.getX(packed), BlockPos.getY(packed), BlockPos.getZ(packed));
            if (!level.isLoaded(CURSOR) || !level.getBlockState(CURSOR).is(Blocks.END_PORTAL)) {
                it.remove();
                continue;
            }
            spawnPortalParticles(level, CURSOR.getX(), CURSOR.getY(), CURSOR.getZ());
        }
    }

    private static LongOpenHashSet portals(ServerLevel level) {
        return ACTIVE_PORTALS.computeIfAbsent(level.dimension(), key -> new LongOpenHashSet());
    }

    private static void spawnPortalParticles(ServerLevel level, int x, int y, int z) {
        level.sendParticles(ParticleRegistry.PORTAL_FIRE_FLY.get(), x + 0.5D, y + 1.0D, z + 0.5D, 3, 0.2D, 0.2D, 0.2D, 0.01D);
        level.sendParticles(ParticleRegistry.PORTAL_X.get(), x + 0.5D, y + 0.6D, z + 0.5D, 1, 0.35D, 0.05D, 0.02D, 0.0D);
        level.sendParticles(ParticleRegistry.PORTAL_Z.get(), x + 0.5D, y + 0.6D, z + 0.5D, 1, 0.02D, 0.05D, 0.35D, 0.0D);
    }
}
