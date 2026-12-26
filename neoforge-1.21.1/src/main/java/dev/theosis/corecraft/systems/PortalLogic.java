package dev.theosis.corecraft.systems;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;

import java.util.UUID;

/**
 * Loader- and world-independent portal bookkeeping: per-entity teleport cooldowns and
 * coordinate packing helpers. Kept free of level state so it is unit-testable from selfTest.
 */
public final class PortalLogic {
    private PortalLogic() {}

    /** Per-entity cooldown table keyed by UUID halves, storing the game tick when the cooldown ends. */
    public static final class Cooldowns {
        private final Long2LongOpenHashMap hi = new Long2LongOpenHashMap();

        public boolean isCoolingDown(UUID id, long now) {
            long key = key(id);
            if (!hi.containsKey(key)) {
                return false;
            }
            if (hi.get(key) <= now) {
                hi.remove(key);
                return false;
            }
            return true;
        }

        public void start(UUID id, long now, int cooldownTicks) {
            if (cooldownTicks <= 0) {
                hi.remove(key(id));
                return;
            }
            hi.put(key(id), now + cooldownTicks);
        }

        public long remaining(UUID id, long now) {
            long key = key(id);
            return hi.containsKey(key) ? Math.max(0L, hi.get(key) - now) : 0L;
        }

        public void clear() {
            hi.clear();
        }

        public int size() {
            return hi.size();
        }

        /** Drop expired entries so the table cannot grow without bound on busy servers. */
        public void purgeExpired(long now) {
            hi.long2LongEntrySet().removeIf(e -> e.getLongValue() <= now);
        }

        private static long key(UUID id) {
            long a = id.getMostSignificantBits();
            long b = id.getLeastSignificantBits();
            long mixed = a ^ Long.rotateLeft(b, 29) ^ (b * 0x9E3779B97F4A7C15L);
            return mixed;
        }
    }

    /** Packs block coordinates exactly like {@code BlockPos.asLong()} (26/12/26 bits). */
    public static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (long) (y & 0xFFF);
    }

    public static int unpackX(long packed) {
        return (int) (packed << 0 >> 38);
    }

    public static int unpackY(long packed) {
        return (int) (packed << 52 >> 52);
    }

    public static int unpackZ(long packed) {
        return (int) (packed << 26 >> 38);
    }

    /** Scales a base particle count by density, keeping at least one particle when density > 0. */
    public static int scaleParticles(int base, double density) {
        if (density <= 0.0D || base <= 0) {
            return 0;
        }
        return Math.max(1, (int) Math.round(base * density));
    }
}
