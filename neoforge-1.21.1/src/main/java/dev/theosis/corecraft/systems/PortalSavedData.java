package dev.theosis.corecraft.systems;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Map;
import java.util.TreeMap;

/**
 * World-persistent, dimension-scoped portal registry.
 * Stored in the overworld data storage as {@code corecraft_portals.dat} so links across
 * dimensions live in one place and survive save/reload.
 *
 * Each portal is identified by (dimension id, packed BlockPos). A portal may link to one
 * destination portal in any dimension.
 */
public final class PortalSavedData extends SavedData {
    public static final String NAME = "corecraft_portals";

    /** dimension id -> packed positions */
    private final Map<String, LongOpenHashSet> portals = new TreeMap<>();
    /** dimension id -> packed position -> packed destination (dimension index + pos) */
    private final Map<String, Long2ObjectOpenHashMap<Link>> links = new TreeMap<>();

    public record Link(String dimension, long pos) {}

    public PortalSavedData() {}

    public static final SavedData.Factory<PortalSavedData> FACTORY =
        new SavedData.Factory<>(PortalSavedData::new, PortalSavedData::load, null);

    public static PortalSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        PortalSavedData data = new PortalSavedData();
        ListTag list = tag.getList("portals", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            String dim = entry.getString("dim");
            long pos = entry.getLong("pos");
            if (dim.isEmpty()) {
                continue;
            }
            data.portals.computeIfAbsent(dim, k -> new LongOpenHashSet()).add(pos);
            if (entry.contains("link_dim")) {
                data.links.computeIfAbsent(dim, k -> new Long2ObjectOpenHashMap<>())
                    .put(pos, new Link(entry.getString("link_dim"), entry.getLong("link_pos")));
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<String, LongOpenHashSet> e : portals.entrySet()) {
            long[] sorted = e.getValue().toLongArray();
            java.util.Arrays.sort(sorted);
            Long2ObjectOpenHashMap<Link> dimLinks = links.get(e.getKey());
            for (long pos : sorted) {
                CompoundTag entry = new CompoundTag();
                entry.putString("dim", e.getKey());
                entry.putLong("pos", pos);
                Link link = dimLinks == null ? null : dimLinks.get(pos);
                if (link != null) {
                    entry.putString("link_dim", link.dimension());
                    entry.putLong("link_pos", link.pos());
                }
                list.add(entry);
            }
        }
        tag.put("portals", list);
        return tag;
    }

    public static PortalSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public boolean addPortal(String dimension, long pos) {
        boolean added = portals.computeIfAbsent(dimension, k -> new LongOpenHashSet()).add(pos);
        if (added) {
            setDirty();
        }
        return added;
    }

    public boolean removePortal(String dimension, long pos) {
        LongOpenHashSet set = portals.get(dimension);
        if (set == null || !set.remove(pos)) {
            return false;
        }
        Long2ObjectOpenHashMap<Link> dimLinks = links.get(dimension);
        if (dimLinks != null) {
            dimLinks.remove(pos);
        }
        // Drop dangling links that pointed at the removed portal.
        for (Long2ObjectOpenHashMap<Link> m : links.values()) {
            m.long2ObjectEntrySet().removeIf(e -> e.getValue().pos() == pos && e.getValue().dimension().equals(dimension));
        }
        setDirty();
        return true;
    }

    public boolean contains(String dimension, long pos) {
        LongOpenHashSet set = portals.get(dimension);
        return set != null && set.contains(pos);
    }

    public void link(String fromDim, long fromPos, String toDim, long toPos) {
        addPortal(fromDim, fromPos);
        addPortal(toDim, toPos);
        links.computeIfAbsent(fromDim, k -> new Long2ObjectOpenHashMap<>()).put(fromPos, new Link(toDim, toPos));
        setDirty();
    }

    public Link getLink(String dimension, long pos) {
        Long2ObjectOpenHashMap<Link> m = links.get(dimension);
        return m == null ? null : m.get(pos);
    }

    public LongOpenHashSet portalsIn(String dimension) {
        LongOpenHashSet set = portals.get(dimension);
        return set == null ? new LongOpenHashSet() : set;
    }

    public int totalPortals() {
        int n = 0;
        for (LongOpenHashSet s : portals.values()) {
            n += s.size();
        }
        return n;
    }

    public int dimensionCount() {
        return portals.size();
    }

    /**
     * Finds the nearest portal in another dimension to use as an automatic destination.
     * Returns null when no portal exists outside {@code dimension}.
     */
    public Link findAutoDestination(String dimension, long pos) {
        int x = PortalLogic.unpackX(pos);
        int z = PortalLogic.unpackZ(pos);
        Link best = null;
        long bestDist = Long.MAX_VALUE;
        for (Map.Entry<String, LongOpenHashSet> e : portals.entrySet()) {
            if (e.getKey().equals(dimension)) {
                continue;
            }
            LongIterator it = e.getValue().iterator();
            while (it.hasNext()) {
                long p = it.nextLong();
                long dx = PortalLogic.unpackX(p) - x;
                long dz = PortalLogic.unpackZ(p) - z;
                long d = dx * dx + dz * dz;
                if (d < bestDist) {
                    bestDist = d;
                    best = new Link(e.getKey(), p);
                }
            }
        }
        return best;
    }
}
