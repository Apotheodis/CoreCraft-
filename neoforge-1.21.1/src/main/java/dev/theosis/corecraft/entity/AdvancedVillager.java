package dev.theosis.corecraft.entity;

import com.google.gson.JsonElement;
import dev.theosis.corecraft.systems.VillagerTradeSystem;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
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
public class AdvancedVillager extends Villager implements BedrockVariantSubject, BedrockFamilySubject {
    private static final String BEDROCK_GROUPS_TAG = "CoreCraftBedrockGroups";

    private final Set<String> bedrockComponentGroups = new LinkedHashSet<>();
    public AdvancedVillager(EntityType<? extends Villager> type, Level level) {
        super(type, level);
    }

    /** Adds a source-defined Bedrock component group to this villager. */
    public final boolean addBedrockComponentGroup(String groupId) {
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("Bedrock component-group identifiers must not be blank");
        }
        return this.bedrockComponentGroups.add(groupId);
    }

    /** Removes a source-defined Bedrock component group from this villager. */
    public final boolean removeBedrockComponentGroup(String groupId) {
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("Bedrock component-group identifiers must not be blank");
        }
        return this.bedrockComponentGroups.remove(groupId);
    }

    public final Set<String> getBedrockComponentGroups() {
        return Collections.unmodifiableSet(this.bedrockComponentGroups);
    }

    /**
     * Returns source root and active component-group families for Bedrock filters.
     */
    @Override
    public final Set<String> getBedrockFamilies() {
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        Set<String> families = new LinkedHashSet<>();
        JsonElement rootTypeFamily = BedrockEntityEventRegistry.getRootComponent(
            entityId, "minecraft:type_family");
        if (rootTypeFamily != null) {
            com.google.gson.JsonObject rootComponents = new com.google.gson.JsonObject();
            rootComponents.add("minecraft:type_family", rootTypeFamily);
            CoreCraftEntity.collectBedrockFamilies(families, rootComponents);
        }
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            CoreCraftEntity.collectBedrockFamilies(families, group);
        }
        return Collections.unmodifiableSet(families);
    }

    @Override
    public final Integer getBedrockVariant() {
        return getBedrockIntegerComponent("minecraft:variant");
    }

    @Override
    public final Integer getBedrockSkinId() {
        return getBedrockIntegerComponent("minecraft:skin_id");
    }

    @Override
    public final Integer getBedrockMarkVariant() {
        return getBedrockIntegerComponent("minecraft:mark_variant");
    }

    private Integer getBedrockIntegerComponent(String componentId) {
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        List<JsonElement> activeGroupComponents = new ArrayList<>();
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (group != null) activeGroupComponents.add(group);
        }
        JsonElement rootComponent = BedrockEntityEventRegistry.getRootComponent(entityId, componentId);
        return CoreCraftEntity.resolveBedrockIntegerComponent(
            rootComponent, activeGroupComponents, componentId);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ListTag groups = new ListTag();
        for (String group : this.bedrockComponentGroups) {
            groups.add(StringTag.valueOf(group));
        }
        tag.put(BEDROCK_GROUPS_TAG, groups);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.bedrockComponentGroups.clear();
        ListTag groups = tag.getList(BEDROCK_GROUPS_TAG, Tag.TAG_STRING);
        for (int index = 0; index < groups.size(); index++) {
            String group = groups.getString(index);
            if (!group.isBlank()) this.bedrockComponentGroups.add(group);
        }
    }

    /**
     * Right-click always falls through to normal villager trading. Soldier recruitment is
     * Sneak + Attack (left-click) and is handled by {@link SoldierRecruitment#onAttackEntity}.
     */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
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
