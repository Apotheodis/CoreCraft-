package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.systems.SoldierRecruitment;
import dev.theosis.corecraft.systems.VillagerTradeSystem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;

/**
 * Custom villager that injects Core Craft trade tables after vanilla profession offers.
 */
public class AdvancedVillager extends Villager {
    public AdvancedVillager(EntityType<? extends Villager> type, Level level) {
        super(type, level);
    }

    /**
     * Sneak + eligible non-legendary weapon recruits this villager as an Advanced Soldier.
     * Any other interaction falls through to normal villager trading.
     */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.isShiftKeyDown() && hand == InteractionHand.MAIN_HAND
            && SoldierRecruitment.isEligibleWeapon(player.getItemInHand(hand))) {
            if (!this.level().isClientSide) {
                SoldierRecruitment.recruit(this, player, hand);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    @Override
    protected void updateTrades() {
        super.updateTrades();
        MerchantOffers offers = this.getOffers();
        ItemListing[] listings = VillagerTradeSystem.listingsFor(this.getType());
        for (ItemListing listing : listings) {
            MerchantOffer offer = listing.getOffer(this, this.random);
            if (offer != null && !containsSameResult(offers, offer)) {
                offers.add(offer);
            }
        }
    }

    private static boolean containsSameResult(MerchantOffers offers, MerchantOffer candidate) {
        for (MerchantOffer existing : offers) {
            if (ItemStackMatch.sameTrade(existing, candidate)) {
                return true;
            }
        }
        return false;
    }

    private static final class ItemStackMatch {
        private ItemStackMatch() {}

        static boolean sameTrade(MerchantOffer a, MerchantOffer b) {
            return a.getResult().getItem() == b.getResult().getItem()
                && a.getBaseCostA().getItem() == b.getBaseCostA().getItem()
                && a.getResult().getCount() == b.getResult().getCount()
                && a.getBaseCostA().getCount() == b.getBaseCostA().getCount();
        }
    }
}
