package dev.theosis.corecraft.systems;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.theosis.corecraft.CoreCraftMod;
import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import java.util.Optional;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Data-driven villager trade tables loaded from {@code data/corecraft/trades/corecraft_villager.json}.
 * Reloaded with datapacks. Missing or invalid definitions fall back to built-in defaults.
 */
@EventBusSubscriber(modid = "corecraft")
public final class VillagerTradeSystem {
    public static final ResourceLocation TABLE = ResourceLocation.fromNamespaceAndPath(CoreCraftMod.MODID, "trades/corecraft_villager.json");
    private static final VillagerTrades.ItemListing[] NONE = new VillagerTrades.ItemListing[0];

    /** Parsed, loader-neutral trade definition. */
    public record TradeDef(String buy, int buyCount, String buyB, int buyBCount, String sell, int sellCount,
                           int maxUses, int xp, float priceMultiplier) {}

    private static volatile Map<String, VillagerTrades.ItemListing[]> tables = defaults();
    private static volatile boolean loadedFromData;

    private VillagerTradeSystem() {}

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener((preparationBarrier, resourceManager, preparationsProfiler, reloadProfiler, backgroundExecutor, gameExecutor) ->
            preparationBarrier.wait(readTables(resourceManager)).thenAcceptAsync(VillagerTradeSystem::apply, gameExecutor));
    }

    private static Map<String, List<TradeDef>> readTables(ResourceManager manager) {
        Optional<Resource> resource = manager.getResource(TABLE);
        if (resource.isEmpty()) {
            return null;
        }
        try (Reader reader = new InputStreamReader(resource.get().open(), StandardCharsets.UTF_8)) {
            return parse(JsonParser.parseReader(reader));
        } catch (Exception e) {
            CoreCraftMod.LOGGER.warn("Core Craft trade table {} could not be read; using defaults", TABLE, e);
            return null;
        }
    }

    private static void apply(Map<String, List<TradeDef>> parsed) {
        if (parsed == null) {
            tables = defaults();
            loadedFromData = false;
            CoreCraftMod.LOGGER.info("Core Craft VillagerTradeSystem using built-in default trades");
            return;
        }
        Map<String, VillagerTrades.ItemListing[]> built = new HashMap<>();
        int count = 0;
        for (Map.Entry<String, List<TradeDef>> e : parsed.entrySet()) {
            List<VillagerTrades.ItemListing> listings = new ArrayList<>();
            for (TradeDef def : e.getValue()) {
                VillagerTrades.ItemListing listing = toListing(def);
                if (listing != null) {
                    listings.add(listing);
                }
            }
            built.put(e.getKey(), listings.toArray(NONE));
            count += listings.size();
        }
        tables = built;
        loadedFromData = true;
        CoreCraftMod.LOGGER.info("Core Craft VillagerTradeSystem loaded {} trades across {} tables from {}", count, built.size(), TABLE);
    }

    /** Parses the trade JSON. Invalid entries are skipped; throws only if the root is not an object. */
    public static Map<String, List<TradeDef>> parse(JsonElement root) {
        Map<String, List<TradeDef>> out = new HashMap<>();
        if (root == null || !root.isJsonObject()) {
            throw new IllegalArgumentException("trade table root must be a JSON object");
        }
        JsonElement tablesEl = root.getAsJsonObject().get("tables");
        if (tablesEl == null || !tablesEl.isJsonObject()) {
            return out;
        }
        for (Map.Entry<String, JsonElement> table : tablesEl.getAsJsonObject().entrySet()) {
            List<TradeDef> defs = new ArrayList<>();
            if (table.getValue().isJsonArray()) {
                JsonArray arr = table.getValue().getAsJsonArray();
                for (JsonElement el : arr) {
                    TradeDef def = parseDef(el);
                    if (def != null) {
                        defs.add(def);
                    }
                }
            }
            out.put(table.getKey(), defs);
        }
        return out;
    }

    private static TradeDef parseDef(JsonElement el) {
        if (!el.isJsonObject()) {
            return null;
        }
        JsonObject o = el.getAsJsonObject();
        String[] buy = stack(o.get("buy"));
        String[] sell = stack(o.get("sell"));
        if (buy == null || sell == null) {
            return null;
        }
        String[] buyB = stack(o.get("buyB"));
        int maxUses = intOr(o, "max_uses", 12);
        int xp = intOr(o, "xp", 2);
        float mult = o.has("price_multiplier") && o.get("price_multiplier").isJsonPrimitive() ? o.get("price_multiplier").getAsFloat() : 0.05F;
        return new TradeDef(buy[0], Integer.parseInt(buy[1]), buyB == null ? null : buyB[0], buyB == null ? 0 : Integer.parseInt(buyB[1]),
            sell[0], Integer.parseInt(sell[1]), Math.max(1, maxUses), Math.max(0, xp), Math.max(0.0F, mult));
    }

    private static String[] stack(JsonElement el) {
        if (el == null || !el.isJsonObject()) {
            return null;
        }
        JsonObject o = el.getAsJsonObject();
        if (!o.has("item") || !o.get("item").isJsonPrimitive()) {
            return null;
        }
        String item = o.get("item").getAsString();
        if (ResourceLocation.tryParse(item) == null) {
            return null;
        }
        int count = Math.max(1, Math.min(64, intOr(o, "count", 1)));
        return new String[] {item, Integer.toString(count)};
    }

    private static int intOr(JsonObject o, String key, int fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isNumber() ? o.get(key).getAsInt() : fallback;
    }

    private static Item resolve(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.get(rl);
        return item == Items.AIR && !rl.equals(BuiltInRegistries.ITEM.getDefaultKey()) ? null : item;
    }

    private static VillagerTrades.ItemListing toListing(TradeDef def) {
        Item buy = resolve(def.buy());
        Item sell = resolve(def.sell());
        Item buyB = def.buyB() == null ? null : resolve(def.buyB());
        if (buy == null || sell == null || (def.buyB() != null && buyB == null)) {
            CoreCraftMod.LOGGER.warn("Core Craft trade skipped; unknown item in {} -> {}", def.buy(), def.sell());
            return null;
        }
        ItemStack buyStack = new ItemStack(buy, def.buyCount());
        ItemStack buyBStack = buyB == null ? ItemStack.EMPTY : new ItemStack(buyB, def.buyBCount());
        ItemStack sellStack = new ItemStack(sell, def.sellCount());
        return (trader, random) -> new MerchantOffer(new ItemCost(buyStack.getItem(), buyStack.getCount()), buyBStack.isEmpty() ? Optional.<ItemCost>empty() : Optional.of(new ItemCost(buyBStack.getItem(), buyBStack.getCount())), sellStack.copy(), def.maxUses(), def.xp(), def.priceMultiplier());
    }

    public static VillagerTrades.ItemListing[] listingsFor(EntityType<?> type) {
        String key = null;
        if (type == EntityRegistry.ADVANCED_ARCTIC_VILLAGER.get()) {
            key = "advanced_arctic_villager";
        } else if (type == EntityRegistry.ADVANCED_MESA_VILLAGER.get()) {
            key = "advanced_mesa_villager";
        }
        if (key == null) {
            return NONE;
        }
        VillagerTrades.ItemListing[] listings = tables.get(key);
        if (listings == null) {
            listings = defaults().get(key);
        }
        return listings == null ? NONE : listings;
    }

    public static boolean isLoadedFromData() {
        return loadedFromData;
    }

    static Map<String, VillagerTrades.ItemListing[]> defaults() {
        Map<String, VillagerTrades.ItemListing[]> map = new HashMap<>();
        map.put("advanced_arctic_villager", CoreCraftTrades.getArcticTrades());
        map.put("advanced_mesa_villager", CoreCraftTrades.getMesaTrades());
        return map;
    }

    /** Server accessor kept for diagnostics. */
    static boolean serverRunning() {
        return ServerLifecycleHooks.getCurrentServer() != null;
    }
}
