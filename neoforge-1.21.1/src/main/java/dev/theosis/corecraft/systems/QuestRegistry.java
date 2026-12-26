package dev.theosis.corecraft.systems;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.theosis.corecraft.CoreCraftMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Data-driven Core Craft quest definitions loaded from {@code data/corecraft/quests/*.json}.
 * Four professions (farming, fishing, adventure, mining) by five tiers (common..legendary).
 * Reloaded with datapacks; invalid files are skipped with a warning and the built-in set is used
 * when no valid definition is found.
 */
@EventBusSubscriber(modid = CoreCraftMod.MODID)
public final class QuestRegistry {
    public static final List<String> PROFESSIONS = List.of("farming", "fishing", "adventure", "mining");
    public static final List<String> TIERS = List.of("common", "uncommon", "rare", "epic", "legendary");
    public static final String DIRECTORY = "quests";

    public enum ObjectiveType { COLLECT, KILL }

    /** One quest definition. */
    public record QuestDef(String id, String profession, String tier, String title, ObjectiveType type,
                           String target, int count, int rewardRubies) {
        public int tierIndex() {
            return TIERS.indexOf(tier);
        }
    }

    private static volatile Map<String, QuestDef> quests = builtin();
    private static volatile boolean loadedFromData;

    private QuestRegistry() {}

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener((preparationBarrier, resourceManager, preparationsProfiler, reloadProfiler, backgroundExecutor, gameExecutor) ->
            preparationBarrier.wait(readAll(resourceManager)).thenAcceptAsync(QuestRegistry::apply, gameExecutor));
    }

    private static Map<String, QuestDef> readAll(ResourceManager manager) {
        Map<String, QuestDef> out = new TreeMap<>();
        Map<ResourceLocation, Resource> found;
        try {
            found = manager.listResources(DIRECTORY, rl -> rl.getNamespace().equals(CoreCraftMod.MODID) && rl.getPath().endsWith(".json"));
        } catch (RuntimeException e) {
            CoreCraftMod.LOGGER.warn("Core Craft quest directory could not be listed", e);
            return out;
        }
        for (Map.Entry<ResourceLocation, Resource> e : found.entrySet()) {
            try (Reader reader = new InputStreamReader(e.getValue().open(), StandardCharsets.UTF_8)) {
                QuestDef def = parse(JsonParser.parseReader(reader));
                if (def == null) {
                    CoreCraftMod.LOGGER.warn("Core Craft quest {} is invalid; skipped", e.getKey());
                } else {
                    out.put(def.id(), def);
                }
            } catch (Exception ex) {
                CoreCraftMod.LOGGER.warn("Core Craft quest {} could not be read; skipped", e.getKey(), ex);
            }
        }
        return out;
    }

    private static void apply(Map<String, QuestDef> parsed) {
        if (parsed == null || parsed.isEmpty()) {
            quests = builtin();
            loadedFromData = false;
            CoreCraftMod.LOGGER.info("Core Craft QuestRegistry using {} built-in quests", quests.size());
            return;
        }
        quests = Collections.unmodifiableMap(new LinkedHashMap<>(parsed));
        loadedFromData = true;
        List<String> problems = validateMatrix(quests.values());
        for (String p : problems) {
            CoreCraftMod.LOGGER.warn("Core Craft quest matrix: {}", p);
        }
        CoreCraftMod.LOGGER.info("Core Craft QuestRegistry loaded {} quests from data/corecraft/quests ({} matrix warnings)", quests.size(), problems.size());
    }

    /** Parses one quest file. Returns null when required fields are missing or invalid. */
    public static QuestDef parse(JsonElement root) {
        if (root == null || !root.isJsonObject()) {
            return null;
        }
        JsonObject o = root.getAsJsonObject();
        String id = str(o, "id");
        String profession = lower(str(o, "profession"));
        String tier = lower(str(o, "tier"));
        String title = str(o, "title");
        JsonElement objEl = o.get("objective");
        if (id == null || profession == null || tier == null || objEl == null || !objEl.isJsonObject()) {
            return null;
        }
        if (!id.matches("[a-z0-9_.-]+") || !PROFESSIONS.contains(profession) || !TIERS.contains(tier)) {
            return null;
        }
        JsonObject obj = objEl.getAsJsonObject();
        String typeStr = lower(str(obj, "type"));
        String target = str(obj, "target");
        ObjectiveType type;
        if ("collect".equals(typeStr)) {
            type = ObjectiveType.COLLECT;
        } else if ("kill".equals(typeStr)) {
            type = ObjectiveType.KILL;
        } else {
            return null;
        }
        if (target == null || ResourceLocation.tryParse(target) == null) {
            return null;
        }
        int count = intOr(obj, "count", 1);
        int reward = intOr(o, "reward_rubies", 0);
        if (count < 1 || count > 1024 || reward < 1 || reward > 64) {
            return null;
        }
        return new QuestDef(id, profession, tier, title == null ? id : title, type, target, count, reward);
    }

    /** Checks that every profession/tier combination exists exactly once and rewards rise with tier. */
    public static List<String> validateMatrix(Collection<QuestDef> defs) {
        List<String> problems = new ArrayList<>();
        Map<String, QuestDef> byCombo = new LinkedHashMap<>();
        for (QuestDef d : defs) {
            String key = d.profession() + "/" + d.tier();
            if (byCombo.put(key, d) != null) {
                problems.add("duplicate quest for " + key);
            }
        }
        for (String p : PROFESSIONS) {
            int previous = 0;
            for (String t : TIERS) {
                QuestDef d = byCombo.get(p + "/" + t);
                if (d == null) {
                    problems.add("missing quest for " + p + "/" + t);
                    continue;
                }
                if (d.rewardRubies() <= previous) {
                    problems.add("reward for " + d.id() + " (" + d.rewardRubies() + ") does not exceed previous tier (" + previous + ")");
                }
                previous = d.rewardRubies();
            }
        }
        return problems;
    }

    public static Map<String, QuestDef> all() {
        return quests;
    }

    public static QuestDef get(String id) {
        return id == null ? null : quests.get(id);
    }

    public static boolean isLoadedFromData() {
        return loadedFromData;
    }

    /** Quest ids sorted by profession order, then tier order. */
    public static List<QuestDef> sorted() {
        List<QuestDef> list = new ArrayList<>(quests.values());
        list.sort((a, b) -> {
            int c = Integer.compare(PROFESSIONS.indexOf(a.profession()), PROFESSIONS.indexOf(b.profession()));
            return c != 0 ? c : Integer.compare(a.tierIndex(), b.tierIndex());
        });
        return list;
    }

    /** The built-in 4x5 quest set, identical to the bundled data files. */
    public static Map<String, QuestDef> builtin() {
        Map<String, QuestDef> m = new LinkedHashMap<>();
        add(m, "farming", "common", "First Harvest", ObjectiveType.COLLECT, "minecraft:wheat", 16, 2);
        add(m, "farming", "uncommon", "Root Cellar", ObjectiveType.COLLECT, "minecraft:carrot", 32, 4);
        add(m, "farming", "rare", "Pumpkin Patch", ObjectiveType.COLLECT, "minecraft:pumpkin", 12, 7);
        add(m, "farming", "epic", "Golden Harvest", ObjectiveType.COLLECT, "minecraft:golden_carrot", 8, 12);
        add(m, "farming", "legendary", "Baker's Pride", ObjectiveType.COLLECT, "minecraft:cake", 3, 20);
        add(m, "fishing", "common", "Fresh Catch", ObjectiveType.COLLECT, "minecraft:cod", 12, 2);
        add(m, "fishing", "uncommon", "Salmon Run", ObjectiveType.COLLECT, "minecraft:salmon", 12, 4);
        add(m, "fishing", "rare", "Reef Diver", ObjectiveType.COLLECT, "minecraft:tropical_fish", 4, 7);
        add(m, "fishing", "epic", "Ink Collector", ObjectiveType.COLLECT, "minecraft:ink_sac", 16, 12);
        add(m, "fishing", "legendary", "Heart of the Sea", ObjectiveType.COLLECT, "minecraft:heart_of_the_sea", 1, 20);
        add(m, "adventure", "common", "Night Watch", ObjectiveType.KILL, "minecraft:zombie", 10, 2);
        add(m, "adventure", "uncommon", "Bone Collector", ObjectiveType.KILL, "minecraft:skeleton", 12, 4);
        add(m, "adventure", "rare", "Web Cutter", ObjectiveType.KILL, "minecraft:spider", 12, 7);
        add(m, "adventure", "epic", "Ender Hunter", ObjectiveType.KILL, "minecraft:enderman", 5, 12);
        add(m, "adventure", "legendary", "Withered Bones", ObjectiveType.KILL, "minecraft:wither_skeleton", 8, 20);
        add(m, "mining", "common", "Coal for the Forge", ObjectiveType.COLLECT, "minecraft:coal", 24, 2);
        add(m, "mining", "uncommon", "Iron Veins", ObjectiveType.COLLECT, "minecraft:raw_iron", 16, 4);
        add(m, "mining", "rare", "Golden Seam", ObjectiveType.COLLECT, "minecraft:raw_gold", 12, 7);
        add(m, "mining", "epic", "Diamond Hunter", ObjectiveType.COLLECT, "minecraft:diamond", 5, 12);
        add(m, "mining", "legendary", "Ancient Debris", ObjectiveType.COLLECT, "minecraft:ancient_debris", 3, 20);
        return Collections.unmodifiableMap(m);
    }

    private static void add(Map<String, QuestDef> m, String profession, String tier, String title, ObjectiveType type,
                            String target, int count, int reward) {
        String id = profession + "_" + tier;
        m.put(id, new QuestDef(id, profession, tier, title, type, target, count, reward));
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }

    private static String lower(String s) {
        return s == null ? null : s.toLowerCase(Locale.ROOT);
    }

    private static int intOr(JsonObject o, String key, int fallback) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsInt() : fallback;
    }
}
