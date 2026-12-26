package dev.theosis.corecraft.systems;

import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

public final class CoreCraftTrades {
    private static final VillagerTrades.ItemListing[] ARCTIC = new VillagerTrades.ItemListing[] {
        (trader, random) -> new MerchantOffer(new ItemCost(Items.EMERALD, 5), new ItemStack(Items.DIAMOND, 1), 12, 2, 0.05F),
        (trader, random) -> new MerchantOffer(new ItemCost(Items.EMERALD, 8), new ItemStack(Items.IRON_INGOT, 4), 16, 1, 0.05F)
    };
    private static final VillagerTrades.ItemListing[] MESA = new VillagerTrades.ItemListing[] {
        (trader, random) -> new MerchantOffer(new ItemCost(Items.EMERALD, 3), new ItemStack(Items.GOLD_INGOT, 2), 12, 2, 0.05F)
    };
    private static final VillagerTrades.ItemListing[] NONE = new VillagerTrades.ItemListing[0];

    private CoreCraftTrades() {}

    public static VillagerTrades.ItemListing[] getArcticTrades() {
        return ARCTIC;
    }

    public static VillagerTrades.ItemListing[] getMesaTrades() {
        return MESA;
    }

    public static VillagerTrades.ItemListing[] listingsFor(EntityType<?> type) {
        if (type == EntityRegistry.ADVANCED_ARCTIC_VILLAGER.get()) {
            return ARCTIC;
        }
        if (type == EntityRegistry.ADVANCED_MESA_VILLAGER.get()) {
            return MESA;
        }
        return NONE;
    }
}
