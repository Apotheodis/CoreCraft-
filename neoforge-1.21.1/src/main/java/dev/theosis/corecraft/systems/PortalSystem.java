package dev.theosis.corecraft.systems;

import dev.theosis.corecraft.CoreCraftMod;
import dev.theosis.corecraft.config.CoreCraftConfig;
import dev.theosis.corecraft.registry.ParticleRegistry;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;


import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dimension-scoped portal tracking backed by {@link PortalSavedData}, so portal positions and
 * links survive save/reload. Tracked portals emit particles and teleport entities standing in
 * them to their linked portal, with per-entity cooldowns and safe-destination checks.
 * Positions are packed longs so the tick path does not allocate BlockPos instances per portal.
 */
@EventBusSubscriber(modid = "corecraft")
public final class PortalSystem {
    private static final Map<ResourceKey<Level>, LongOpenHashSet> ACTIVE_PORTALS = new HashMap<>();
    private static final BlockPos.MutableBlockPos CURSOR = new BlockPos.MutableBlockPos();
    private static final PortalLogic.Cooldowns COOLDOWNS = new PortalLogic.Cooldowns();

    private PortalSystem() {}

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        PortalSavedData data = PortalSavedData.get(level.getServer());
        LongOpenHashSet saved = data.portalsIn(dimId(level));
        LongOpenHashSet active = portals(level);
        active.clear();
        active.addAll(saved);
        if (level.dimension() == Level.OVERWORLD) {
            CoreCraftMod.LOGGER.info("Core Craft PortalSystem restored {} persistent portals across {} dimensions",
                data.totalPortals(), data.dimensionCount());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE_PORTALS.clear();
        COOLDOWNS.clear();
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getPlacedBlock().getBlock() == Blocks.END_PORTAL && event.getLevel() instanceof ServerLevel level) {
            registerPortal(level, event.getPos());
            spawnPortalParticles(level, event.getPos().getX(), event.getPos().getY(), event.getPos().getZ());
        }
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getState().getBlock() == Blocks.END_PORTAL && event.getLevel() instanceof ServerLevel level) {
            unregisterPortal(level, event.getPos());
        }
    }

    /** Registers a portal block persistently and auto-links it to the nearest portal in another dimension. */
    public static void registerPortal(ServerLevel level, BlockPos pos) {
        long packed = pos.asLong();
        portals(level).add(packed);
        PortalSavedData data = PortalSavedData.get(level.getServer());
        String dim = dimId(level);
        data.addPortal(dim, packed);
        if (data.getLink(dim, packed) == null) {
            PortalSavedData.Link dest = data.findAutoDestination(dim, packed);
            if (dest != null) {
                data.link(dim, packed, dest.dimension(), dest.pos());
                if (data.getLink(dest.dimension(), dest.pos()) == null) {
                    data.link(dest.dimension(), dest.pos(), dim, packed);
                }
            }
        }
    }

    public static void unregisterPortal(ServerLevel level, BlockPos pos) {
        LongOpenHashSet set = ACTIVE_PORTALS.get(level.dimension());
        if (set != null) {
            set.remove(pos.asLong());
        }
        PortalSavedData.get(level.getServer()).removePortal(dimId(level), pos.asLong());
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        long time = level.getGameTime();
        if (time % 10L != 0L) {
            return;
        }
        LongOpenHashSet set = ACTIVE_PORTALS.get(level.dimension());
        if (set == null || set.isEmpty()) {
            return;
        }
        PortalSavedData data = null;
        LongIterator it = set.iterator();
        while (it.hasNext()) {
            long packed = it.nextLong();
            int x = BlockPos.getX(packed);
            int y = BlockPos.getY(packed);
            int z = BlockPos.getZ(packed);
            CURSOR.set(x, y, z);
            if (!level.isLoaded(CURSOR)) {
                continue;
            }
            if (!level.getBlockState(CURSOR).is(Blocks.END_PORTAL)) {
                it.remove();
                if (data == null) {
                    data = PortalSavedData.get(level.getServer());
                }
                data.removePortal(dimId(level), packed);
                continue;
            }
            spawnPortalParticles(level, x, y, z);
            if (data == null) {
                data = PortalSavedData.get(level.getServer());
            }
            handleTeleport(level, packed, data, time);
        }
        if (time % 1200L == 0L) {
            COOLDOWNS.purgeExpired(time);
        }
    }

    private static void handleTeleport(ServerLevel level, long packed, PortalSavedData data, long time) {
        int x = BlockPos.getX(packed);
        int y = BlockPos.getY(packed);
        int z = BlockPos.getZ(packed);
        AABB box = new AABB(x, y - 0.5D, z, x + 1.0D, y + 1.0D, z + 1.0D);
        List<Entity> entities = level.getEntities((Entity) null, box, PortalSystem::canTeleport);
        if (entities.isEmpty()) {
            return;
        }
        String dim = dimId(level);
        PortalSavedData.Link link = data.getLink(dim, packed);
        if (link == null) {
            link = data.findAutoDestination(dim, packed);
            if (link == null) {
                return;
            }
            data.link(dim, packed, link.dimension(), link.pos());
        }
        ServerLevel dest = resolveLevel(level.getServer(), link.dimension());
        if (dest == null) {
            return;
        }
        int cooldown = CoreCraftConfig.get().portalCooldownTicks;
        for (Entity entity : entities) {
            if (entity.isPassenger() || COOLDOWNS.isCoolingDown(entity.getUUID(), time)) {
                continue;
            }
            BlockPos safe = findSafeDestination(dest, BlockPos.of(link.pos()));
            if (safe == null) {
                continue;
            }
            COOLDOWNS.start(entity.getUUID(), time, cooldown);
            teleport(entity, dest, safe.getX() + 0.5D, safe.getY(), safe.getZ() + 0.5D);
        }
    }

    private static boolean canTeleport(Entity entity) {
        return entity.isAlive() && !entity.isSpectator() && entity.canChangeDimensions(entity.level(), entity.level());
    }

    private static void teleport(Entity entity, ServerLevel dest, double x, double y, double z) {
        if (entity.level() != dest) {
            Entity moved = entity.changeDimension(new DimensionTransition(dest, new Vec3(x, y, z), Vec3.ZERO,
                entity.getYRot(), entity.getXRot(), DimensionTransition.DO_NOTHING));
            if (moved != null) {
                moved.fallDistance = 0.0F;
            }
            return;
        }
        entity.teleportTo(x, y, z);
        entity.fallDistance = 0.0F;
    }

    /**
     * Finds a safe standing spot next to the destination portal: two passable blocks with a
     * solid, non-hazardous floor. Searches the portal block itself first (portals are passable),
     * then rings of increasing radius. Returns null if nothing safe is found.
     */
    public static BlockPos findSafeDestination(ServerLevel dest, BlockPos portal) {
        dest.getChunk(portal.getX() >> 4, portal.getZ() >> 4);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int radius = 0; radius <= 3; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    for (int dy = 1; dy >= -2; dy--) {
                        cursor.set(portal.getX() + dx, portal.getY() + dy, portal.getZ() + dz);
                        if (isSafe(dest, cursor)) {
                            return cursor.immutable();
                        }
                    }
                }
            }
        }
        return null;
    }

    private static boolean isSafe(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.isLoaded(pos)) {
            return false;
        }
        BlockState feet = level.getBlockState(pos);
        BlockState head = level.getBlockState(pos.above());
        BlockPos belowPos = pos.below();
        BlockState below = level.getBlockState(belowPos);
        if (!feet.getCollisionShape(level, pos).isEmpty() || !head.getCollisionShape(level, pos.above()).isEmpty()) {
            return false;
        }
        if (!feet.getFluidState().isEmpty() || !head.getFluidState().isEmpty()) {
            return false;
        }
        if (below.is(Blocks.MAGMA_BLOCK) || below.is(Blocks.CACTUS) || below.is(Blocks.CAMPFIRE) || below.is(Blocks.FIRE)) {
            return false;
        }
        boolean floor = !below.getCollisionShape(level, belowPos).isEmpty();
        boolean portalFloor = below.is(Blocks.END_PORTAL) || level.getBlockState(pos).is(Blocks.END_PORTAL);
        return floor || portalFloor;
    }

    private static ServerLevel resolveLevel(MinecraftServer server, String dimension) {
        ResourceLocation id = ResourceLocation.tryParse(dimension);
        if (id == null) {
            return null;
        }
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    private static String dimId(ServerLevel level) {
        return level.dimension().location().toString();
    }

    private static LongOpenHashSet portals(ServerLevel level) {
        return ACTIVE_PORTALS.computeIfAbsent(level.dimension(), key -> new LongOpenHashSet());
    }

    private static void spawnPortalParticles(ServerLevel level, int x, int y, int z) {
        double density = CoreCraftConfig.get().particleDensity;
        int fireFlies = PortalLogic.scaleParticles(3, density);
        int axis = PortalLogic.scaleParticles(1, density);
        if (fireFlies > 0) {
            level.sendParticles(ParticleRegistry.PORTAL_FIRE_FLY.get(), x + 0.5D, y + 1.0D, z + 0.5D, fireFlies, 0.2D, 0.2D, 0.2D, 0.01D);
        }
        if (axis > 0) {
            level.sendParticles(ParticleRegistry.PORTAL_X.get(), x + 0.5D, y + 0.6D, z + 0.5D, axis, 0.35D, 0.05D, 0.02D, 0.0D);
            level.sendParticles(ParticleRegistry.PORTAL_Z.get(), x + 0.5D, y + 0.6D, z + 0.5D, axis, 0.02D, 0.05D, 0.35D, 0.0D);
        }
    }
}
