package dev.theosis.corecraft.systems;

import com.google.gson.JsonParser;
import dev.theosis.corecraft.CoreCraftMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import java.util.Optional;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Ruby Market: exclusive Quest Master trades purchasable with {@code corecraft:ruby}, loaded from
 * {@code data/corecraft/trades/ruby_market.json} and reloaded with datapacks.
 */
@EventBusSubscriber(modid = CoreCraftMod.MODID)
public final class RubyMarket {
    public static final ResourceLocation TABLE = ResourceLocation.fromNamespaceAndPath(CoreCraftMod.MODID, "trades/ruby_market.json");
    private static final VillagerTrades.ItemListing[] NONE = new VillagerTrades.ItemListing[0];

    private static volatile VillagerTrades.ItemListing[] listings = NONE;
    private static volatile List<VillagerTradeSystem.TradeDef> definitions = List.of();
    private static volatile boolean loadedFromData;

    private RubyMarket() {}

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener((preparationBarrier, resourceManager, preparationsProfiler, reloadProfiler, backgroundExecutor, gameExecutor) ->
            preparationBarrier.wait(read(resourceManager)).thenAcceptAsync(RubyMarket::apply, gameExecutor));
    }

    private static List<VillagerTradeSystem.TradeDef> read(ResourceManager manager) {
        Optional<Resource> resource = manager.getResource(TABLE);
        if (resource.isEmpty()) {
            return null;
        }
        try (Reader reader = new InputStreamReader(resource.get().open(), StandardCharsets.UTF_8)) {
            Map<String, List<VillagerTradeSystem.TradeDef>> parsed = VillagerTradeSystem.parse(JsonParser.parseReader(reader));
            List<VillagerTradeSystem.TradeDef> defs = parsed.get("ruby_market");
            return defs == null ? List.of() : defs;
        } catch (Exception e) {
            CoreCraftMod.LOGGER.warn("Core Craft Ruby Market table {} could not be read; using defaults", TABLE, e);
            return null;
        }
    }

    private static void apply(List<VillagerTradeSystem.TradeDef> defs) {
        if (defs == null || defs.isEmpty()) {
            defs = defaults();
            loadedFromData = false;
        } else {
            loadedFromData = true;
        }
        List<VillagerTrades.ItemListing> built = new ArrayList<>();
        for (VillagerTradeSystem.TradeDef def : defs) {
            VillagerTrades.ItemListing listing = toListing(def);
            if (listing != null) {
                built.add(listing);
            }
        }
        definitions = List.copyOf(defs);
        listings = built.toArray(NONE);
        CoreCraftMod.LOGGER.info("Core Craft Ruby Market loaded {} trades ({})", listings.length, loadedFromData ? "datapack" : "built-in defaults");
    }

    public static List<VillagerTradeSystem.TradeDef> defaults() {
        return List.of(
            new VillagerTradeSystem.TradeDef("corecraft:ruby", 2, null, 0, "minecraft:bread", 6, 16, 1, 0.0F),
            new VillagerTradeSystem.TradeDef("corecraft:ruby", 3, null, 0, "minecraft:iron_ingot", 4, 12, 2, 0.0F),
            new VillagerTradeSystem.TradeDef("corecraft:ruby", 4, null, 0, "minecraft:emerald", 3, 12, 2, 0.0F),
            new VillagerTradeSystem.TradeDef("corecraft:ruby", 6, null, 0, "minecraft:golden_apple", 1, 8, 3, 0.0F),
            new VillagerTradeSystem.TradeDef("corecraft:ruby", 8, null, 0, "minecraft:diamond", 1, 8, 4, 0.0F),
            new VillagerTradeSystem.TradeDef("corecraft:ruby", 12, null, 0, "minecraft:experience_bottle", 4, 8, 3, 0.0F),
            new VillagerTradeSystem.TradeDef("corecraft:ruby", 32, null, 0, "minecraft:netherite_scrap", 1, 4, 8, 0.0F)
        );
    }

    private static Item resolve(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.get(rl);
        return item == Items.AIR ? null : item;
    }

    private static VillagerTrades.ItemListing toListing(VillagerTradeSystem.TradeDef def) {
        Item buy = resolve(def.buy());
        Item sell = resolve(def.sell());
        Item buyB = def.buyB() == null ? null : resolve(def.buyB());
        if (buy == null || sell == null || (def.buyB() != null && buyB == null)) {
            CoreCraftMod.LOGGER.warn("Core Craft Ruby Market trade skipped; unknown item in {} -> {}", def.buy(), def.sell());
            return null;
        }
        ItemStack buyStack = new ItemStack(buy, def.buyCount());
        ItemStack buyBStack = buyB == null ? ItemStack.EMPTY : new ItemStack(buyB, def.buyBCount());
        ItemStack sellStack = new ItemStack(sell, def.sellCount());
        return (trader, random) -> new MerchantOffer(new ItemCost(buyStack.getItem(), buyStack.getCount()), buyBStack.isEmpty() ? Optional.<ItemCost>empty() : Optional.of(new ItemCost(buyBStack.getItem(), buyBStack.getCount())), sellStack.copy(), def.maxUses(), def.xp(), def.priceMultiplier());
    }

    public static VillagerTrades.ItemListing[] listings() {
        if (listings.length == 0) {
            apply(defaults());
        }
        return listings;
    }

    public static List<VillagerTradeSystem.TradeDef> definitions() {
        return definitions;
    }

    public static boolean isLoadedFromData() {
        return loadedFromData;
    }
}
