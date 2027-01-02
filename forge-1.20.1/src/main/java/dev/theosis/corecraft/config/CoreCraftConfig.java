package dev.theosis.corecraft.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.theosis.corecraft.CoreCraftMod;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Core Craft configuration persisted as JSON at {@code config/corecraft.json}.
 * Values are clamped to safe ranges on load, and missing or malformed files fall back to defaults.
 */
public final class CoreCraftConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile Values current = new Values();

    private CoreCraftConfig() {}

    /** Mutable value holder; clamp() enforces ranges. */
    public static final class Values {
        /** Reserved multiplier for future data-driven natural soldier spawn weights; does not affect patrol radius. */
        public double soldierSpawnScaling = 1.0D;
        public double soldierHealthMultiplier = 1.0D;
        public double soldierDamageMultiplier = 1.0D;
        /** Radius in blocks soldiers guard/patrol around their home position. */
        public int soldierPatrolRadius = 12;
        /** Soldiers target hostile monsters that come near them. */
        public boolean soldierGuardHostiles = true;
        /** Ticks before the same entity can be teleported by a portal again. */
        public int portalCooldownTicks = 60;
        /** Multiplier for portal particle counts (0 disables portal particles). */
        public double particleDensity = 1.0D;
        public boolean enableFtbQuestsBridge = true;
        public boolean enableFancyTabSections = true;
        /** Radius in blocks within which a goat horn rallies friendly Core Craft soldiers (clamped 8..96). */
        public int goatHornRallyRadius = 32;
        /** Item ids that can never be used to recruit soldiers, in addition to #corecraft:legendary_weapons. */
        public List<String> legendaryWeapons = new ArrayList<>();
        /** Extra item ids accepted for soldier recruitment, in addition to #corecraft:soldier_weapons. */
        public List<String> extraSoldierWeapons = new ArrayList<>();
        /** Core Craft quest ID -> FTB Quests quest ID (16 hexadecimal digits). Empty by default. */
        public Map<String, String> ftbQuestMappings = new LinkedHashMap<>();

        public Values copy() {
            Values v = new Values();
            v.soldierSpawnScaling = soldierSpawnScaling;
            v.soldierHealthMultiplier = soldierHealthMultiplier;
            v.soldierDamageMultiplier = soldierDamageMultiplier;
            v.soldierPatrolRadius = soldierPatrolRadius;
            v.soldierGuardHostiles = soldierGuardHostiles;
            v.portalCooldownTicks = portalCooldownTicks;
            v.particleDensity = particleDensity;
            v.enableFtbQuestsBridge = enableFtbQuestsBridge;
            v.enableFancyTabSections = enableFancyTabSections;
            v.goatHornRallyRadius = goatHornRallyRadius;
            v.legendaryWeapons = new ArrayList<>(legendaryWeapons);
            v.extraSoldierWeapons = new ArrayList<>(extraSoldierWeapons);
            v.ftbQuestMappings = new LinkedHashMap<>(ftbQuestMappings);
            return v;
        }

        public void clamp() {
            soldierSpawnScaling = clampDouble(soldierSpawnScaling, 0.0D, 4.0D, 1.0D);
            soldierHealthMultiplier = clampDouble(soldierHealthMultiplier, 0.1D, 10.0D, 1.0D);
            soldierDamageMultiplier = clampDouble(soldierDamageMultiplier, 0.0D, 10.0D, 1.0D);
            soldierPatrolRadius = Math.max(2, Math.min(64, soldierPatrolRadius));
            portalCooldownTicks = Math.max(0, Math.min(20 * 60 * 10, portalCooldownTicks));
            particleDensity = clampDouble(particleDensity, 0.0D, 4.0D, 1.0D);
            goatHornRallyRadius = Math.max(8, Math.min(96, goatHornRallyRadius));
            legendaryWeapons = cleanIds(legendaryWeapons);
            extraSoldierWeapons = cleanIds(extraSoldierWeapons);
            ftbQuestMappings = cleanFtbQuestMappings(ftbQuestMappings);
        }
    }

    static double clampDouble(double value, double min, double max, double fallback) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    public static Values get() {
        return current;
    }

    /** Alias used by gameplay code. */
    public static Values values() {
        return current;
    }

    /** Replaces the active values (used by /corecraft reload and tests). */
    public static void set(Values v) {
        v.clamp();
        current = v;
    }

    static List<String> cleanIds(List<String> ids) {
        List<String> out = new ArrayList<>();
        if (ids == null) {
            return out;
        }
        for (String id : ids) {
            if (id == null) {
                continue;
            }
            String t = id.trim().toLowerCase(java.util.Locale.ROOT);
            if (!t.isEmpty() && !out.contains(t)) {
                out.add(t);
            }
        }
        return out;
    }

    static Map<String, String> cleanFtbQuestMappings(Map<String, String> mappings) {
        Map<String, String> out = new LinkedHashMap<>();
        if (mappings == null) return out;
        for (Map.Entry<String, String> entry : mappings.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            String coreCraftId = entry.getKey().trim().toLowerCase(java.util.Locale.ROOT);
            String ftbQuestId = entry.getValue().trim();
            if (coreCraftId.matches("[a-z0-9_.-]{1,64}")
                && ftbQuestId.matches("(?i)[0-9a-f]{16}")) {
                out.put(coreCraftId, ftbQuestId.toUpperCase(java.util.Locale.ROOT));
            }
        }
        return out;
    }

    public static Path defaultPath() {
        return FMLPaths.CONFIGDIR.get().resolve("corecraft.json");
    }

    /** Loads config from the default location, writing defaults if the file does not exist. */
    public static void loadDefault() {
        try {
            current = load(defaultPath(), true);
            CoreCraftMod.LOGGER.info("Core Craft config loaded from {}", defaultPath());
        } catch (RuntimeException e) {
            current = new Values();
            CoreCraftMod.LOGGER.warn("Core Craft config could not be loaded; using defaults", e);
        }
    }

    public static Values load(Path path, boolean writeIfMissing) {
        Values values = new Values();
        if (!Files.isRegularFile(path)) {
            if (writeIfMissing) {
                try {
                    save(path, values);
                } catch (IOException e) {
                    CoreCraftMod.LOGGER.warn("Could not write default Core Craft config to {}", path, e);
                }
            }
            return values;
        }
        try {
            String text = Files.readString(path, StandardCharsets.UTF_8);
            values = fromJson(text);
        } catch (IOException | RuntimeException e) {
            CoreCraftMod.LOGGER.warn("Malformed Core Craft config at {}; using defaults", path, e);
            values = new Values();
        }
        return values;
    }

    public static Values fromJson(String text) {
        Values v = new Values();
        JsonElement root = JsonParser.parseString(text);
        if (!root.isJsonObject()) {
            v.clamp();
            return v;
        }
        JsonObject o = root.getAsJsonObject();
        v.soldierSpawnScaling = getDouble(o, "soldierSpawnScaling", v.soldierSpawnScaling);
        v.soldierHealthMultiplier = getDouble(o, "soldierHealthMultiplier", v.soldierHealthMultiplier);
        v.soldierDamageMultiplier = getDouble(o, "soldierDamageMultiplier", v.soldierDamageMultiplier);
        v.soldierPatrolRadius = (int) getDouble(o, "soldierPatrolRadius", v.soldierPatrolRadius);
        v.soldierGuardHostiles = getBool(o, "soldierGuardHostiles", v.soldierGuardHostiles);
        v.portalCooldownTicks = (int) getDouble(o, "portalCooldownTicks", v.portalCooldownTicks);
        v.particleDensity = getDouble(o, "particleDensity", v.particleDensity);
        v.enableFtbQuestsBridge = getBool(o, "enableFtbQuestsBridge", v.enableFtbQuestsBridge);
        v.enableFancyTabSections = getBool(o, "enableFancyTabSections", v.enableFancyTabSections);
        v.goatHornRallyRadius = (int) getDouble(o, "goatHornRallyRadius", v.goatHornRallyRadius);
        v.legendaryWeapons = getStrings(o, "legendaryWeapons");
        v.extraSoldierWeapons = getStrings(o, "extraSoldierWeapons");
        v.ftbQuestMappings = getStringMap(o, "ftbQuestMappings");
        v.clamp();
        return v;
    }

    public static String toJson(Values v) {
        // Serialize a normalized copy so the first save is already canonical and
        // callers do not observe their mutable config values being changed.
        Values normalized = v.copy();
        normalized.clamp();
        JsonObject o = new JsonObject();
        o.addProperty("soldierSpawnScaling", normalized.soldierSpawnScaling);
        o.addProperty("soldierHealthMultiplier", normalized.soldierHealthMultiplier);
        o.addProperty("soldierDamageMultiplier", normalized.soldierDamageMultiplier);
        o.addProperty("soldierPatrolRadius", normalized.soldierPatrolRadius);
        o.addProperty("soldierGuardHostiles", normalized.soldierGuardHostiles);
        o.addProperty("portalCooldownTicks", normalized.portalCooldownTicks);
        o.addProperty("particleDensity", normalized.particleDensity);
        o.addProperty("enableFtbQuestsBridge", normalized.enableFtbQuestsBridge);
        o.addProperty("enableFancyTabSections", normalized.enableFancyTabSections);
        o.addProperty("goatHornRallyRadius", normalized.goatHornRallyRadius);
        o.add("legendaryWeapons", strings(normalized.legendaryWeapons));
        o.add("extraSoldierWeapons", strings(normalized.extraSoldierWeapons));
        o.add("ftbQuestMappings", stringMap(normalized.ftbQuestMappings));
        return GSON.toJson(o) + "\n";
    }

    public static void save(Path path, Values v) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(path, toJson(v), StandardCharsets.UTF_8);
    }

    private static double getDouble(JsonObject o, String key, double fallback) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        return e.getAsDouble();
    }

    private static List<String> getStrings(JsonObject o, String key) {
        List<String> out = new ArrayList<>();
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonArray()) {
            return out;
        }
        for (JsonElement el : e.getAsJsonArray()) {
            if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                out.add(el.getAsString());
            }
        }
        return out;
    }

    private static Map<String, String> getStringMap(JsonObject o, String key) {
        Map<String, String> out = new LinkedHashMap<>();
        JsonElement element = o.get(key);
        if (element == null || !element.isJsonObject()) return out;
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            JsonElement value = entry.getValue();
            if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                out.put(entry.getKey(), value.getAsString());
            }
        }
        return out;
    }

    private static JsonObject stringMap(Map<String, String> mappings) {
        JsonObject result = new JsonObject();
        if (mappings != null) {
            for (Map.Entry<String, String> entry : mappings.entrySet()) {
                result.addProperty(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    private static JsonArray strings(List<String> ids) {
        JsonArray arr = new JsonArray();
        for (String id : ids) {
            arr.add(id);
        }
        return arr;
    }

    private static boolean getBool(JsonObject o, String key, boolean fallback) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) {
            return fallback;
        }
        return e.getAsBoolean();
    }
}
