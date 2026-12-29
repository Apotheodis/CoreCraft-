package dev.theosis.corecraft.entity;

import com.google.gson.JsonElement;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;

/**
 * Custom villager that injects Core Craft trade tables after vanilla profession offers.
 */
public class AdvancedVillager extends Villager implements BedrockVariantSubject {
    private static final String BEDROCK_GROUPS_TAG = "CoreCraftBedrockGroups";

    private final Set<String> bedrockComponentGroups = new LinkedHashSet<>();
    private final BedrockTransformationState bedrockTransformation = new BedrockTransformationState();
    public AdvancedVillager(EntityType<? extends Villager> type, Level level) {
        super(type, level);
    }

    /** Adds a source-defined Bedrock component group to this villager. */
    public final boolean addBedrockComponentGroup(String groupId) {
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("Bedrock component-group identifiers must not be blank");
        }
        boolean changed = this.bedrockComponentGroups.add(groupId);
        if (changed) this.bedrockTransformation.scheduleFromGroup(this, groupId);
        return changed;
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

    /** Returns the Bedrock type families declared by this villager's source profile. */
    public final Set<String> getBedrockFamilies() {
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        Set<String> families = new LinkedHashSet<>();
        CoreCraftEntity.collectBedrockFamilies(
            families, BedrockEntityEventRegistry.getRootComponent(entityId, "minecraft:type_family"));
        for (String groupId : this.bedrockComponentGroups) {
            CoreCraftEntity.collectBedrockFamilies(
                families, BedrockEntityEventRegistry.getComponentGroup(entityId, groupId));
        }
        return Collections.unmodifiableSet(families);
    }


    /**
     * Executes the small source-event action subset used by AdvancedVillager transformations.
     * The villager remains a vanilla Villager so trading and profession behavior stay native.
     */
    public final BedrockEntityEventRuntime.ExecutionResult triggerBedrockEvent(String eventName, Entity other) {
        if (this.level().isClientSide || eventName == null || eventName.isBlank()) {
            return new BedrockEntityEventRuntime.ExecutionResult(0, 1);
        }
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        JsonElement action = BedrockEntityEventRegistry.getEventAction(entityId, eventName);
        if (action == null) return new BedrockEntityEventRuntime.ExecutionResult(0, 1);
        boolean supported = executeVillagerEventNode(action, other, 0);
        return new BedrockEntityEventRuntime.ExecutionResult(supported ? 1 : 0, supported ? 0 : 1);
    }

    private boolean executeVillagerEventNode(JsonElement node, Entity other, int depth) {
        if (depth >= 16 || node == null || node.isJsonNull()) return false;
        if (node.isJsonArray()) {
            boolean supported = true;
            for (JsonElement child : node.getAsJsonArray()) {
                supported &= executeVillagerEventNode(child, other, depth + 1);
            }
            return supported;
        }
        if (!node.isJsonObject()) return false;
        JsonObject object = node.getAsJsonObject();
        JsonElement kindValue = object.get("kind");
        if (kindValue == null || !kindValue.isJsonPrimitive()) return false;
        String kind = kindValue.getAsString();
        if ("sequence".equals(kind)) {
            JsonElement children = object.get("children");
            if (children == null || !children.isJsonArray()) return false;
            boolean supported = true;
            for (JsonElement child : children.getAsJsonArray()) {
                supported &= executeVillagerEventNode(child, other, depth + 1);
            }
            return supported;
        }
        if ("conditional".equals(kind)) {
            JsonElement filters = object.get("filters");
            JsonElement action = object.get("action");
            if (filters == null || action == null) return false;
            var result = BedrockEntityEventRuntime.evaluateEventFilters(this, other, filters);
            if (!result.supported()) return false;
            return !result.matches() || executeVillagerEventNode(action, other, depth + 1);
        }
        if ("randomize".equals(kind)) {
            JsonElement branchesValue = object.get("branches");
            if (branchesValue == null || !branchesValue.isJsonArray()) return false;
            JsonArray branches = branchesValue.getAsJsonArray();
            double total = 0.0D;
            for (JsonElement branch : branches) {
                if (!branch.isJsonObject()) return false;
                JsonElement weight = branch.getAsJsonObject().get("weight");
                if (weight == null || !weight.isJsonPrimitive() || !weight.getAsJsonPrimitive().isNumber()) return false;
                double value = weight.getAsDouble();
                if (!Double.isFinite(value) || value < 0.0D) return false;
                total += value;
            }
            if (total <= 0.0D) return false;
            double roll = this.getRandom().nextDouble() * total;
            for (JsonElement branch : branches) {
                JsonObject choice = branch.getAsJsonObject();
                roll -= choice.get("weight").getAsDouble();
                if (roll < 0.0D) {
                    JsonElement action = choice.get("action");
                    return action == null || executeVillagerEventNode(action, other, depth + 1);
                }
            }
            return true;
        }
        if ("operation".equals(kind)) {
            JsonElement operationValue = object.get("operation");
            JsonElement payloadValue = object.get("payload");
            if (operationValue == null || !operationValue.isJsonPrimitive()
                || payloadValue == null || !payloadValue.isJsonObject()) return false;
            String operation = operationValue.getAsString();
            JsonElement groupsValue = payloadValue.getAsJsonObject().get("component_groups");
            if (groupsValue == null) return false;
            JsonArray groups = groupsValue.isJsonArray() ? groupsValue.getAsJsonArray() : new JsonArray();
            if (!groupsValue.isJsonArray()) groups.add(groupsValue);
            for (JsonElement group : groups) {
                if (!group.isJsonPrimitive() || !group.getAsJsonPrimitive().isString()) return false;
                if ("add".equals(operation)) addBedrockComponentGroup(group.getAsString());
                else if ("remove".equals(operation)) removeBedrockComponentGroup(group.getAsString());
                else return false;
            }
            return true;
        }
        return false;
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
        this.bedrockTransformation.save(tag);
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

        this.bedrockTransformation.load(tag);
        if (!this.bedrockTransformation.isPending()) {
            for (String groupId : this.bedrockComponentGroups) {
                this.bedrockTransformation.scheduleFromGroup(this, groupId);
                if (this.bedrockTransformation.isPending()) break;
            }
        }
    }

    /**
     * Right-click always falls through to normal villager trading. Soldier recruitment is
     * Sneak + Attack (left-click) and is handled by {@link SoldierRecruitment#onAttackEntity}.
     */

    @Override
    public void tick() {
        super.tick();
        this.bedrockTransformation.tick(this);
    }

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
