package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.systems.QuestRegistry;
import dev.theosis.corecraft.systems.QuestSystem;
import dev.theosis.corecraft.systems.RubyMarket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Quest Master of the Quest Tower. Interacting turns in every ready quest for Rubies,
 * hands out the next quest tier for each profession, and opens the Ruby Market.
 */
public class QuestMasterEntity extends Villager {
    public QuestMasterEntity(EntityType<? extends Villager> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected void updateTrades() {
        MerchantOffers offers = this.getOffers();
        for (VillagerTrades.ItemListing listing : RubyMarket.listings()) {
            MerchantOffer offer = listing.getOffer(this, this.random);
            if (offer != null) {
                offers.add(offer);
            }
        }
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            int turnedIn = QuestSystem.turnInReady(serverPlayer);
            List<QuestRegistry.QuestDef> accepted = QuestSystem.acceptNext(serverPlayer);
            for (QuestRegistry.QuestDef def : accepted) {
                serverPlayer.displayClientMessage(Component.translatable("quest.corecraft.accepted", def.title(),
                    def.type() == QuestRegistry.ObjectiveType.KILL ? "kill" : "collect", def.count(), def.target(), def.rewardRubies()), false);
            }
            if (turnedIn == 0 && accepted.isEmpty()) {
                serverPlayer.displayClientMessage(Component.translatable("quest.corecraft.nothing_ready"), true);
            }
            if (this.getOffers().isEmpty()) {
                this.updateTrades();
            }
            this.setTradingPlayer(serverPlayer);
            this.openTradingScreen(serverPlayer, Component.translatable("entity.corecraft.quest_master"), 5);
        }
        return InteractionResult.CONSUME;
    }
}
