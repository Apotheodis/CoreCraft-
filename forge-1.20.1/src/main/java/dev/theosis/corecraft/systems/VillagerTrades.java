package dev.theosis.corecraft.systems;

import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * Sample trade offers for the custom villagers (arctic, mesa, etc.).
 * Expand with data from Bedrock trading/cc/villagers/.
 */
public class VillagerTrades {
    public static VillagerTrades.ItemListing[] getArcticTrades() {
        return new VillagerTrades.ItemListing[] {
            (trader, random) -> new MerchantOffer(
                new ItemStack(Items.EMERALD, 5),
                new ItemStack(Items.DIAMOND, 1),
                12, 2, 0.05f
            )
        };
    }
}
