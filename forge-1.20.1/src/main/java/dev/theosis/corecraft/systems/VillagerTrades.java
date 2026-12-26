package dev.theosis.corecraft.systems;

import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;

public class VillagerTrades {
    public static VillagerTrades.ItemListing[] getArcticTrades() {
        return new VillagerTrades.ItemListing[] {
            (trader, random) -> new MerchantOffer(new ItemStack(Items.EMERALD, 5), new ItemStack(Items.DIAMOND, 1), 12, 2, 0.05f),
            (trader, random) -> new MerchantOffer(new ItemStack(Items.EMERALD, 8), new ItemStack(Items.IRON_INGOT, 4), 16, 1, 0.05f)
        };
    }

    public static VillagerTrades.ItemListing[] getMesaTrades() {
        return new VillagerTrades.ItemListing[] {
            (trader, random) -> new MerchantOffer(new ItemStack(Items.EMERALD, 3), new ItemStack(Items.GOLD_INGOT, 2), 12, 2, 0.05f)
        };
    }
}
