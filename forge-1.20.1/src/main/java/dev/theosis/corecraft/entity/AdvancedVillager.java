package dev.theosis.corecraft.entity;

import com.google.gson.JsonElement;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.SimpleContainer;
import net.minecraft.resources.ResourceLocation;
import java.util.EnumSet;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;

/**
 * Custom villager that injects Core Craft trade tables after vanilla profession offers.
 */
public class AdvancedVillager extends Villager implements BedrockVariantSubject, BedrockFamilySubject, BedrockEntityEventSubject {
    private static final String BEDROCK_GROUPS_TAG = "CoreCraftBedrockGroups";

    private final Set<String> bedrockComponentGroups = new LinkedHashSet<>();
    private final CompoundTag bedrockProperties = new CompoundTag();

    @Override
    public final Entity getBedrockEntity() {
        return this;
    }

    @Override
    public final String getBedrockEntityId() {
        return BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
    }

    @Override
    public final Set<String> getBedrockComponentIds() {
        Set<String> componentIds = new LinkedHashSet<>(
            BedrockEntityEventRegistry.getRootComponentKeys(getBedrockEntityId()));
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(getBedrockEntityId(), groupId);
            if (group != null && group.isJsonObject()) {
                componentIds.addAll(group.getAsJsonObject().keySet());
            }
        }
        return Collections.unmodifiableSet(componentIds);
    }

    @Override
    public final boolean hasBedrockComponentGroup(String groupId) {
        return groupId != null && this.bedrockComponentGroups.contains(groupId);
    }

    @Override
    public final void setBedrockProperty(String propertyId, Tag value) {
        if (propertyId == null || propertyId.isBlank() || value == null) {
            throw new IllegalArgumentException("Bedrock properties require a non-blank id and value");
        }
        this.bedrockProperties.put(propertyId, value.copy());
    }

    @Override
    public final Tag getBedrockProperty(String propertyId) {
        if (propertyId == null || propertyId.isBlank()) return null;
        Tag value = this.bedrockProperties.get(propertyId);
        return value == null ? null : value.copy();
    }

    public final boolean removeBedrockProperty(String propertyId) {
        if (propertyId == null || propertyId.isBlank() || !this.bedrockProperties.contains(propertyId)) return false;
        this.bedrockProperties.remove(propertyId);
        return true;
    }

    public final BedrockEntityEventRuntime.ExecutionResult triggerBedrockEvent(String eventName) {
        return triggerBedrockEvent(eventName, null);
    }

    public final BedrockEntityEventRuntime.ExecutionResult triggerBedrockEvent(String eventName, Entity other) {
        if (this.level().isClientSide || eventName == null || eventName.isBlank()) {
            return new BedrockEntityEventRuntime.ExecutionResult(0, 1);
        }
        JsonElement action = BedrockEntityEventRegistry.getEventAction(getBedrockEntityId(), eventName);
        return action == null
            ? new BedrockEntityEventRuntime.ExecutionResult(0, 1)
            : BedrockEntityEventRuntime.execute(this, other, action);
    }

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
        tag.put("CoreCraftBedrockProperties", this.bedrockProperties.copy());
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
        for (String key : Set.copyOf(this.bedrockProperties.getAllKeys())) {
            this.bedrockProperties.remove(key);
        }
        if (tag.contains("CoreCraftBedrockProperties", Tag.TAG_COMPOUND)) {
            this.bedrockProperties.merge(tag.getCompound("CoreCraftBedrockProperties").copy());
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


    private JsonObject getActiveBedrockMoveOutdoorsOptions() {
        String entityId = getBedrockEntityId();
        JsonElement behavior = BedrockEntityEventRegistry.getRootComponent(
            entityId, "minecraft:behavior.move_outdoors");
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (group == null || !group.isJsonObject()) continue;
            JsonElement groupBehavior = group.getAsJsonObject().get("minecraft:behavior.move_outdoors");
            if (groupBehavior != null) behavior = groupBehavior;
        }
        return behavior != null && behavior.isJsonObject() ? behavior.getAsJsonObject() : null;
    }


    private JsonObject getActiveBedrockMoveIndoorsOptions() {
        String entityId = getBedrockEntityId();
        JsonElement behavior = BedrockEntityEventRegistry.getRootComponent(
            entityId, "minecraft:behavior.move_indoors");
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (group == null || !group.isJsonObject()) continue;
            JsonElement groupBehavior = group.getAsJsonObject().get("minecraft:behavior.move_indoors");
            if (groupBehavior != null) behavior = groupBehavior;
        }
        return behavior != null && behavior.isJsonObject() ? behavior.getAsJsonObject() : null;
    }


    private int getBedrockMoveIndoorsPriority() {
        // registerGoals() can run from the superclass constructor, before this
        // class's component-group collection has been initialized. Read only the
        // immutable root source payload here; group options remain dynamic in the supplier.
        JsonElement behavior = BedrockEntityEventRegistry.getRootComponent(
            getBedrockEntityId(), "minecraft:behavior.move_indoors");
        if (behavior == null || !behavior.isJsonObject()) return 2;
        JsonObject options = behavior.getAsJsonObject();
        if (!options.has("priority")) return 2;
        JsonElement priority = options.get("priority");
        if (priority == null || !priority.isJsonPrimitive()
            || !priority.getAsJsonPrimitive().isNumber()) return 2;
        try {
            int value = priority.getAsInt();
            return value >= 0 && value <= 100 ? value : 2;
        } catch (RuntimeException ignored) {
            return 2;
        }
    }

    final boolean hasActiveBedrockMoveIndoorsBehavior() {
        return getActiveBedrockMoveIndoorsOptions() != null;
    }
    final String getBedrockMoveOutdoorsDebugState() {
        for (var wrapped : this.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof BedrockMoveOutdoorsGoal moveOutdoors) {
                return moveOutdoors.getDebugState();
            }
        }
        return "move-outdoors-goal-not-registered";
    }

    final net.minecraft.core.BlockPos getBedrockMoveOutdoorsLastSelectedDestination() {
        for (var wrapped : this.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof BedrockMoveOutdoorsGoal moveOutdoors) {
                return moveOutdoors.getLastSelectedDestination();
            }
        }
        return null;
    }


    final String getBedrockMoveIndoorsDebugState() {
        for (var wrapped : this.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof BedrockDedicatedMoveIndoorsGoal moveIndoors) {
                return moveIndoors.getDebugState();
            }
        }
        return "move-indoors-goal-not-registered";
    }

    final net.minecraft.core.BlockPos getBedrockMoveIndoorsLastSelectedDestination() {
        for (var wrapped : this.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof BedrockDedicatedMoveIndoorsGoal moveIndoors) {
                return moveIndoors.getLastSelectedDestination();
            }
        }
        return null;
    }
    @Override
    protected void registerGoals() {
        super.registerGoals();

        this.goalSelector.addGoal(2,
            new BedrockMoveOutdoorsGoal(this, this::getActiveBedrockMoveOutdoorsOptions));
        this.goalSelector.addGoal(getBedrockMoveIndoorsPriority(),
            new BedrockDedicatedMoveIndoorsGoal(this, this::getActiveBedrockMoveIndoorsOptions));

        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        JsonElement behavior = BedrockEntityEventRegistry.getRootComponent(
            entityId, "minecraft:behavior.share_items");
        if (behavior == null || !behavior.isJsonObject()) return;

        JsonObject options = behavior.getAsJsonObject();
        JsonElement entityTypes = options.get("entity_types");
        double maxDistance = readGoalNumber(options, "max_dist", 1.0D);
        double goalRadius = readGoalNumber(options, "goal_radius", 0.5D);
        double speed = readGoalNumber(options, "speed_multiplier", 1.0D);
        int priority = readGoalInteger(options.get("priority"), 5, 0, 100);
        if ((entityTypes == null || !(entityTypes.isJsonArray() || entityTypes.isJsonObject()))
            || !Double.isFinite(maxDistance) || maxDistance <= 0.0D || maxDistance > 32.0D
            || !Double.isFinite(goalRadius) || goalRadius < 0.0D || goalRadius > maxDistance
            || !Double.isFinite(speed) || speed <= 0.0D || speed > 16.0D || priority < 0) return;

        this.goalSelector.addGoal(priority, new BedrockShareItemsGoal(this, options));
    }

    /** Test-visible registration check without exposing the GoalSelector itself. */
    final boolean hasBedrockShareItemsGoal() {
        return this.goalSelector.getAvailableGoals().stream()
            .anyMatch(wrapped -> wrapped.getGoal() instanceof BedrockShareItemsGoal);
    }

    private JsonObject getEffectiveBedrockShareables() {
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        JsonElement root = BedrockEntityEventRegistry.getRootComponent(
            entityId, "minecraft:shareables");
        JsonObject effective = root != null && root.isJsonObject()
            ? root.getAsJsonObject().deepCopy() : null;
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (group == null || !group.isJsonObject()) continue;
            JsonElement shareables = group.getAsJsonObject().get("minecraft:shareables");
            if (shareables != null && shareables.isJsonObject()) {
                effective = shareables.getAsJsonObject().deepCopy();
            }
        }
        return effective;
    }

    private JsonObject findBedrockShareableItemDefinition(JsonObject shareables, ItemStack stack) {
        if (shareables == null || stack == null || stack.isEmpty()) return null;
        JsonElement entries = shareables.get("items");
        if (entries == null || !entries.isJsonArray()) return null;

        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        for (JsonElement entry : entries.getAsJsonArray()) {
            if (!entry.isJsonObject()) continue;
            JsonObject definition = entry.getAsJsonObject();
            // Do not skip an unevaluated tag: Bedrock list order means it may shadow
            // later exact item entries, so unsupported tag expressions fail closed.
            if (definition.has("tags")) return null;
            JsonElement item = definition.get("item");
            if (item == null || !item.isJsonPrimitive()
                || !item.getAsJsonPrimitive().isString()) continue;

            String identifier = item.getAsString();
            if (identifier.startsWith("#")) return null;
            if (identifier.startsWith("cc:")) identifier = "corecraft:" + identifier.substring(3);
            else if (!identifier.contains(":")) identifier = "minecraft:" + identifier;
            ResourceLocation shareableId = ResourceLocation.tryParse(identifier);
            if (itemId.equals(shareableId)) return definition;
        }
        return null;
    }

    private static boolean isBedrockShareableStoredInInventory(JsonObject definition) {
        if (definition == null || definition.has("craft_into")) return false;
        Boolean stored = readGoalBoolean(definition.get("stored_in_inventory"), false);
        Boolean pickupOnly = readGoalBoolean(definition.get("pickup_only"), false);
        return Boolean.TRUE.equals(stored) && Boolean.FALSE.equals(pickupOnly);
    }

    private int countBedrockInventoryItems(ItemStack stack) {
        int count = 0;
        SimpleContainer inventory = getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack existing = inventory.getItem(slot);
            if (!existing.isEmpty()
                && ItemStack.matches(existing.copyWithCount(1), stack.copyWithCount(1))) {
                count += existing.getCount();
            }
        }
        return count;
    }

    private int getBedrockShareAmount(ItemStack stack, AdvancedVillager recipient) {
        if (stack == null || stack.isEmpty() || recipient == null || recipient == this
            || !recipient.isAlive()) return 0;

        JsonObject donorDefinition =
            findBedrockShareableItemDefinition(getEffectiveBedrockShareables(), stack);
        JsonObject recipientDefinition =
            findBedrockShareableItemDefinition(recipient.getEffectiveBedrockShareables(), stack);
        if (!isBedrockShareableStoredInInventory(donorDefinition)
            || !isBedrockShareableStoredInInventory(recipientDefinition)) return 0;

        int surplus = readGoalInteger(donorDefinition.get("surplus_amount"), -1, 0, 4096);
        int want = readGoalInteger(recipientDefinition.get("want_amount"), -1, 0, 4096);
        if (surplus < 0 || want < 0) return 0;
        int maxAmount = -1;
        if (recipientDefinition.has("max_amount")) {
            maxAmount = readGoalInteger(recipientDefinition.get("max_amount"), -1, 0, 4096);
            if (maxAmount < 0) return 0;
        }
        if (maxAmount >= 0) want = Math.min(want, maxAmount);

        int donorCount = countBedrockInventoryItems(stack);
        int recipientCount = recipient.countBedrockInventoryItems(stack);
        int available = Math.max(0, donorCount - surplus);
        int needed = Math.max(0, want - recipientCount);
        int capacity = recipient.getBedrockInventoryCapacityFor(stack);
        return Math.min(stack.getCount(), Math.min(available, Math.min(needed, capacity)));
    }

    private int getBedrockInventoryCapacityFor(ItemStack template) {
        SimpleContainer inventory = getInventory();
        int capacity = 0;
        int maxStackSize = Math.min(template.getMaxStackSize(), inventory.getMaxStackSize());
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack existing = inventory.getItem(slot);
            if (existing.isEmpty()) {
                capacity += maxStackSize;
            } else if (ItemStack.matches(existing.copyWithCount(1), template.copyWithCount(1))) {
                capacity += Math.max(0, Math.min(existing.getMaxStackSize(), inventory.getMaxStackSize())
                    - existing.getCount());
            }
        }
        return capacity;
    }

    private boolean canShareBedrockItemsWith(AdvancedVillager recipient) {
        if (recipient == null || recipient == this || !recipient.isAlive()
            || getInventory().getContainerSize() <= 0
            || recipient.getInventory().getContainerSize() <= 0) return false;
        for (int slot = 0; slot < getInventory().getContainerSize(); slot++) {
            ItemStack stack = getInventory().getItem(slot);
            if (!stack.isEmpty() && getBedrockShareAmount(stack, recipient) > 0) return true;
        }
        return false;
    }

    private int insertBedrockShareStack(ItemStack template, int amount) {
        if (template == null || template.isEmpty() || amount <= 0) return 0;
        SimpleContainer inventory = getInventory();
        int remaining = amount;
        for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
            ItemStack existing = inventory.getItem(slot);
            if (existing.isEmpty()
                || !ItemStack.matches(existing.copyWithCount(1), template.copyWithCount(1))) continue;
            int room = Math.max(0, Math.min(existing.getMaxStackSize(), inventory.getMaxStackSize())
                - existing.getCount());
            int moved = Math.min(room, remaining);
            if (moved > 0) {
                existing.grow(moved);
                remaining -= moved;
            }
        }
        for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
            if (!inventory.getItem(slot).isEmpty()) continue;
            int moved = Math.min(Math.min(template.getMaxStackSize(), inventory.getMaxStackSize()), remaining);
            inventory.setItem(slot, template.copyWithCount(moved));
            remaining -= moved;
        }
        if (remaining != amount) inventory.setChanged();
        return amount - remaining;
    }

    private int shareBedrockItemsWith(AdvancedVillager recipient) {
        if (recipient == null || recipient == this || !recipient.isAlive()) return 0;
        int transferred = 0;
        SimpleContainer donorInventory = getInventory();
        for (int slot = 0; slot < donorInventory.getContainerSize(); slot++) {
            ItemStack source = donorInventory.getItem(slot);
            if (source.isEmpty()) continue;
            int allowed = getBedrockShareAmount(source, recipient);
            if (allowed <= 0) continue;
            int inserted = recipient.insertBedrockShareStack(source, allowed);
            if (inserted <= 0) continue;
            source.shrink(inserted);
            transferred += inserted;
        }
        if (transferred > 0) donorInventory.setChanged();
        return transferred;
    }

    private boolean matchesBedrockShareTarget(AdvancedVillager candidate, JsonElement entityTypes,
                                               double fallbackDistance) {
        if (candidate == null || candidate == this || !candidate.isAlive()) return false;
        Iterable<JsonElement> definitions = entityTypes.isJsonArray()
            ? entityTypes.getAsJsonArray() : List.of(entityTypes);
        for (JsonElement definition : definitions) {
            if (!definition.isJsonObject()) continue;
            JsonObject type = definition.getAsJsonObject();
            double maxDistance = fallbackDistance;
            if (type.has("max_dist")) {
                Double configured = readGoalNumber(type.get("max_dist"));
                if (configured == null || configured <= 0.0D || configured > 512.0D) continue;
                maxDistance = configured;
            }
            if (distanceToSqr(candidate) > maxDistance * maxDistance) continue;
            JsonElement filters = type.get("filters");
            if (filters == null) return true;
            BedrockEntityEventRuntime.FilterResult result =
                BedrockEntityEventRuntime.evaluateFilters(this, candidate, filters);
            if (result.supported() && result.matches()) return true;
        }
        return false;
    }

    private static int readGoalInteger(JsonElement value, int fallback, int min, int max) {
        if (value == null) return fallback;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return -1;
        double number = value.getAsDouble();
        if (!Double.isFinite(number) || number != Math.rint(number)
            || number < min || number > max) return -1;
        return (int) number;
    }

    private static Boolean readGoalBoolean(JsonElement value, boolean fallback) {
        if (value == null) return fallback;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) return null;
        return value.getAsBoolean();
    }

    private static double readGoalNumber(JsonObject object, String key, double fallback) {
        JsonElement value = object.get(key);
        if (value == null) return fallback;
        Double parsed = readGoalNumber(value);
        return parsed == null ? Double.NaN : parsed;
    }

    private static Double readGoalNumber(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return null;
        double number = value.getAsDouble();
        return Double.isFinite(number) ? number : null;
    }

    private static final class BedrockShareItemsGoal extends Goal {
        private final AdvancedVillager owner;
        private final JsonElement entityTypes;
        private final double maxDistance;
        private final double goalRadius;
        private final double speedMultiplier;
        private AdvancedVillager target;
        private int repathDelay;

        private BedrockShareItemsGoal(AdvancedVillager owner, JsonObject options) {
            this.owner = owner;
            this.entityTypes = options.get("entity_types").deepCopy();
            this.maxDistance = readGoalNumber(options, "max_dist", 1.0D);
            this.goalRadius = readGoalNumber(options, "goal_radius", 0.5D);
            this.speedMultiplier = readGoalNumber(options, "speed_multiplier", 1.0D);
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        private boolean isValidTarget(AdvancedVillager candidate) {
            return candidate != null && candidate != this.owner && candidate.isAlive()
                && this.owner.distanceToSqr(candidate) <= (this.maxDistance + 1.0D) * (this.maxDistance + 1.0D)
                && this.owner.matchesBedrockShareTarget(candidate, this.entityTypes, this.maxDistance)
                && this.owner.canShareBedrockItemsWith(candidate);
        }

        @Override
        public boolean canUse() {
            if (isValidTarget(this.target)) return true;
            this.target = null;
            double closestDistance = this.maxDistance * this.maxDistance;
            for (AdvancedVillager candidate : this.owner.level().getEntitiesOfClass(
                AdvancedVillager.class,
                this.owner.getBoundingBox().inflate(this.maxDistance),
                entity -> entity != this.owner && entity.isAlive()
                    && this.owner.matchesBedrockShareTarget(entity, this.entityTypes, this.maxDistance)
                    && this.owner.canShareBedrockItemsWith(entity))) {
                double distance = this.owner.distanceToSqr(candidate);
                if (distance <= closestDistance) {
                    closestDistance = distance;
                    this.target = candidate;
                }
            }
            return this.target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return isValidTarget(this.target);
        }

        @Override
        public void start() {
            this.repathDelay = 0;
            if (this.target != null) this.owner.getNavigation().moveTo(this.target, this.speedMultiplier);
        }

        @Override
        public void tick() {
            if (this.target == null) return;
            if (this.owner.distanceToSqr(this.target) <= this.goalRadius * this.goalRadius) {
                AdvancedVillager recipient = this.target;
                this.owner.getNavigation().stop();
                this.owner.shareBedrockItemsWith(recipient);
                if (!this.owner.canShareBedrockItemsWith(recipient)) this.target = null;
                return;
            }
            if (this.repathDelay-- <= 0) {
                this.repathDelay = 10;
                this.owner.getNavigation().moveTo(this.target, this.speedMultiplier);
            }
        }

        @Override
        public void stop() {
            this.target = null;
            this.owner.getNavigation().stop();
        }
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
