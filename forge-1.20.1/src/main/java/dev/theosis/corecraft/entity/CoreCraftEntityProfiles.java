package dev.theosis.corecraft.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.entity.MobCategory;

/**
 * Runtime view of source-derived Core Craft Bedrock entity properties.
 *
 * The compact JSON stores each profile as:
 * [role index, MobCategory index, width, height, max health, attack damage].
 * Profiles are generated from the original Core Craft 1.2.10 BP/RP by the
 * repository source audit. Source health values above Minecraft's attribute
 * ceiling are clamped here rather than silently changed in the source manifest.
 */
public final class CoreCraftEntityProfiles {
    private static final String RESOURCE = "/data/corecraft/entity_profiles.json";
    private static final String[] ROLES = {
        "NPC", "CREATURE", "HOSTILE", "PROJECTILE", "VILLAGER", "ANIMAL", "UTILITY", "VEHICLE", "UNRESOLVED"
    };
    private static final MobCategory[] CATEGORIES = {
        MobCategory.CREATURE, MobCategory.MONSTER, MobCategory.MISC
    };
    private static final Map<String, Profile> PROFILES = load();

    private CoreCraftEntityProfiles() {}

    public record Profile(
        String role,
        MobCategory category,
        float width,
        float height,
        double maxHealth,
        double attackDamage
    ) {}

    public static Profile get(String id) {
        Profile profile = PROFILES.get(id);
        if (profile == null) {
            throw new IllegalArgumentException("Missing Core Craft source entity profile: " + id);
        }
        return profile;
    }

    public static MobCategory mobCategory(String id) {
        return get(id).category();
    }

    public static float width(String id) {
        return get(id).width();
    }

    public static float height(String id) {
        return get(id).height();
    }

    public static int size() {
        return PROFILES.size();
    }

    /** Number of profiles backed by an entity definition in the uploaded BP. */
    public static int sourceSize() {
        return (int) PROFILES.values().stream().filter(profile -> !profile.role().equals("UNRESOLVED")).count();
    }

    public static Map<String, Profile> all() {
        return Collections.unmodifiableMap(PROFILES);
    }

    private static Map<String, Profile> load() {
        InputStream stream = CoreCraftEntityProfiles.class.getResourceAsStream(RESOURCE);
        if (stream == null) {
            throw new ExceptionInInitializerError("Missing bundled entity profile resource " + RESOURCE);
        }

        Map<String, Profile> profiles = new LinkedHashMap<>();
        try (InputStream input = stream;
             InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            int schema = root.get("schema_version").getAsInt();
            if (schema != 1) {
                throw new IllegalStateException("Unsupported Core Craft entity profile schema: " + schema);
            }

            JsonObject entries = root.getAsJsonObject("profiles");
            JsonObject legacyFallbacks = root.getAsJsonObject("legacy_fallbacks");
            if (entries == null || legacyFallbacks == null) {
                throw new IllegalStateException("Entity profile resource must contain source profiles and legacy fallbacks");
            }
            readEntries(entries, profiles);
            readEntries(legacyFallbacks, profiles);
        } catch (IOException | RuntimeException exception) {
            throw new ExceptionInInitializerError(exception);
        }

        if (profiles.isEmpty()) {
            throw new ExceptionInInitializerError("Core Craft entity profile resource is empty");
        }
        return Collections.unmodifiableMap(profiles);
    }

    private static void readEntries(JsonObject entries, Map<String, Profile> profiles) {
        for (Map.Entry<String, JsonElement> entry : entries.entrySet()) {
            JsonArray values = entry.getValue().getAsJsonArray();
            if (values.size() != 6) {
                throw new IllegalStateException("Invalid profile tuple for " + entry.getKey());
            }
            int roleIndex = values.get(0).getAsInt();
            int categoryIndex = values.get(1).getAsInt();
            if (roleIndex < 0 || roleIndex >= ROLES.length
                || categoryIndex < 0 || categoryIndex >= CATEGORIES.length) {
                throw new IllegalStateException("Invalid role/category index for " + entry.getKey());
            }

            float width = bounded(values.get(2).getAsFloat(), 0.05F, 16.0F);
            float height = bounded(values.get(3).getAsFloat(), 0.05F, 32.0F);
            double health = bounded(values.get(4).getAsDouble(), 1.0D, 1024.0D);
            double damage = bounded(values.get(5).getAsDouble(), 0.0D, 2048.0D);
            Profile profile = new Profile(ROLES[roleIndex], CATEGORIES[categoryIndex],
                width, height, health, damage);
            if (profiles.putIfAbsent(entry.getKey(), profile) != null) {
                throw new IllegalStateException("Duplicate Core Craft entity profile: " + entry.getKey());
            }
        }
    }

    private static float bounded(float value, float min, float max) {
        if (!Float.isFinite(value)) {
            throw new IllegalStateException("Non-finite entity profile number");
        }
        return Math.max(min, Math.min(max, value));
    }

    private static double bounded(double value, double min, double max) {
        if (!Double.isFinite(value)) {
            throw new IllegalStateException("Non-finite entity profile number");
        }
        return Math.max(min, Math.min(max, value));
    }
}
