package dev.theosis.corecraft.entity;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Set;
import java.util.function.Predicate;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.SimpleContainer;

/**
 * Transitional registered entity implementation for source-catalogued entities
 * that do not yet have a dedicated Java runtime class. Its dimensions, spawn
 * category and basic combat attributes are sourced per identifier; entity-specific
 * projectile physics, vehicle behavior, advanced AI and models remain separate work.
 *
 * Bedrock component-group membership and entity properties are persisted as
 * source state. Health, movement and attack payloads are adapted to vanilla attributes.
 */
public class CoreCraftEntity extends PathfinderMob implements BedrockVariantSubject, BedrockFamilySubject, BedrockEntityEventSubject, OwnableEntity, InventoryCarrier {
    private static final String BEDROCK_GROUPS_TAG = "CoreCraftBedrockGroups";
    private static final String BEDROCK_PROPERTIES_TAG = "CoreCraftBedrockProperties";
    private static final String BEDROCK_RUNTIME_TAG = "CoreCraftBedrockRuntime";
    private static final String BEDROCK_OWNER_TAG = "CoreCraftBedrockOwner";
    private static final String BEDROCK_TIMERS_TAG = "CoreCraftBedrockTimers";
    private static final String BEDROCK_ROOT_TIMERS_INITIALIZED_TAG = "CoreCraftBedrockRootTimersInitialized";
    private static final String BEDROCK_HOME_POSITION_TAG = "CoreCraftBedrockHomePosition";

    private final Set<String> bedrockComponentGroups = new LinkedHashSet<>();
    private final CompoundTag bedrockProperties = new CompoundTag();
    private final CompoundTag bedrockRuntimeData = new CompoundTag();
    private final Map<String, Integer> bedrockTimerState = new java.util.LinkedHashMap<>();
    private final Set<Class<?>> bedrockGoalTypes = new LinkedHashSet<>();
    private boolean bedrockNavigationDefaultsCaptured;
    private boolean bedrockDefaultCanOpenDoors;
    private boolean bedrockDefaultCanPassDoors;
    private boolean bedrockFlightNavigationActive;
    private boolean bedrockDefaultNoGravity;
    private net.minecraft.world.entity.ai.control.MoveControl bedrockDefaultMoveControl;
    private final Set<net.minecraft.world.entity.ai.goal.Goal> bedrockGoals = new LinkedHashSet<>();
    private final Set<net.minecraft.world.entity.ai.goal.Goal> bedrockTargetGoals = new LinkedHashSet<>();
    private boolean bedrockRootTimerInitialized;
    private boolean bedrockGoalsDirty;
    private boolean bedrockAiTicking;
    private UUID bedrockOwnerUUID;
    private net.minecraft.core.BlockPos bedrockHomePosition;
    private double bedrockGoHomeReachedDistanceSqr = Double.NaN;
    private SimpleContainer bedrockInventory = new SimpleContainer(0);

    @Override
    public final UUID getOwnerUUID() {
        return this.bedrockOwnerUUID;
    }

    /** Sets the source-backed owner reference used by Bedrock owner filters. */
    public final void setBedrockOwnerUUID(UUID ownerUUID) {
        this.bedrockOwnerUUID = ownerUUID;
    }

    private record BedrockTameableDefinition(Set<ResourceLocation> itemIds,
                                                 float probability,
                                                 String eventName) {
        private boolean accepts(ItemStack stack) {
            if (stack == null || stack.isEmpty()) return false;
            for (ResourceLocation itemId : this.itemIds) {
                if (BuiltInRegistries.ITEM.containsKey(itemId)
                    && stack.is(BuiltInRegistries.ITEM.get(itemId))) {
                    return true;
                }
            }
            return false;
        }
    }

    public CoreCraftEntity(EntityType<? extends CoreCraftEntity> type, Level level) {
        super(type, level);
        this.bedrockDefaultNoGravity = this.isNoGravity();
        this.bedrockDefaultMoveControl = this.moveControl;
        initializeBedrockPropertyDefaults();
        refreshBedrockInventoryCapacity();
        refreshBedrockComponentAttributes();
        rebuildBedrockGoals();
    }

    @Override
    public void tick() {
        this.bedrockAiTicking = true;
        if (!this.level().isClientSide && this.bedrockHomePosition == null
            && hasBedrockComponent("minecraft:home")) {
            // Capture before vanilla AI can move the entity on its first server tick.
            this.bedrockHomePosition = this.blockPosition();
        }

        try {
            super.tick();
        } finally {
            this.bedrockAiTicking = false;
        }
        if (!this.level().isClientSide) {
            BedrockEntityTimerRuntime.tick(this);
            // Component events may run from inside a Goal.tick(). Mutating GoalSelector
            // during its iteration causes ConcurrentModificationException, so rebuild only
            // after Mob.tick() has finished iterating its selectors.
            if (this.bedrockGoalsDirty) rebuildBedrockGoals();
        }
    }

    @Override
    public final String getBedrockEntityId() {
        return BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
    }

    @Override
    public final Entity getBedrockEntity() {
        return this;
    }

    /**
     * Applies the source walk-navigation door capabilities. Root values are
     * overridden by active component groups in activation order. The original
     * vanilla defaults are retained so removing a group cannot leave stale flags.
     */
    private void configureBedrockNavigation(String entityId) {
        Set<String> activeComponents = getBedrockComponentIds();
        boolean usesFlightNavigation = activeComponents.contains("minecraft:can_fly")
            || activeComponents.contains("minecraft:navigation.fly");

        if (usesFlightNavigation != this.bedrockFlightNavigationActive) {
            this.getNavigation().stop();
            if (usesFlightNavigation) {
                net.minecraft.world.entity.ai.navigation.FlyingPathNavigation navigation =
                    new net.minecraft.world.entity.ai.navigation.FlyingPathNavigation(this, this.level());
                JsonElement flightNavigationData = BedrockEntityEventRegistry.getRootComponent(
                    entityId, "minecraft:navigation.fly");
                for (String groupId : this.bedrockComponentGroups) {
                    JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
                    if (group == null || !group.isJsonObject()) continue;
                    JsonElement groupNavigation = group.getAsJsonObject().get("minecraft:navigation.fly");
                    if (groupNavigation != null) flightNavigationData = groupNavigation;
                }
                boolean canOpenDoors = false;
                boolean canPassDoors = false;
                if (flightNavigationData != null && flightNavigationData.isJsonObject()) {
                    JsonObject options = flightNavigationData.getAsJsonObject();
                    Boolean open = readBedrockGoalBoolean(options.get("can_open_doors"), false);
                    Boolean pass = readBedrockGoalBoolean(options.get("can_pass_doors"), false);
                    if (open != null) canOpenDoors = open;
                    if (pass != null) canPassDoors = pass;
                }
                navigation.setCanOpenDoors(canOpenDoors);
                navigation.setCanPassDoors(canPassDoors);
                this.navigation = navigation;
                this.moveControl = new net.minecraft.world.entity.ai.control.FlyingMoveControl(
                    this, 20, true);
            } else {
                this.navigation = new net.minecraft.world.entity.ai.navigation.GroundPathNavigation(
                    this, this.level());
                this.moveControl = this.bedrockDefaultMoveControl;
            }
            this.bedrockFlightNavigationActive = usesFlightNavigation;
        }

        configureBedrockPhysics(entityId);
        if (!(this.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation navigation)) {
            return;
        }
        if (!this.bedrockNavigationDefaultsCaptured) {
            this.bedrockDefaultCanOpenDoors = navigation.canOpenDoors();
            this.bedrockDefaultCanPassDoors = navigation.canPassDoors();
            this.bedrockNavigationDefaultsCaptured = true;
        }

        JsonElement navigationData = BedrockEntityEventRegistry.getRootComponent(
            entityId, "minecraft:navigation.walk");
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (group == null || !group.isJsonObject()) continue;
            JsonElement groupNavigation = group.getAsJsonObject().get("minecraft:navigation.walk");
            if (groupNavigation != null) navigationData = groupNavigation;
        }

        boolean canOpenDoors = this.bedrockDefaultCanOpenDoors;
        boolean canPassDoors = this.bedrockDefaultCanPassDoors;
        if (navigationData != null && navigationData.isJsonObject()) {
            JsonObject options = navigationData.getAsJsonObject();
            Boolean open = readBedrockGoalBoolean(
                options.get("can_open_doors"), this.bedrockDefaultCanOpenDoors);
            Boolean pass = readBedrockGoalBoolean(
                options.get("can_pass_doors"), this.bedrockDefaultCanPassDoors);
            if (open != null) canOpenDoors = open;
            if (pass != null) canPassDoors = pass;
        }
        navigation.setCanOpenDoors(canOpenDoors);
        navigation.setCanPassDoors(canPassDoors);
    }

    /**
     * Resolves source physics independently from navigation. A flying mob may
     * still have gravity (for example, the owl's root physics component says
     * has_gravity=true). Root values are overridden by active component groups.
     */
    private void configureBedrockPhysics(String entityId) {
        JsonElement physics = BedrockEntityEventRegistry.getRootComponent(
            entityId, "minecraft:physics");
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (group == null || !group.isJsonObject()) continue;
            JsonElement groupPhysics = group.getAsJsonObject().get("minecraft:physics");
            if (groupPhysics != null) physics = groupPhysics;
        }

        boolean noGravity = this.bedrockDefaultNoGravity;
        if (physics != null && physics.isJsonObject()) {
            Boolean hasGravity = readBedrockGoalBoolean(
                physics.getAsJsonObject().get("has_gravity"), !this.bedrockDefaultNoGravity);
            if (hasGravity != null) noGravity = !hasGravity;
        }
        this.setNoGravity(noGravity);
    }

    final Map<String, Integer> getBedrockTimerState() {
        return this.bedrockTimerState;
    }

    final boolean isBedrockRootTimerInitialized() {
        return this.bedrockRootTimerInitialized;
    }

    final void setBedrockRootTimerInitialized(boolean initialized) {
        this.bedrockRootTimerInitialized = initialized;
    }

    /**
     * Dispatches a named event from the packaged Bedrock source plan.
     * Callers should invoke this on the logical server after the corresponding
     * Bedrock trigger condition has been established.
     */
    public final BedrockEntityEventRuntime.ExecutionResult triggerBedrockEvent(String eventName) {
        return triggerBedrockEvent(eventName, null);
    }

    /**
     * Dispatches a named Bedrock event with the actual interaction counterpart.
     * The other entity is never inferred or substituted when the caller omits it.
     */
    public final BedrockEntityEventRuntime.ExecutionResult triggerBedrockEvent(String eventName, Entity other) {
        if (this.level().isClientSide || eventName == null || eventName.isBlank()) {
            return new BedrockEntityEventRuntime.ExecutionResult(0, 1);
        }
        String javaEntityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        com.google.gson.JsonElement action =
            BedrockEntityEventRegistry.getEventAction(javaEntityId, eventName);
        if (action == null) {
            return new BedrockEntityEventRuntime.ExecutionResult(0, 1);
        }
        return BedrockEntityEventRuntime.execute(this, other, action);
    }

    /**
     * Handles the Bedrock {@code minecraft:tameable} component from the entity's
     * original root-component data. Only declared tame items are accepted.
     */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        BedrockTameableDefinition tameable = getBedrockTameableDefinition();
        ItemStack held = player.getItemInHand(hand);
        if (this.getOwnerUUID() == null && tameable != null && tameable.accepts(held)) {
            if (!this.level().isClientSide) {
                tryBedrockTame(player.getUUID(), player, held, player.getAbilities().instabuild,
                    this.random.nextFloat());
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    private BedrockTameableDefinition getBedrockTameableDefinition() {
        ResourceLocation entityKey = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType());
        if (entityKey == null) return null;
        String javaEntityId = entityKey.toString();
        JsonElement source = BedrockEntityEventRegistry.getRootComponent(
            javaEntityId, "minecraft:tameable");
        // Bedrock commonly places tameable settings in spawn-activated component
        // groups (for example, the adult cassowary's cc:tameable group).
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(javaEntityId, groupId);
            if (group != null && group.isJsonObject()) {
                JsonElement groupTameable = group.getAsJsonObject().get("minecraft:tameable");
                if (groupTameable != null) source = groupTameable;
            }
        }
        if (source == null || !source.isJsonObject()) return null;

        JsonObject component = source.getAsJsonObject();
        JsonElement tameItems = component.get("tame_items");
        if (tameItems == null || !tameItems.isJsonArray() || tameItems.getAsJsonArray().isEmpty()) {
            return null;
        }

        Set<ResourceLocation> itemIds = new LinkedHashSet<>();
        for (JsonElement item : tameItems.getAsJsonArray()) {
            if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()) return null;
            String identifier = item.getAsString().trim();
            if (identifier.isEmpty()) return null;
            if (identifier.startsWith("cc:")) {
                identifier = "corecraft:" + identifier.substring("cc:".length());
            } else if (!identifier.contains(":")) {
                identifier = "minecraft:" + identifier;
            }
            ResourceLocation itemId = ResourceLocation.tryParse(identifier);
            if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) return null;
            itemIds.add(itemId);
        }
        if (itemIds.isEmpty()) return null;

        float probability = 1.0F;
        JsonElement probabilityElement = component.get("probability");
        if (probabilityElement != null) {
            if (!probabilityElement.isJsonPrimitive()
                || !probabilityElement.getAsJsonPrimitive().isNumber()) return null;
            double value = probabilityElement.getAsDouble();
            if (!Double.isFinite(value) || value < 0.0D || value > 1.0D) return null;
            probability = (float) value;
        }

        String eventName = null;
        JsonElement eventElement = component.get("tame_event");
        if (eventElement != null) {
            if (eventElement.isJsonPrimitive()
                && eventElement.getAsJsonPrimitive().isString()) {
                eventName = eventElement.getAsString();
            } else if (eventElement.isJsonObject()) {
                JsonObject event = eventElement.getAsJsonObject();
                JsonElement name = event.get("event");
                JsonElement target = event.get("target");
                if (name == null || !name.isJsonPrimitive()
                    || !name.getAsJsonPrimitive().isString()) return null;
                if (target != null && (!target.isJsonPrimitive()
                    || !target.getAsJsonPrimitive().isString()
                    || !"self".equals(target.getAsString()))) return null;
                eventName = name.getAsString();
            } else {
                return null;
            }
            if (eventName == null || eventName.isBlank()
                || BedrockEntityEventRegistry.getEventAction(javaEntityId, eventName) == null) {
                return null;
            }
        }

        return new BedrockTameableDefinition(Set.copyOf(itemIds), probability, eventName);
    }

    /**
     * Applies one source-defined taming attempt. The source probability is checked
     * per eligible item use; failed attempts still consume one item unless creative.
     * Package visibility keeps the behavior deterministic in GameTests.
     */
    boolean tryBedrockTame(UUID ownerUuid, Entity other, ItemStack held,
                           boolean creative, float roll) {
        if (this.level().isClientSide || ownerUuid == null || this.getOwnerUUID() != null
            || !Float.isFinite(roll) || roll < 0.0F || roll >= 1.0F) {
            return false;
        }
        BedrockTameableDefinition tameable = getBedrockTameableDefinition();
        if (tameable == null || !tameable.accepts(held)) return false;

        if (!creative) held.shrink(1);
        boolean succeeded = roll < tameable.probability();
        if (succeeded) {
            this.setBedrockOwnerUUID(ownerUuid);
            if (tameable.eventName() != null) {
                triggerBedrockEvent(tameable.eventName(), other);
            }
        }

        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
                succeeded ? ParticleTypes.HEART : ParticleTypes.SMOKE,
                this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(),
                7, 0.35D, 0.35D, 0.35D, 0.02D
            );
        }
        return true;
    }

    /**
     * Adds a Bedrock component group to this entity's state.
     *
     * @return true when the group was not already active
     */
    public final boolean addBedrockComponentGroup(String groupId) {
        String key = requireBedrockKey(groupId);
        boolean changed = this.bedrockComponentGroups.add(key);
        if (changed) {
            BedrockEntityTimerRuntime.onGroupAdded(this, key);
            refreshBedrockInventoryCapacity();
            refreshBedrockComponentAttributes();
            this.bedrockGoalsDirty = true;
            // Navigation and physics are safe to refresh outside this entity's AI tick.
            // Keep GoalSelector mutations deferred while selectors may be iterating.
            if (!this.bedrockAiTicking) {
                configureBedrockNavigation(getBedrockEntityId());
            }
        }
        return changed;
    }

    /**
     * Removes a Bedrock component group from this entity's state.
     *
     * @return true when the group was active
     */
    public final boolean removeBedrockComponentGroup(String groupId) {
        String key = requireBedrockKey(groupId);
        boolean changed = this.bedrockComponentGroups.remove(key);
        if (changed) {
            BedrockEntityTimerRuntime.onGroupRemoved(this, key);
            refreshBedrockInventoryCapacity();
            refreshBedrockComponentAttributes();
            this.bedrockGoalsDirty = true;
            // Restore navigation immediately when possible; goal removal remains deferred.
            if (!this.bedrockAiTicking) {
                configureBedrockNavigation(getBedrockEntityId());
            }
        }
        return changed;
    }

    public final boolean hasBedrockComponentGroup(String groupId) {
        return this.bedrockComponentGroups.contains(requireBedrockKey(groupId));
    }

    public final Set<String> getBedrockComponentGroups() {
        return Collections.unmodifiableSet(this.bedrockComponentGroups);
    }

    /** Returns source root components unioned with components in active groups. */
    public final Set<String> getBedrockComponentIds() {
        String javaEntityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        Set<String> componentIds = new LinkedHashSet<>(
            BedrockEntityEventRegistry.getRootComponentKeys(javaEntityId)
        );
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(javaEntityId, groupId);
            if (group != null && group.isJsonObject()) {
                componentIds.addAll(group.getAsJsonObject().keySet());
            }
        }
        return Collections.unmodifiableSet(componentIds);
    }

    public final boolean hasBedrockComponent(String componentId) {
        return componentId != null && !componentId.isBlank()
            && getBedrockComponentIds().contains(componentId);
    }

    /** Returns Bedrock type families declared by root components and active groups. */
    public final Set<String> getBedrockFamilies() {
        String javaEntityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        Set<String> families = new LinkedHashSet<>();
        JsonElement rootTypeFamily = BedrockEntityEventRegistry.getRootComponent(
            javaEntityId, "minecraft:type_family");
        if (rootTypeFamily != null) {
            JsonObject rootComponents = new JsonObject();
            rootComponents.add("minecraft:type_family", rootTypeFamily);
            collectBedrockFamilies(families, rootComponents);
        }
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(javaEntityId, groupId);
            collectBedrockFamilies(families, group);
        }
        return Collections.unmodifiableSet(families);
    }

    static void collectBedrockFamilies(Set<String> families, JsonElement components) {
        if (families == null || components == null || !components.isJsonObject()) return;
        JsonElement typeFamily = components.getAsJsonObject().get("minecraft:type_family");
        if (typeFamily == null || !typeFamily.isJsonObject()) return;
        JsonElement values = typeFamily.getAsJsonObject().get("family");
        if (values == null || !values.isJsonArray()) return;
        for (JsonElement value : values.getAsJsonArray()) {
            if (value != null && value.isJsonPrimitive()
                && value.getAsJsonPrimitive().isString() && !value.getAsString().isBlank()) {
                families.add(value.getAsString());
            }
        }
    }

    /**
     * Reads the root Bedrock variant (defaulting to zero), then applies variant
     * components from active groups in their persisted insertion order.
     * Malformed values fail closed by returning null.
     */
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
        java.util.List<JsonElement> activeGroupComponents = new java.util.ArrayList<>();
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (group != null) activeGroupComponents.add(group);
        }
        JsonElement rootComponent = BedrockEntityEventRegistry.getRootComponent(entityId, componentId);
        return resolveBedrockIntegerComponent(rootComponent, activeGroupComponents, componentId);
    }

    static Integer resolveBedrockVariant(Iterable<JsonElement> activeGroupComponents) {
        return resolveBedrockVariant(null, activeGroupComponents);
    }

    static Integer resolveBedrockVariant(JsonElement rootVariant,
                                         Iterable<JsonElement> activeGroupComponents) {
        return resolveBedrockIntegerComponent(rootVariant, activeGroupComponents, "minecraft:variant");
    }

    /** Resolves a root integer component followed by active-group overrides in insertion order. */
    static Integer resolveBedrockIntegerComponent(JsonElement rootComponent,
                                                  Iterable<JsonElement> activeGroupComponents,
                                                  String componentId) {
        if (componentId == null || componentId.isBlank()) return null;
        Integer value = readBedrockVariant(rootComponent);
        if (rootComponent == null) value = Integer.valueOf(0);
        if (value == null) return null;
        if (activeGroupComponents == null) return value;
        for (JsonElement group : activeGroupComponents) {
            if (group == null || !group.isJsonObject()) continue;
            JsonElement component = group.getAsJsonObject().get(componentId);
            if (component != null) {
                value = readBedrockVariant(component);
                if (value == null) return null;
            }
        }
        return value;
    }

    static Integer readBedrockVariant(JsonElement component) {
        if (component == null || !component.isJsonObject()) return null;
        JsonElement value = component.getAsJsonObject().get("value");
        if (value == null || !value.isJsonPrimitive()
            || !value.getAsJsonPrimitive().isNumber()) return null;
        double numeric = value.getAsDouble();
        if (!Double.isFinite(numeric) || numeric != Math.rint(numeric)
            || numeric < Integer.MIN_VALUE || numeric > Integer.MAX_VALUE) return null;
        return (int) numeric;
    }

    /** Stores a typed NBT value; callers are responsible for Molang evaluation. */
    public final void setBedrockProperty(String propertyId, Tag value) {
        this.bedrockProperties.put(requireBedrockKey(propertyId), value.copy());
    }

    /** Returns a defensive copy so callers cannot mutate entity state indirectly. */
    public final Tag getBedrockProperty(String propertyId) {
        Tag value = this.bedrockProperties.get(requireBedrockKey(propertyId));
        return value == null ? null : value.copy();
    }

    @Override
    public final CompoundTag getBedrockRuntimeData() {
        return this.bedrockRuntimeData;
    }

    public final boolean removeBedrockProperty(String propertyId) {
        String key = requireBedrockKey(propertyId);
        if (!this.bedrockProperties.contains(key)) {
            return false;
        }
        this.bedrockProperties.remove(key);
        return true;
    }

    /**
     * Loads source-declared Bedrock property defaults before event filters or
     * event actions run. Runtime event values override these defaults.
     */
    private void initializeBedrockPropertyDefaults() {
        // CompoundTag#getAllKeys is a live view; snapshot it before removing
        // previous runtime values during NBT restoration.
        for (String key : Set.copyOf(this.bedrockProperties.getAllKeys())) {
            this.bedrockProperties.remove(key);
        }

        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType()).toString();
        JsonObject definitions = BedrockEntityEventRegistry.getPropertyDefinitions(entityId);
        for (var entry : definitions.entrySet()) {
            Tag defaultValue = readBedrockPropertyDefault(entry.getValue());
            if (defaultValue != null) {
                this.bedrockProperties.put(entry.getKey(), defaultValue);
            }
        }
    }

    private static Tag readBedrockPropertyDefault(JsonElement definition) {
        if (definition == null || !definition.isJsonObject()) return null;
        JsonObject object = definition.getAsJsonObject();
        JsonElement typeValue = object.get("type");
        JsonElement defaultValue = object.get("default");
        if (typeValue == null || !typeValue.isJsonPrimitive()
            || !typeValue.getAsJsonPrimitive().isString()
            || defaultValue == null || !defaultValue.isJsonPrimitive()) {
            return null;
        }

        String type = typeValue.getAsString();
        switch (type) {
            case "bool" -> {
                if (!defaultValue.getAsJsonPrimitive().isBoolean()) return null;
                return ByteTag.valueOf((byte) (defaultValue.getAsBoolean() ? 1 : 0));
            }
            case "int" -> {
                if (!defaultValue.getAsJsonPrimitive().isNumber()) return null;
                double value = defaultValue.getAsDouble();
                if (!Double.isFinite(value) || value != Math.rint(value)
                    || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) return null;
                return IntTag.valueOf((int) value);
            }
            case "float" -> {
                if (!defaultValue.getAsJsonPrimitive().isNumber()) return null;
                double value = defaultValue.getAsDouble();
                if (!Double.isFinite(value)) return null;
                return DoubleTag.valueOf(value);
            }
            case "enum" -> {
                if (!defaultValue.getAsJsonPrimitive().isString()) return null;
                return StringTag.valueOf(defaultValue.getAsString());
            }
            default -> {
                return null;
            }
        }
    }

    private static String requireBedrockKey(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Bedrock group/property identifiers must not be blank");
        }
        return value;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        BedrockInventoryPersistence.write(this, tag);
        if (this.bedrockOwnerUUID != null) {
            tag.putUUID(BEDROCK_OWNER_TAG, this.bedrockOwnerUUID);
        } else {
            tag.remove(BEDROCK_OWNER_TAG);
        }

        ListTag groups = new ListTag();
        for (String group : this.bedrockComponentGroups) {
            groups.add(StringTag.valueOf(group));
        }
        tag.put(BEDROCK_GROUPS_TAG, groups);
        tag.put(BEDROCK_PROPERTIES_TAG, this.bedrockProperties.copy());
        tag.put(BEDROCK_RUNTIME_TAG, this.bedrockRuntimeData.copy());
        CompoundTag timers = new CompoundTag();
        for (Map.Entry<String, Integer> timer : this.bedrockTimerState.entrySet()) {
            if (timer.getValue() != null && timer.getValue() >= 0) {
                timers.putInt(timer.getKey(), timer.getValue());
            }
        }
        tag.put(BEDROCK_TIMERS_TAG, timers);
        tag.putBoolean(BEDROCK_ROOT_TIMERS_INITIALIZED_TAG, this.bedrockRootTimerInitialized);
        if (this.bedrockHomePosition != null) {
            tag.putLong(BEDROCK_HOME_POSITION_TAG, this.bedrockHomePosition.asLong());
        } else {
            tag.remove(BEDROCK_HOME_POSITION_TAG);
        }

    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.bedrockOwnerUUID = tag.hasUUID(BEDROCK_OWNER_TAG)
            ? tag.getUUID(BEDROCK_OWNER_TAG) : null;
        this.bedrockHomePosition = tag.contains(BEDROCK_HOME_POSITION_TAG, Tag.TAG_LONG)
            ? net.minecraft.core.BlockPos.of(tag.getLong(BEDROCK_HOME_POSITION_TAG)) : null;


        this.bedrockComponentGroups.clear();
        this.bedrockTimerState.clear();
        for (String key : Set.copyOf(this.bedrockRuntimeData.getAllKeys())) {
            this.bedrockRuntimeData.remove(key);
        }
        if (tag.contains(BEDROCK_RUNTIME_TAG, Tag.TAG_COMPOUND)) {
            this.bedrockRuntimeData.merge(tag.getCompound(BEDROCK_RUNTIME_TAG).copy());
        }
        this.bedrockRootTimerInitialized = tag.getBoolean(BEDROCK_ROOT_TIMERS_INITIALIZED_TAG);
        if (tag.contains(BEDROCK_TIMERS_TAG, Tag.TAG_COMPOUND)) {
            CompoundTag timers = tag.getCompound(BEDROCK_TIMERS_TAG);
            for (String key : timers.getAllKeys()) {
                int remaining = timers.getInt(key);
                if (!key.isBlank() && remaining >= 0) {
                    this.bedrockTimerState.put(key, remaining);
                }
            }
        }
        ListTag groups = tag.getList(BEDROCK_GROUPS_TAG, Tag.TAG_STRING);
        for (int index = 0; index < groups.size(); index++) {
            String group = groups.getString(index);
            if (!group.isBlank()) {
                this.bedrockComponentGroups.add(group);
            }
        }

        refreshBedrockInventoryCapacity();
        BedrockInventoryPersistence.read(this, tag);
        initializeBedrockPropertyDefaults();
        if (tag.contains(BEDROCK_PROPERTIES_TAG, Tag.TAG_COMPOUND)) {
            // Saved runtime values override source-declared defaults.
            this.bedrockProperties.merge(tag.getCompound(BEDROCK_PROPERTIES_TAG).copy());
        }
        refreshBedrockComponentAttributes();
        rebuildBedrockGoals();
        BedrockEntityTimerRuntime.restoreActiveTimers(this);
    }

    /**
     * Rebuilds the safe generic AI subset from root components and active groups.
     * Group values override root values; unsupported behavior components are
     * deliberately left to later dedicated adapters.
     */
    private void rebuildBedrockGoals() {
        this.bedrockGoalsDirty = false;
        this.goalSelector.removeAllGoals(this.bedrockGoals::contains);
        this.targetSelector.removeAllGoals(this.bedrockTargetGoals::contains);
        this.bedrockGoals.clear();
        this.bedrockTargetGoals.clear();
        this.bedrockGoalTypes.clear();

        String entityId = getBedrockEntityId();
        configureBedrockNavigation(entityId);
        Map<String, JsonElement> behaviors = new java.util.LinkedHashMap<>();
        for (String componentId : BedrockEntityEventRegistry.getRootComponentKeys(entityId)) {
            if (componentId.startsWith("minecraft:behavior.")) {
                JsonElement component = BedrockEntityEventRegistry.getRootComponent(entityId, componentId);
                if (component != null) behaviors.put(componentId, component);
            }
        }
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (group == null || !group.isJsonObject()) continue;
            for (Map.Entry<String, JsonElement> entry : group.getAsJsonObject().entrySet()) {
                if (entry.getKey().startsWith("minecraft:behavior.")) {
                    behaviors.put(entry.getKey(), entry.getValue());
                }
            }
        }

        for (Map.Entry<String, JsonElement> entry : behaviors.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            String behavior = entry.getKey();
            JsonObject options = entry.getValue().getAsJsonObject();
            int fallbackPriority = switch (behavior) {
                case "minecraft:behavior.float" -> 0;
                case "minecraft:behavior.open_door" -> 0;
                case "minecraft:behavior.hurt_by_target" -> 1;
                case "minecraft:behavior.nearest_attackable_target" -> 4;
                case "minecraft:behavior.avoid_mob_type" -> 3;
                case "minecraft:behavior.panic" -> 2;
                case "minecraft:behavior.melee_attack" -> 3;
                case "minecraft:behavior.tempt" -> 4;
                case "minecraft:behavior.random_stroll" -> 5;
                case "minecraft:behavior.move_to_block" -> 4;
                case "minecraft:behavior.random_fly" -> 4; // Preempt same-priority random strolling while source flight is active.
                case "minecraft:behavior.pickup_items" -> 4; // Preempt same-priority random strolling when an item-pickup group activates.
                case "minecraft:behavior.follow_owner" -> 2;
                case "minecraft:behavior.move_indoors" -> 0;
                case "minecraft:behavior.go_home" -> 0;
                case "minecraft:behavior.restrict_open_door" -> 0;
                case "minecraft:behavior.look_at_player" -> 6;
                case "minecraft:behavior.random_look_around" -> 7;
                default -> 5;
            };
            Integer priority = readBedrockGoalPriority(options.get("priority"), fallbackPriority);
            if (priority == null) continue;

            switch (behavior) {
                case "minecraft:behavior.float" ->
                    addBedrockGoal(priority, new FloatGoal(this), false);
                case "minecraft:behavior.restrict_open_door" ->
                    addBedrockGoal(priority, new BedrockRestrictOpenDoorGoal(this), false);
                case "minecraft:behavior.open_door" -> {
                    if (!(this.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation navigation)
                        || !navigation.canOpenDoors() || !navigation.canPassDoors()) continue;
                    Boolean closeDoorAfter = readBedrockGoalBoolean(options.get("close_door_after"), true);
                    if (closeDoorAfter != null) {
                        addBedrockGoal(priority,
                            new net.minecraft.world.entity.ai.goal.OpenDoorGoal(this, closeDoorAfter), false);
                    }
                }
                case "minecraft:behavior.look_at_player" -> {
                    double distance = readGoalNumber(options, "look_distance",
                        readGoalNumber(options, "target_distance", 8.0D));
                    double probability = readGoalNumber(options, "probability", 0.02D);
                    if (distance > 0.0D && distance <= 128.0D
                        && probability >= 0.0D && probability <= 1.0D) {
                        addBedrockGoal(priority, new LookAtPlayerGoal(
                            this, Player.class, (float) distance, (float) probability), false);
                    }
                }
                case "minecraft:behavior.random_look_around" ->
                    addBedrockGoal(priority, new RandomLookAroundGoal(this), false);
                case "minecraft:behavior.random_stroll" -> {
                    double speed = readGoalNumber(options, "speed_multiplier", 1.0D);
                    if (speed > 0.0D && speed <= 16.0D) {
                        addBedrockGoal(priority, new WaterAvoidingRandomStrollGoal(this, speed), false);
                    }
                }
                case "minecraft:behavior.panic" -> {
                    double speed = readGoalNumber(options, "speed_multiplier", 1.0D);
                    if (speed > 0.0D && speed <= 16.0D) {
                        addBedrockGoal(priority, new net.minecraft.world.entity.ai.goal.PanicGoal(this, speed), false);
                    }
                }
                case "minecraft:behavior.hurt_by_target" -> {
                    JsonElement entityTypes = options.get("entity_types");
                    if (entityTypes == null) {
                        addBedrockGoal(priority,
                            new net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal(this), true);
                    } else if (entityTypes.isJsonArray() || entityTypes.isJsonObject()) {
                        addBedrockGoal(priority, new FilteredHurtByTargetGoal(
                            this, target -> matchesBedrockTargetTypes(target, entityTypes)), true);
                    }
                }
                case "minecraft:behavior.avoid_mob_type" -> {
                    JsonElement entityTypes = options.get("entity_types");
                    if (entityTypes == null || !entityTypes.isJsonArray()
                        || entityTypes.getAsJsonArray().isEmpty()) continue;
                    double maxDistance = getBedrockTargetTypesMaxDistance(entityTypes);
                    double walkSpeed = readGoalNumber(options, "walk_speed_multiplier", 1.0D);
                    double sprintSpeed = readGoalNumber(options, "sprint_speed_multiplier", 1.5D);
                    if (maxDistance > 0.0D && maxDistance <= 512.0D
                        && walkSpeed > 0.0D && walkSpeed <= 16.0D
                        && sprintSpeed > 0.0D && sprintSpeed <= 16.0D) {
                        addBedrockGoal(priority,
                            new net.minecraft.world.entity.ai.goal.AvoidEntityGoal<>(
                                this, net.minecraft.world.entity.LivingEntity.class,
                                (float) maxDistance, walkSpeed, sprintSpeed,
                                target -> matchesBedrockTargetTypes(target, entityTypes)),
                            false);
                    }
                }
                case "minecraft:behavior.nearest_attackable_target" -> {
                    JsonElement entityTypes = options.get("entity_types");
                    if (entityTypes == null || !entityTypes.isJsonArray()
                        || entityTypes.getAsJsonArray().isEmpty()) continue;
                    int scanInterval = readBedrockGoalInteger(options.get("scan_interval"), 10, 1, 1200);
                    Boolean mustSee = readBedrockGoalBoolean(options.get("must_see"), true);
                    if (scanInterval <= 0 || mustSee == null) continue;
                    addBedrockGoal(priority,
                        new net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal<>(
                            this, net.minecraft.world.entity.LivingEntity.class, scanInterval,
                            mustSee, false, target -> matchesBedrockTargetTypes(target, entityTypes)),
                        true);
                }
                case "minecraft:behavior.melee_attack" -> {
                    double speed = readGoalNumber(options, "speed_multiplier", 1.0D);
                    if (speed > 0.0D && speed <= 16.0D) {
                        addBedrockGoal(priority, new net.minecraft.world.entity.ai.goal.MeleeAttackGoal(
                            this, speed, true), false);
                    }
                }
                case "minecraft:behavior.pickup_items" -> {
                    if (supportsBedrockPickupItems(options)) {
                        addBedrockGoal(priority, new BedrockPickupItemsGoal(this, options), false);
                    }
                }
                case "minecraft:behavior.move_to_block" -> {
                    JsonElement targetBlockFilters = options.get("target_block_filters");
                    if ((targetBlockFilters != null
                            && !BedrockBlockFilterRuntime.evaluate(
                                net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                                targetBlockFilters).supported())
                        || (options.has("on_stay_completed")
                            && readBedrockMoveToBlockEvent(options.get("on_stay_completed")) == null)) {
                        continue;
                    }
                    List<BedrockMoveToBlockGoal.TargetBlock> targets =
                        readBedrockMoveToBlockTargets(options.get("target_blocks"));
                    int searchRange = readBedrockGoalInteger(options.get("search_range"), 0, 1, 64);
                    int searchHeight = readBedrockGoalInteger(options.get("search_height"), 1, 0, 64);
                    int tickInterval = readBedrockGoalInteger(options.get("tick_interval"), 20, 1, 1200);
                    double goalRadius = readGoalNumber(options, "goal_radius", 0.5D);
                    double speed = readGoalNumber(options, "speed_multiplier", 1.0D);
                    Double configuredChance = options.has("start_chance")
                        ? readFiniteNumber(options.get("start_chance")) : 1.0D;
                    double startChance = configuredChance == null ? -1.0D
                        : configuredChance > 1.0D ? configuredChance / 100.0D : configuredChance;
                    int stayDuration = readBedrockGoalInteger(options.get("stay_duration"), 0, 0, 72000);
                    double[] offset = readBedrockMoveToBlockOffset(options.get("target_offset"));
                    String selection = options.has("target_selection_method")
                        && options.get("target_selection_method").isJsonPrimitive()
                        && options.getAsJsonPrimitive("target_selection_method").isString()
                        ? options.get("target_selection_method").getAsString() : "nearest";
                    String onReachEvent = readBedrockMoveToBlockEvent(options.get("on_reach"));
                    String onStayCompletedEvent = readBedrockMoveToBlockEvent(options.get("on_stay_completed"));
                    if (!targets.isEmpty() && searchRange > 0 && searchHeight >= 0
                        && tickInterval > 0 && goalRadius > 0.0D && goalRadius <= 8.0D
                        && speed > 0.0D && speed <= 16.0D
                        && startChance >= 0.0D && startChance <= 1.0D
                        && stayDuration >= 0 && offset != null
                        && ("nearest".equals(selection) || "random".equals(selection))
                        && onReachEvent != null && onStayCompletedEvent != null) {
                        addBedrockGoal(priority, new BedrockMoveToBlockGoal(
                            this, targets, targetBlockFilters, searchRange, searchHeight, tickInterval, goalRadius, speed,
                            startChance, offset[0], offset[1], offset[2], "random".equals(selection),
                            stayDuration, onReachEvent, onStayCompletedEvent), false);
                    }
                }
                case "minecraft:behavior.random_fly" -> {
                    int xzDistance = readBedrockGoalInteger(options.get("xz_dist"), 10, 1, 64);
                    int yDistance = readBedrockGoalInteger(options.get("y_dist"), 7, 1, 64);
                    Double yOffset = options.has("y_offset")
                        ? readFiniteNumber(options.get("y_offset")) : 0.0D;
                    Boolean avoidDamage = readBedrockGoalBoolean(options.get("avoid_damage_blocks"), false);
                    Boolean canLandOnTrees = readBedrockGoalBoolean(options.get("can_land_on_trees"), false);
                    if (xzDistance > 0 && yDistance > 0 && yOffset != null
                        && Math.abs(yOffset) <= 64.0D
                        && avoidDamage != null && canLandOnTrees != null
                        && this.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation) {
                        addBedrockGoal(priority, new BedrockRandomFlyGoal(
                            this, xzDistance, yDistance, yOffset, avoidDamage, canLandOnTrees), false);
                    }
                }
                case "minecraft:behavior.move_indoors" -> {
                    Double speed = options.has("speed_multiplier")
                        ? readFiniteNumber(options.get("speed_multiplier")) : 0.8D;
                    Double timeoutSeconds = options.has("timeout_cooldown")
                        ? readFiniteNumber(options.get("timeout_cooldown")) : 8.0D;
                    if (speed != null && speed > 0.0D && speed <= 16.0D
                        && timeoutSeconds != null && timeoutSeconds >= 0.0D
                        && timeoutSeconds <= 120.0D) {
                        addBedrockGoal(priority, new BedrockMoveIndoorsGoal(
                            this, speed, (int) Math.ceil(timeoutSeconds * 20.0D)), false);
                    }
                }
                case "minecraft:behavior.go_home" -> {
                    if (!hasBedrockComponent("minecraft:home")) continue;
                    Double goalRadius = options.has("goal_radius")
                        ? readFiniteNumber(options.get("goal_radius")) : 0.5D;
                    Double calculateNewPathRadius = options.has("calculate_new_path_radius")
                        ? readFiniteNumber(options.get("calculate_new_path_radius")) : 2.0D;
                    int interval = readBedrockGoalInteger(options.get("interval"), 120, 1, 72000);
                    Double speed = options.has("speed_multiplier")
                        ? readFiniteNumber(options.get("speed_multiplier")) : 1.0D;
                    java.util.List<String> onHomeEvents = readBedrockGoHomeEvents(options.get("on_home"));
                    java.util.List<String> onFailedEvents = readBedrockGoHomeEvents(options.get("on_failed"));
                    java.util.EnumSet<Goal.Flag> controlFlags =
                        readBedrockGoHomeControlFlags(options.get("control_flags"));
                    if (goalRadius != null && goalRadius > 0.0D && goalRadius <= 32.0D
                        && calculateNewPathRadius != null && calculateNewPathRadius >= 0.0D
                        && calculateNewPathRadius <= 32.0D && interval > 0
                        && speed != null && speed > 0.0D && speed <= 16.0D
                        && onHomeEvents != null && onFailedEvents != null && controlFlags != null) {
                        addBedrockGoal(priority, new BedrockGoHomeGoal(
                            this, goalRadius, calculateNewPathRadius, interval, speed,
                            onHomeEvents, onFailedEvents, controlFlags), false);
                    }
                }
                case "minecraft:behavior.follow_owner" -> {
                    JsonElement canTeleport = options.get("can_teleport");
                    Double startDistance = readFiniteNumber(options.get("start_distance"));
                    Double stopDistance = readFiniteNumber(options.get("stop_distance"));
                    Double configuredSpeed = options.has("speed_multiplier")
                        ? readFiniteNumber(options.get("speed_multiplier")) : 1.0D;
                    boolean explicitlyDisablesTeleport = canTeleport != null
                        && canTeleport.isJsonPrimitive()
                        && canTeleport.getAsJsonPrimitive().isBoolean()
                        && !canTeleport.getAsBoolean();
                    Set<String> activeComponents = getBedrockComponentIds();
                    boolean usesFlightNavigation = activeComponents.contains("minecraft:can_fly")
                        || activeComponents.contains("minecraft:navigation.fly");
                    if (explicitlyDisablesTeleport
                        && startDistance != null && stopDistance != null
                        && configuredSpeed != null
                        && startDistance > stopDistance && stopDistance >= 0.0D
                        && startDistance <= 512.0D
                        && configuredSpeed > 0.0D && configuredSpeed <= 16.0D
                        && (usesFlightNavigation
                            ? this.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation
                            : this.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation)) {
                        addBedrockGoal(priority, new BedrockFollowOwnerGoal(
                            this, startDistance, stopDistance, configuredSpeed), false);
                    }
                }
                case "minecraft:behavior.tempt" -> {
                    JsonElement itemValues = options.get("items");
                    if (itemValues == null || !itemValues.isJsonArray() || itemValues.getAsJsonArray().isEmpty()) {
                        continue;
                    }
                    List<net.minecraft.world.item.Item> items = new java.util.ArrayList<>();
                    boolean valid = true;
                    for (JsonElement itemValue : itemValues.getAsJsonArray()) {
                        if (!itemValue.isJsonPrimitive() || !itemValue.getAsJsonPrimitive().isString()) {
                            valid = false;
                            break;
                        }
                        String id = itemValue.getAsString();
                        if (id.startsWith("cc:")) id = "corecraft:" + id.substring(3);
                        else if (!id.contains(":")) id = "minecraft:" + id;
                        ResourceLocation itemId = ResourceLocation.tryParse(id);
                        if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) {
                            valid = false;
                            break;
                        }
                        items.add(BuiltInRegistries.ITEM.get(itemId));
                    }
                    double speed = readGoalNumber(options, "speed_multiplier", 1.0D);
                    if (valid && !items.isEmpty() && speed > 0.0D && speed <= 16.0D) {
                        boolean canScare = true;
                        JsonElement canScareElement = options.get("can_get_scared");
                        if (canScareElement != null) {
                            if (!canScareElement.isJsonPrimitive()
                                || !canScareElement.getAsJsonPrimitive().isBoolean()) {
                                valid = false;
                            } else {
                                canScare = canScareElement.getAsBoolean();
                            }
                        }
                        if (valid) {
                            addBedrockGoal(priority, new net.minecraft.world.entity.ai.goal.TemptGoal(
                                this, speed,
                                net.minecraft.world.item.crafting.Ingredient.of(items.toArray(new net.minecraft.world.item.Item[0])),
                                canScare), false);
                        }
                    }
                }
                default -> {
                    // Behavior is preserved in source data but not guessed here.
                }
            }
        }
    }

    private double getBedrockTargetTypesMaxDistance(JsonElement entityTypes) {
        double maxDistance = 0.0D;
        double followRange = Math.max(1.0D, this.getAttributeValue(Attributes.FOLLOW_RANGE));
        Iterable<JsonElement> definitions = entityTypes.isJsonArray()
            ? entityTypes.getAsJsonArray()
            : entityTypes.isJsonObject() ? List.of(entityTypes) : List.of();
        for (JsonElement definition : definitions) {
            if (!definition.isJsonObject()) continue;
            JsonElement value = definition.getAsJsonObject().get("max_dist");
            double distance = followRange;
            if (value != null) {
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) continue;
                distance = value.getAsDouble();
            }
            if (Double.isFinite(distance) && distance > 0.0D && distance <= 512.0D) {
                maxDistance = Math.max(maxDistance, distance);
            }
        }
        return maxDistance;
    }

    private boolean matchesBedrockTargetTypes(net.minecraft.world.entity.LivingEntity target,
                                               JsonElement entityTypes) {
        Iterable<JsonElement> definitions = entityTypes.isJsonArray()
            ? entityTypes.getAsJsonArray()
            : entityTypes.isJsonObject() ? List.of(entityTypes) : List.of();
        for (JsonElement definition : definitions) {
            if (!definition.isJsonObject()) continue;
            JsonObject type = definition.getAsJsonObject();
            JsonElement maxDistanceValue = type.get("max_dist");
            double maxDistance = Math.max(1.0D, this.getAttributeValue(Attributes.FOLLOW_RANGE));
            if (maxDistanceValue != null) {
                if (!maxDistanceValue.isJsonPrimitive()
                    || !maxDistanceValue.getAsJsonPrimitive().isNumber()) continue;
                maxDistance = maxDistanceValue.getAsDouble();
            }
            if (!Double.isFinite(maxDistance) || maxDistance <= 0.0D || maxDistance > 512.0D
                || this.distanceToSqr(target) > maxDistance * maxDistance) continue;

            JsonElement filters = type.get("filters");
            if (filters == null) return true;
            BedrockEntityEventRuntime.FilterResult result =
                BedrockEntityEventRuntime.evaluateFilters(this, target, filters);
            if (result.supported() && result.matches()) return true;
        }
        return false;
    }

    private static List<BedrockMoveToBlockGoal.TargetBlock> readBedrockMoveToBlockTargets(
            JsonElement value) {
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().isEmpty()) return List.of();
        List<BedrockMoveToBlockGoal.TargetBlock> targets = new java.util.ArrayList<>();
        for (JsonElement entry : value.getAsJsonArray()) {
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) return List.of();
            String name = entry.getAsString();
            if ("minecraft:leaves".equals(name) || "#minecraft:leaves".equals(name)) {
                targets.add(new BedrockMoveToBlockGoal.TargetBlock(null, true));
                continue;
            }
            if (name.startsWith("cc:")) name = "corecraft:" + name.substring(3);
            else if (!name.contains(":")) name = "minecraft:" + name;
            ResourceLocation id = ResourceLocation.tryParse(name);
            if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return List.of();
            targets.add(new BedrockMoveToBlockGoal.TargetBlock(id, false));
        }
        return List.copyOf(targets);
    }


    private static double[] readBedrockMoveToBlockOffset(JsonElement value) {
        if (value == null) return new double[] {0.0D, 0.0D, 0.0D};
        if (!value.isJsonArray() || value.getAsJsonArray().size() != 3) return null;
        double[] offset = new double[3];
        for (int i = 0; i < 3; i++) {
            Double component = readFiniteNumber(value.getAsJsonArray().get(i));
            if (component == null || Math.abs(component) > 64.0D) return null;
            offset[i] = component;
        }
        return offset;
    }


    private static String readBedrockMoveToBlockEvent(JsonElement value) {
        if (value == null) return "";
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            String event = value.getAsString();
            return event.isBlank() ? null : event;
        }
        if (!value.isJsonObject()) return null;
        JsonObject object = value.getAsJsonObject();
        JsonElement eventValue = object.get("event");
        if (eventValue == null || !eventValue.isJsonPrimitive()
            || !eventValue.getAsJsonPrimitive().isString()) return null;
        JsonElement targetValue = object.get("target");
        if (targetValue != null
            && (!targetValue.isJsonPrimitive() || !targetValue.getAsJsonPrimitive().isString()
                || !"self".equals(targetValue.getAsString()))) return null;
        for (String key : object.keySet()) {
            if (!"event".equals(key) && !"target".equals(key)) return null;
        }
        String event = eventValue.getAsString();
        return event.isBlank() ? null : event;
    }

    private static java.util.EnumSet<Goal.Flag> readBedrockGoHomeControlFlags(JsonElement value) {
        java.util.EnumSet<Goal.Flag> flags = java.util.EnumSet.noneOf(Goal.Flag.class);
        if (value == null || value.isJsonNull()) return flags;
        if (!value.isJsonArray()) return null;
        flags.clear();
        for (JsonElement entry : value.getAsJsonArray()) {
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) return null;
            switch (entry.getAsString()) {
                case "move" -> flags.add(Goal.Flag.MOVE);
                case "look" -> flags.add(Goal.Flag.LOOK);
                case "jump" -> flags.add(Goal.Flag.JUMP);
                default -> { return null; }
            }
        }
        return flags;
    }

    private static java.util.List<String> readBedrockGoHomeEvents(JsonElement value) {
        if (value == null || value.isJsonNull()) return java.util.List.of();
        if (value.isJsonArray()) {
            java.util.ArrayList<String> events = new java.util.ArrayList<>();
            for (JsonElement entry : value.getAsJsonArray()) {
                String event = readBedrockMoveToBlockEvent(entry);
                if (event == null || event.isBlank()) return null;
                events.add(event);
            }
            return java.util.List.copyOf(events);
        }
        String event = readBedrockMoveToBlockEvent(value);
        if (event == null) return null;
        return event.isBlank() ? java.util.List.of() : java.util.List.of(event);
    }

    private static int readBedrockGoalInteger(JsonElement value, int fallback, int min, int max) {
        if (value == null) return fallback;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return -1;
        double number = value.getAsDouble();
        if (!Double.isFinite(number) || number != Math.rint(number)
            || number < min || number > max) return -1;
        return (int) number;
    }

    private static Boolean readBedrockGoalBoolean(JsonElement value, boolean fallback) {
        if (value == null) return fallback;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) return null;
        return value.getAsBoolean();
    }

    private void addBedrockGoal(int priority, net.minecraft.world.entity.ai.goal.Goal goal,
                                boolean targetGoal) {
        if (targetGoal) {
            this.targetSelector.addGoal(priority, goal);
            this.bedrockTargetGoals.add(goal);
        } else {
            this.goalSelector.addGoal(priority, goal);
            this.bedrockGoals.add(goal);
        }
        this.bedrockGoalTypes.add(goal.getClass());
    }

    private static Integer readBedrockGoalPriority(JsonElement value, int fallback) {
        if (value == null) return fallback;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return null;
        double number = value.getAsDouble();
        if (!Double.isFinite(number) || number != Math.rint(number) || number < 0.0D || number > 100.0D) {
            return null;
        }
        return (int) number;
    }

    private static double readGoalNumber(JsonObject options, String key, double fallback) {
        Double value = readFiniteNumber(options.get(key));
        return value == null ? fallback : value;
    }

    final boolean hasBedrockGoal(Class<?> goalClass) {
        if (this.bedrockGoalsDirty && !this.bedrockAiTicking) rebuildBedrockGoals();
        return this.bedrockGoalTypes.stream().anyMatch(goalClass::isAssignableFrom);
    }

    final String getBedrockMoveToBlockDebugState() {
        for (net.minecraft.world.entity.ai.goal.Goal goal : this.bedrockGoals) {
            if (goal instanceof BedrockMoveToBlockGoal moveToBlock) {
                return moveToBlock.debugState();
            }
        }
        return "goal-not-registered";
    }



    final double getBedrockGoHomeReachedDistanceSqr() {
        return this.bedrockGoHomeReachedDistanceSqr;
    }

    final String getBedrockGoHomeDebugState() {
        if (this.bedrockGoalsDirty && !this.bedrockAiTicking) rebuildBedrockGoals();
        for (net.minecraft.world.entity.ai.goal.Goal goal : this.bedrockGoals) {
            if (goal instanceof BedrockGoHomeGoal goHome) return goHome.debugState();
        }
        return "go-home-goal-not-registered";
    }

    final String getBedrockMoveIndoorsDebugState() {
        for (net.minecraft.world.entity.ai.goal.Goal goal : this.bedrockGoals) {
            if (goal instanceof BedrockMoveIndoorsGoal moveIndoors) {
                return moveIndoors.getDebugState();
            }
        }
        return "move-indoors-goal-not-registered";
    }

    final net.minecraft.core.BlockPos getBedrockMoveIndoorsFirstRejectedCandidate() {
        for (net.minecraft.world.entity.ai.goal.Goal goal : this.bedrockGoals) {
            if (goal instanceof BedrockMoveIndoorsGoal moveIndoors) {
                return moveIndoors.getFirstRejectedCandidate();
            }
        }
        return null;
    }

    final net.minecraft.core.BlockPos getBedrockMoveIndoorsLastSelectedDestination() {
        for (net.minecraft.world.entity.ai.goal.Goal goal : this.bedrockGoals) {
            if (goal instanceof BedrockMoveIndoorsGoal moveIndoors) {
                return moveIndoors.getLastSelectedDestination();
            }
        }
        return null;
    }

    final String getBedrockFollowOwnerDebugState() {
        for (net.minecraft.world.entity.ai.goal.Goal goal : this.bedrockGoals) {
            if (goal instanceof BedrockFollowOwnerGoal followOwner) return followOwner.debugState();
        }
        return "follow-owner-goal-not-registered";
    }

    final String getBedrockPickupDebugState() {
        for (net.minecraft.world.entity.ai.goal.Goal goal : this.bedrockGoals) {
            if (goal instanceof BedrockPickupItemsGoal pickupItems) {
                return pickupItems.debugState() + ", selector=" + getBedrockGoalSelectorDebugState();
            }
        }
        return "pickup-items-goal-not-registered, selector=" + getBedrockGoalSelectorDebugState();
    }

    /**
     * Reports the live server goal selector state for reproducible GameTest diagnostics.
     * This is read only and deliberately does not change selector scheduling.
     */
    final String getBedrockGoalSelectorDebugState() {
        StringBuilder state = new StringBuilder();
        for (net.minecraft.world.entity.ai.goal.WrappedGoal wrapped : this.goalSelector.getAvailableGoals()) {
            if (state.length() > 0) state.append("; ");
            state.append(wrapped.getPriority())
                .append(':')
                .append(wrapped.getGoal().getClass().getSimpleName())
                .append("=")
                .append(wrapped.isRunning());
        }
        return "alive=" + this.isAlive()
            + ", noAi=" + this.isNoAi()
            + ", tickCount=" + this.tickCount
            + ", available=[" + state + "]";
    }



    final String getBedrockRandomFlyDebugState() {
        if (this.bedrockGoalsDirty && !this.bedrockAiTicking) rebuildBedrockGoals();
        for (net.minecraft.world.entity.ai.goal.Goal goal : this.bedrockGoals) {
            if (goal instanceof BedrockRandomFlyGoal randomFly) return randomFly.debugState();
        }
        return "random-fly-goal-not-registered";
    }
    @Override
    public SimpleContainer getInventory() {
        return this.bedrockInventory;
    }

    private int resolveBedrockInventorySize() {
        String entityId = getBedrockEntityId();
        int size = readBedrockInventorySize(
            BedrockEntityEventRegistry.getRootComponent(entityId, "minecraft:inventory"));
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (group != null && group.isJsonObject()) {
                size = Math.max(size,
                    readBedrockInventorySize(group.getAsJsonObject().get("minecraft:inventory")));
            }
        }
        return size;
    }

    private static int readBedrockInventorySize(JsonElement component) {
        if (component == null || !component.isJsonObject()) return 0;
        JsonObject options = component.getAsJsonObject();
        JsonElement containerType = options.get("container_type");
        // Horse containers and nonzero strength-scaled slots require a horse inventory
        // adapter; do not silently expose them as a fixed private SimpleContainer.
        if (containerType != null && (!containerType.isJsonPrimitive()
            || !containerType.getAsJsonPrimitive().isString()
            || !"container".equals(containerType.getAsString()))) return 0;
        JsonElement strengthSlots = options.get("additional_slots_per_strength");
        if (strengthSlots != null) {
            if (!strengthSlots.isJsonPrimitive()
                || !strengthSlots.getAsJsonPrimitive().isNumber()) return 0;
            double additionalSlots = strengthSlots.getAsDouble();
            if (!Double.isFinite(additionalSlots) || additionalSlots != 0.0D) return 0;
        }
        return readBedrockGoalInteger(options.get("inventory_size"), 0, 0, 54);
    }

    /** Resizing never discards occupied slots when a component group is removed. */
    private void refreshBedrockInventoryCapacity() {
        int requestedSize = resolveBedrockInventorySize();
        int retainedSize = requestedSize;
        for (int slot = requestedSize; slot < this.bedrockInventory.getContainerSize(); slot++) {
            if (!this.bedrockInventory.getItem(slot).isEmpty()) retainedSize = slot + 1;
        }
        if (retainedSize == this.bedrockInventory.getContainerSize()) return;

        SimpleContainer replacement = new SimpleContainer(retainedSize);
        for (int slot = 0; slot < Math.min(this.bedrockInventory.getContainerSize(), retainedSize); slot++) {
            ItemStack stack = this.bedrockInventory.getItem(slot);
            if (!stack.isEmpty()) replacement.setItem(slot, stack.copy());
        }
        this.bedrockInventory = replacement;
    }

    /**
     * Bedrock's can_pickup_any_item overrides the vanilla mob-specific hold-item
     * predicate only while the source equipment-pickup route is active. Inventory-only
     * pickup remains isolated in the private container and vanilla global pickup stays off.
     */
    @Override
    public boolean canHoldItem(ItemStack stack) {
        JsonObject options = getEffectiveBedrockPickupOptions();
        if (options != null
            && Boolean.TRUE.equals(readBedrockGoalBoolean(
                options.get("can_pickup_to_hand_or_equipment"), true))
            && Boolean.TRUE.equals(readBedrockGoalBoolean(
                options.get("can_pickup_any_item"), false))) {
            return true;
        }
        return super.canHoldItem(stack);
    }

    private JsonObject getEffectiveBedrockShareables() {
        String entityId = getBedrockEntityId();
        JsonElement root = BedrockEntityEventRegistry.getRootComponent(entityId, "minecraft:shareables");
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

    /**
     * Returns the source-authorized number that can enter the private inventory.
     * Inventory-only pickup requires an exact shareables item with stored_in_inventory.
     * Tag expressions and craft_into entries are deferred instead of guessed.
     */
    private int getBedrockInventoryPickupLimit(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        JsonObject shareables = getEffectiveBedrockShareables();
        if (shareables == null || !shareables.has("items")
            || !shareables.get("items").isJsonArray()) return 0;

        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        for (JsonElement entry : shareables.getAsJsonArray("items")) {
            if (!entry.isJsonObject()) continue;
            JsonObject definition = entry.getAsJsonObject();
            if (definition.has("tags") || definition.has("craft_into")) continue;
            JsonElement name = definition.get("item");
            if (name == null || !name.isJsonPrimitive()
                || !name.getAsJsonPrimitive().isString()) continue;
            String identifier = name.getAsString();
            if (!identifier.contains(":")) identifier = "minecraft:" + identifier;
            ResourceLocation allowedId = ResourceLocation.tryParse(identifier);
            if (!itemId.equals(allowedId)) continue;

            Boolean stored = readBedrockGoalBoolean(definition.get("stored_in_inventory"), false);
            if (!Boolean.TRUE.equals(stored)) return 0;

            int maxAmount = readBedrockGoalInteger(definition.get("max_amount"), -1, -1, 4096);
            int wantAmount = readBedrockGoalInteger(definition.get("want_amount"), -1, -1, 4096);
            int amountLimit = maxAmount >= 0 ? maxAmount : wantAmount;
            int currentAmount = 0;
            for (int slot = 0; slot < this.bedrockInventory.getContainerSize(); slot++) {
                ItemStack existing = this.bedrockInventory.getItem(slot);
                if (!existing.isEmpty() && existing.is(stack.getItem())) currentAmount += existing.getCount();
            }
            int remaining = amountLimit < 0 ? stack.getCount() : Math.max(0, amountLimit - currentAmount);
            int pickupLimit = readBedrockGoalInteger(definition.get("pickup_limit"), 4096, 0, 4096);
            return Math.max(0, Math.min(stack.getCount(), Math.min(remaining, pickupLimit)));
        }
        return 0;
    }

    final boolean isBedrockPickupToEquipmentEnabled() {
        JsonObject options = getEffectiveBedrockPickupOptions();
        return options != null && Boolean.TRUE.equals(
            readBedrockGoalBoolean(options.get("can_pickup_to_hand_or_equipment"), true));
    }

    private JsonObject getEffectiveBedrockPickupOptions() {
        String entityId = getBedrockEntityId();
        JsonElement root = BedrockEntityEventRegistry.getRootComponent(
            entityId, "minecraft:behavior.pickup_items");
        JsonObject effective = root != null && root.isJsonObject()
            ? root.getAsJsonObject().deepCopy() : null;
        for (String groupId : this.bedrockComponentGroups) {
            JsonElement group = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (group == null || !group.isJsonObject()) continue;
            JsonElement pickup = group.getAsJsonObject().get("minecraft:behavior.pickup_items");
            if (pickup != null && pickup.isJsonObject()) effective = pickup.getAsJsonObject().deepCopy();
        }
        return effective;
    }

    private static Double readBedrockFiniteNumber(JsonElement value) {
        if (value == null || !value.isJsonPrimitive()
            || !value.getAsJsonPrimitive().isNumber()) return null;
        double number = value.getAsDouble();
        return Double.isFinite(number) ? number : null;
    }

    private static boolean supportsBedrockPickupItems(JsonObject options) {
        Boolean chance = readBedrockGoalBoolean(options.get("pickup_based_on_chance"), false);
        if (chance == null || chance) return false;
        Double cooldown = readBedrockFiniteNumber(options.get("cooldown_after_being_attacked"));
        if (options.has("cooldown_after_being_attacked") && (cooldown == null || cooldown != 0.0D)) {
            return false;
        }
        Boolean anyItem = readBedrockGoalBoolean(options.get("can_pickup_any_item"), false);
        Boolean equipment = readBedrockGoalBoolean(
            options.get("can_pickup_to_hand_or_equipment"), true);
        if (anyItem == null || equipment == null) return false;

        JsonElement excluded = options.get("excluded_items");
        if (excluded != null) {
            if (!excluded.isJsonArray()) return false;
            for (JsonElement entry : excluded.getAsJsonArray()) {
                if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) continue;
                if (!entry.isJsonObject() || !entry.getAsJsonObject().has("name")
                    || entry.getAsJsonObject().has("tags")) return false;
                JsonElement name = entry.getAsJsonObject().get("name");
                if (!name.isJsonPrimitive() || !name.getAsJsonPrimitive().isString()) return false;
            }
        }

        int maxDistance = readBedrockGoalInteger(options.get("max_dist"), 1, 1, 32);
        int searchHeight = readBedrockGoalInteger(options.get("search_height"), 1, 0, 32);
        double radius = readGoalNumber(options, "goal_radius", 0.5D);
        double speed = readGoalNumber(options, "speed_multiplier", 1.0D);
        return maxDistance > 0 && searchHeight >= 0
            && Double.isFinite(radius) && radius > 0.0D && radius <= 16.0D
            && Double.isFinite(speed) && speed > 0.0D && speed <= 16.0D;
    }

    private boolean isBedrockPickupItemEligible(ItemEntity itemEntity, JsonObject options) {
        if (itemEntity == null || !itemEntity.isAlive() || itemEntity.hasPickUpDelay()) return false;
        ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty()) return false;

        JsonElement excluded = options.get("excluded_items");
        if (excluded != null && excluded.isJsonArray()) {
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            for (JsonElement entry : excluded.getAsJsonArray()) {
                String name = null;
                if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) {
                    name = entry.getAsString();
                } else if (entry.isJsonObject() && entry.getAsJsonObject().has("name")) {
                    name = entry.getAsJsonObject().get("name").getAsString();
                }
                if (name != null) {
                    if (!name.contains(":")) name = "minecraft:" + name;
                    ResourceLocation excludedId = ResourceLocation.tryParse(name);
                    if (itemId.equals(excludedId)) return false;
                }
            }
        }

        boolean anyItem = Boolean.TRUE.equals(
            readBedrockGoalBoolean(options.get("can_pickup_any_item"), false));
        boolean equipment = Boolean.TRUE.equals(
            readBedrockGoalBoolean(options.get("can_pickup_to_hand_or_equipment"), true));
        if (equipment) {
            return (anyItem && this.canHoldItem(stack))
                || (!anyItem && this.canHoldItem(stack)
                    && this.getBedrockInventoryPickupLimit(stack) > 0);
        }
        return anyItem || this.getBedrockInventoryPickupLimit(stack) > 0;
    }

    private boolean pickUpBedrockItem(ItemEntity itemEntity, JsonObject options) {
        if (!isBedrockPickupItemEligible(itemEntity, options)) return false;
        boolean equipment = Boolean.TRUE.equals(
            readBedrockGoalBoolean(options.get("can_pickup_to_hand_or_equipment"), true));
        if (equipment) {
            ItemStack source = itemEntity.getItem();
            ItemStack offered = source.copy();
            net.minecraft.world.entity.EquipmentSlot slot = this.getEquipmentSlotForItem(offered);
            ItemStack current = this.getItemBySlot(slot);
            if (!this.canHoldItem(offered) || !this.canReplaceCurrentItem(offered, current)) {
                return false;
            }

            // The Bedrock pickup goal is deliberately independent of vanilla
            // canPickUpLoot. equipItemIfPossible gates on that vanilla flag, so
            // perform the same slot/replacement operation here after the Bedrock
            // eligibility checks have already authorized this item.
            ItemStack displaced = current.copy();
            this.setItemSlot(slot, offered.copy());
            if (!displaced.isEmpty()) this.spawnAtLocation(displaced);

            int pickedUp = Math.min(source.getCount(), offered.getCount());
            if (pickedUp <= 0) return false;
            this.onItemPickup(itemEntity);
            this.take(itemEntity, pickedUp);
            source.shrink(pickedUp);
            if (source.isEmpty()) itemEntity.discard();
            return true;
        }

        ItemStack source = itemEntity.getItem();
        boolean anyItem = Boolean.TRUE.equals(
            readBedrockGoalBoolean(options.get("can_pickup_any_item"), false));
        int permitted = anyItem ? source.getCount() : getBedrockInventoryPickupLimit(source);
        if (permitted <= 0) return false;
        ItemStack offered = source.copyWithCount(permitted);
        ItemStack remainder = this.bedrockInventory.addItem(offered);
        int pickedUp = offered.getCount() - remainder.getCount();
        if (pickedUp <= 0) return false;

        this.onItemPickup(itemEntity);
        this.take(itemEntity, pickedUp);
        source.shrink(pickedUp);
        if (source.isEmpty()) itemEntity.discard();
        return true;
    }

    /**
     * Ground/flying navigation adapter for the source Bedrock follow_owner behavior.
     * Teleporting is intentionally not implemented: this adapter only accepts
     * source definitions that explicitly disable it.
     */
    /**
     * Source-backed wandering for Bedrock random_fly. Destinations are generated by
     * vanilla pathfinding, then checked against the source safety/tree-landing options.
     */
    static final class BedrockRandomFlyGoal extends Goal {
        private final CoreCraftEntity mob;
        private final int xzDistance;
        private final int yDistance;
        private final double yOffset;
        private final boolean avoidDamageBlocks;
        private final boolean canLandOnTrees;
        private Vec3 destination;
        /** Reachability-checked path retained from canUse() and consumed by start(). */
        private net.minecraft.world.level.pathfinder.Path destinationPath;
        private int cooldown;
        private int flightTicks;
        private boolean started;
        private int canUseCalls;
        private int candidateAttempts;
        private int nullCandidates;
        private int unsafeCandidates;
        private int unreachableCandidates;
        private int acceptedCandidates;
        private int tickCalls;
        private int lastPathNodeCount;
        private boolean lastStartSucceeded;
        private String lastRejectReason = "not-attempted";
        private Vec3 lastCandidate;
        private Vec3 lastAcceptedDestination;

        BedrockRandomFlyGoal(CoreCraftEntity mob, int xzDistance, int yDistance,
                             double yOffset, boolean avoidDamageBlocks, boolean canLandOnTrees) {
            this.mob = mob;
            this.xzDistance = xzDistance;
            this.yDistance = yDistance;
            this.yOffset = yOffset;
            this.avoidDamageBlocks = avoidDamageBlocks;
            this.canLandOnTrees = canLandOnTrees;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            this.canUseCalls++;
            if (!(this.mob.getNavigation()
                    instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation)) {
                this.lastRejectReason = "navigation-not-flying";
                return false;
            }
            if (this.mob.isPassenger() || this.mob.isLeashed()) {
                this.lastRejectReason = "passenger-or-leashed";
                return false;
            }
            if (this.cooldown > 0) {
                this.cooldown--;
                this.lastRejectReason = "cooldown";
                return false;
            }

            /*
             * DefaultRandomPos uses the mob's walk-target scoring to choose a vector.
             * That scoring can reject every candidate for flying entities even when
             * the flying navigator can path through the surrounding air. Sample bounded
             * positions directly, then let the active FlyingPathNavigation be the
             * authority on reachability.
             */
            this.destination = null;
            this.destinationPath = null;
            this.lastRejectReason = "no-valid-destination";
            net.minecraft.world.entity.ai.navigation.PathNavigation navigation =
                this.mob.getNavigation();
            net.minecraft.util.RandomSource random = this.mob.getRandom();
            net.minecraft.core.BlockPos origin = this.mob.blockPosition();

            for (int attempt = 0; attempt < 24; attempt++) {
                this.candidateAttempts++;
                int dx = random.nextInt(this.xzDistance * 2 + 1) - this.xzDistance;
                int dz = random.nextInt(this.xzDistance * 2 + 1) - this.xzDistance;
                int dy = random.nextInt(this.yDistance * 2 + 1) - this.yDistance;
                if (dx == 0 && dy == 0 && dz == 0) continue;

                net.minecraft.core.BlockPos targetBlock = origin.offset(dx, dy, dz);
                Vec3 candidate = new Vec3(
                    targetBlock.getX() + 0.5D,
                    targetBlock.getY() + this.yOffset,
                    targetBlock.getZ() + 0.5D
                );
                this.lastCandidate = candidate;

                if (this.canLandOnTrees) {
                    Vec3 treeLanding = findNearbyTreeLanding(candidate);
                    if (treeLanding != null) candidate = treeLanding;
                }
                if (!isSafeDestination(candidate)) {
                    this.unsafeCandidates++;
                    continue;
                }
                if (this.mob.distanceToSqr(candidate) < 4.0D) continue;

                net.minecraft.world.level.pathfinder.Path candidatePath =
                    navigation.createPath(
                        net.minecraft.core.BlockPos.containing(candidate), 0);
                if (candidatePath == null || !candidatePath.canReach()) {
                    this.unreachableCandidates++;
                    continue;
                }

                this.destination = candidate;
                this.lastAcceptedDestination = candidate;
                this.destinationPath = candidatePath;
                this.lastPathNodeCount = candidatePath.getNodeCount();
                this.acceptedCandidates++;
                this.lastRejectReason = "destination-accepted";
                return true;
            }

            this.cooldown = 10;
            return false;
        }

        private Vec3 findNearbyTreeLanding(Vec3 around) {
            net.minecraft.core.BlockPos center = net.minecraft.core.BlockPos.containing(around);
            double closest = Double.MAX_VALUE;
            Vec3 best = null;
            for (int dx = -3; dx <= 3; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        net.minecraft.core.BlockPos leaves = center.offset(dx, dy, dz);
                        if (!this.mob.level().hasChunkAt(leaves)
                            || !this.mob.level().getBlockState(leaves).is(net.minecraft.tags.BlockTags.LEAVES)) {
                            continue;
                        }
                        net.minecraft.core.BlockPos landing = leaves.above();
                        if (!this.mob.level().hasChunkAt(landing)
                            || !this.mob.level().getBlockState(landing).isAir()) continue;
                        Vec3 candidate = new Vec3(
                            leaves.getX() + 0.5D, leaves.getY() + 1.0D, leaves.getZ() + 0.5D);
                        double distance = candidate.distanceToSqr(around);
                        if (distance < closest && isSafeDestination(candidate)) {
                            closest = distance;
                            best = candidate;
                        }
                    }
                }
            }
            return best;
        }

        private boolean isSafeDestination(Vec3 candidate) {
            net.minecraft.core.BlockPos feet = net.minecraft.core.BlockPos.containing(
                candidate.x, candidate.y, candidate.z);
            net.minecraft.core.BlockPos head = feet.above();
            if (!this.mob.level().hasChunkAt(feet) || !this.mob.level().hasChunkAt(head)
                || !this.mob.level().getBlockState(feet).isAir()
                || !this.mob.level().getBlockState(head).isAir()
                || !this.mob.level().getFluidState(feet).isEmpty()
                || !this.mob.level().getFluidState(head).isEmpty()) {
                return false;
            }
            if (!this.avoidDamageBlocks) return true;
            return !isDamageBlock(feet) && !isDamageBlock(feet.below());
        }

        private boolean isDamageBlock(net.minecraft.core.BlockPos pos) {
            net.minecraft.world.level.block.state.BlockState state = this.mob.level().getBlockState(pos);
            return state.is(net.minecraft.tags.BlockTags.FIRE)
                || state.is(net.minecraft.tags.BlockTags.CAMPFIRES)
                || state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)
                || state.is(net.minecraft.world.level.block.Blocks.CACTUS)
                || state.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)
                || state.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)
                || state.is(net.minecraft.world.level.block.Blocks.WITHER_ROSE)
                || state.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW);
        }

        @Override
        public void start() {
            this.flightTicks = 0;
            this.started = this.destination != null && this.destinationPath != null
                && this.mob.getNavigation().moveTo(this.destinationPath, 1.0D);
            this.lastStartSucceeded = this.started;
            if (!this.started) this.lastRejectReason = "navigation-rejected-path";
            this.destinationPath = null;
        }

        @Override
        public boolean canContinueToUse() {
            return this.started && this.destination != null && this.flightTicks < 100
                && this.mob.getNavigation().isInProgress()
                && this.mob.distanceToSqr(this.destination) > 1.0D;
        }

        @Override
        public void tick() {
            this.flightTicks++;
            this.tickCalls++;
        }

        String debugState() {
            net.minecraft.world.level.pathfinder.Path path = this.mob.getNavigation().getPath();
            String pathEnd = path == null || path.getEndNode() == null
                ? "none" : path.getEndNode().toString();
            return "mob=" + this.mob.position()
                + ", destination=" + this.destination
                + ", lastAcceptedDestination=" + this.lastAcceptedDestination
                + ", lastCandidate=" + this.lastCandidate
                + ", destinationDistanceSqr=" + (this.lastAcceptedDestination == null ? -1.0D
                    : this.mob.distanceToSqr(this.lastAcceptedDestination))
                + ", navigationDone=" + this.mob.getNavigation().isDone()
                + ", navigationInProgress=" + this.mob.getNavigation().isInProgress()
                + ", pathEnd=" + pathEnd
                + ", pathNodes=" + this.lastPathNodeCount
                + ", started=" + this.started
                + ", lastStartSucceeded=" + this.lastStartSucceeded
                + ", canUseCalls=" + this.canUseCalls
                + ", candidateAttempts=" + this.candidateAttempts
                + ", nullCandidates=" + this.nullCandidates
                + ", unsafeCandidates=" + this.unsafeCandidates
                + ", unreachableCandidates=" + this.unreachableCandidates
                + ", acceptedCandidates=" + this.acceptedCandidates
                + ", tickCalls=" + this.tickCalls
                + ", flightTicks=" + this.flightTicks
                + ", cooldown=" + this.cooldown
                + ", lastRejectReason=" + this.lastRejectReason;
        }

        @Override
        public void stop() {
            this.mob.getNavigation().stop();
            this.destination = null;
            this.destinationPath = null;
            this.started = false;
            this.cooldown = 20 + this.mob.getRandom().nextInt(21);
        }
    }

    static final class BedrockMoveToBlockGoal extends Goal {
        private record TargetBlock(ResourceLocation id, boolean leavesTag) {
            boolean matches(net.minecraft.world.level.block.state.BlockState state) {
                if (this.leavesTag) return state.is(net.minecraft.tags.BlockTags.LEAVES);
                ResourceLocation actual = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                return this.id != null && this.id.equals(actual);
            }
        }

        private final CoreCraftEntity mob;
        private final List<TargetBlock> targets;
        private final JsonElement targetBlockFilters;
        private final int searchRange;
        private final int searchHeight;
        private final int tickInterval;
        private final double goalRadiusSqr;
        private final double speedMultiplier;
        private final double startChance;
        private final double offsetX;
        private final double offsetY;
        private final double offsetZ;
        private final boolean randomSelection;
        private final int stayDuration;
        private final String onReachEvent;
        private final String onStayCompletedEvent;
        private net.minecraft.core.BlockPos targetBlock;
        private Vec3 destination;
        /** Reachability-checked path retained from canUse() and consumed by start(). */
        private net.minecraft.world.level.pathfinder.Path destinationPath;
        private int scanCooldown;
        private int stayRemaining;
        private int travelTicks;
        private int goalTickCalls;
        private int targetChecks;
        private double lastTargetDistanceSqr = Double.NaN;
        private boolean lastNavigationDone;
        private boolean lastWithinGoalRadius;
        private boolean lastAtTarget;
        private boolean started;
        private boolean reached;
        private boolean completed;
        private int approachCandidatesChecked;
        private int reachableApproachCandidates;
        private int approachPathNullCount;
        private int approachPathUnreachableCount;
        private final List<String> approachPathDiagnostics = new java.util.ArrayList<>();
        private String lastPathFailureReason = "not-attempted";

        BedrockMoveToBlockGoal(CoreCraftEntity mob, List<TargetBlock> targets,
                               JsonElement targetBlockFilters,
                               int searchRange, int searchHeight, int tickInterval,
                               double goalRadius, double speedMultiplier, double startChance,
                               double offsetX, double offsetY, double offsetZ,
                               boolean randomSelection, int stayDuration,
                               String onReachEvent, String onStayCompletedEvent) {
            this.mob = mob;
            this.targets = List.copyOf(targets);
            this.targetBlockFilters = targetBlockFilters == null ? null : targetBlockFilters.deepCopy();
            this.searchRange = searchRange;
            this.searchHeight = searchHeight;
            this.tickInterval = tickInterval;
            this.goalRadiusSqr = goalRadius * goalRadius;
            this.speedMultiplier = speedMultiplier;
            this.startChance = startChance;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.offsetZ = offsetZ;
            this.randomSelection = randomSelection;
            this.stayDuration = stayDuration;
            this.onReachEvent = onReachEvent;
            this.onStayCompletedEvent = onStayCompletedEvent;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (this.mob.isPassenger() || this.mob.isLeashed()) return false;
            if (this.scanCooldown > 0) {
                this.scanCooldown--;
                return false;
            }
            this.scanCooldown = this.tickInterval;
            if (this.mob.getRandom().nextDouble() >= this.startChance) return false;
            return findTargetBlock();
        }

        private boolean findTargetBlock() {
            this.approachCandidatesChecked = 0;
            this.reachableApproachCandidates = 0;
            this.approachPathNullCount = 0;
            this.approachPathUnreachableCount = 0;
            this.approachPathDiagnostics.clear();
            this.lastPathFailureReason = "searching";
            this.targetBlock = null;
            this.destination = null;
            this.destinationPath = null;

            net.minecraft.core.BlockPos origin = this.mob.blockPosition();
            List<net.minecraft.core.BlockPos> candidates;
            if (this.randomSelection) {
                net.minecraft.core.BlockPos selected = findRandomTargetBlock(origin);
                candidates = selected == null ? List.of() : List.of(selected);
            } else {
                candidates = findNearestTargetBlocks(origin, 8);
            }
            if (candidates.isEmpty()) {
                this.lastPathFailureReason = "no-target-block";
                return false;
            }

            // A nearby matching block is not necessarily a reachable target. Try the
            // nearest distinct target clusters in order instead of abandoning the
            // behavior when the first tree/canopy is enclosed or otherwise obstructed.
            for (net.minecraft.core.BlockPos selected : candidates) {
                this.targetBlock = selected;
                this.destination = new Vec3(
                    selected.getX() + 0.5D + this.offsetX,
                    selected.getY() + 1.0D + this.offsetY,
                    selected.getZ() + 0.5D + this.offsetZ);
                this.destinationPath = this.mob.getNavigation().createPath(
                    net.minecraft.core.BlockPos.containing(this.destination), 0);
                if (this.destinationPath != null && this.destinationPath.canReach()) {
                    this.lastPathFailureReason = "direct-path";
                    return true;
                }
                this.lastPathFailureReason = this.destinationPath == null
                    ? "direct-path-null" : "direct-path-unreachable";

                // A target block is not necessarily a walkable destination. Route to
                // the nearest reachable approach cell, but keep arrival measured against
                // the original Bedrock target and its bounded completion radius.
                net.minecraft.core.BlockPos pathTarget =
                    net.minecraft.core.BlockPos.containing(this.destination);
                net.minecraft.world.level.pathfinder.Path bestPath = null;
                double bestDistance = Double.MAX_VALUE;
                for (int radius = 1; radius <= 2; radius++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -radius; dx <= radius; dx++) {
                            for (int dz = -radius; dz <= radius; dz++) {
                                if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                                net.minecraft.core.BlockPos approach = pathTarget.offset(dx, dy, dz);
                                double targetDistance = this.destination.distanceToSqr(
                                    approach.getX() + 0.5D, approach.getY(), approach.getZ() + 0.5D);
                                if (targetDistance > 5.0625D || !this.mob.level().hasChunkAt(approach)) continue;
                                this.approachCandidatesChecked++;
                                net.minecraft.world.level.pathfinder.Path path =
                                    this.mob.getNavigation().createPath(approach, 0);
                                if (path == null) {
                                    this.approachPathNullCount++;
                                } else if (!path.canReach()) {
                                    this.approachPathUnreachableCount++;
                                }
                                if (this.approachPathDiagnostics.size() < 10) {
                                    String pathState = path == null ? "null"
                                        : path.canReach() ? "reachable"
                                        : "partial(end=" + path.getEndNode() + ")";
                                    String at = String.valueOf(BuiltInRegistries.BLOCK.getKey(
                                        this.mob.level().getBlockState(approach).getBlock()));
                                    String below = String.valueOf(BuiltInRegistries.BLOCK.getKey(
                                        this.mob.level().getBlockState(approach.below()).getBlock()));
                                    String above = String.valueOf(BuiltInRegistries.BLOCK.getKey(
                                        this.mob.level().getBlockState(approach.above()).getBlock()));
                                    this.approachPathDiagnostics.add(approach + "{at=" + at
                                        + ",below=" + below + ",above=" + above + ",path=" + pathState + "}");
                                }
                                if (path == null || !path.canReach()) continue;
                                this.reachableApproachCandidates++;
                                double distance = this.mob.distanceToSqr(
                                    approach.getX() + 0.5D, approach.getY(), approach.getZ() + 0.5D);
                                if (distance < bestDistance) {
                                    bestDistance = distance;
                                    bestPath = path;
                                }
                            }
                        }
                    }
                    if (bestPath != null) break;
                }
                if (bestPath != null) {
                    this.destinationPath = bestPath;
                    this.lastPathFailureReason = "approach-path-found";
                    return true;
                }
            }

            this.destinationPath = null;
            this.lastPathFailureReason = "no-reachable-target";
            return false;
        }

        private List<net.minecraft.core.BlockPos> findNearestTargetBlocks(
            net.minecraft.core.BlockPos origin, int maxCandidates) {
            record ScoredTarget(net.minecraft.core.BlockPos position, double distanceSquared) {}
            java.util.ArrayList<ScoredTarget> nearest = new java.util.ArrayList<>();
            net.minecraft.core.BlockPos.MutableBlockPos cursor =
                new net.minecraft.core.BlockPos.MutableBlockPos();
            for (int radius = 0; radius <= this.searchRange; radius++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                        for (int dy = -this.searchHeight; dy <= this.searchHeight; dy++) {
                            cursor.setWithOffset(origin, dx, dy, dz);
                            if (!this.mob.level().hasChunkAt(cursor)
                                || !matchesTarget(this.mob.level().getBlockState(cursor))) continue;

                            double distance = this.mob.distanceToSqr(
                                cursor.getX() + 0.5D, cursor.getY() + 0.5D, cursor.getZ() + 0.5D);
                            int clusterIndex = -1;
                            for (int i = 0; i < nearest.size(); i++) {
                                ScoredTarget existing = nearest.get(i);
                                double clusterDx = cursor.getX() - existing.position().getX();
                                double clusterDz = cursor.getZ() - existing.position().getZ();
                                // Treat adjacent leaves as one canopy candidate so a
                                // 3x3 patch cannot consume every retry slot.
                                if (clusterDx * clusterDx + clusterDz * clusterDz < 16.0D) {
                                    clusterIndex = i;
                                    break;
                                }
                            }
                            ScoredTarget candidate = new ScoredTarget(cursor.immutable(), distance);
                            if (clusterIndex >= 0) {
                                if (distance < nearest.get(clusterIndex).distanceSquared()) {
                                    nearest.set(clusterIndex, candidate);
                                }
                            } else {
                                nearest.add(candidate);
                            }
                            nearest.sort(java.util.Comparator.comparingDouble(ScoredTarget::distanceSquared));
                            if (nearest.size() > maxCandidates) {
                                nearest.remove(nearest.size() - 1);
                            }
                        }
                    }
                }
                if (nearest.size() == maxCandidates) {
                    int nextRadius = radius + 1;
                    double minXDistance = Math.min(
                        Math.abs(origin.getX() + nextRadius + 0.5D - this.mob.getX()),
                        Math.abs(origin.getX() - nextRadius + 0.5D - this.mob.getX()));
                    double minZDistance = Math.min(
                        Math.abs(origin.getZ() + nextRadius + 0.5D - this.mob.getZ()),
                        Math.abs(origin.getZ() - nextRadius + 0.5D - this.mob.getZ()));
                    double nextRingLowerBound = Math.min(minXDistance, minZDistance);
                    double farthestCandidateDistance =
                        nearest.get(nearest.size() - 1).distanceSquared();
                    if (farthestCandidateDistance <= nextRingLowerBound * nextRingLowerBound) {
                        break;
                    }
                }
            }
            return nearest.stream().map(ScoredTarget::position).toList();
        }

        private net.minecraft.core.BlockPos findRandomTargetBlock(net.minecraft.core.BlockPos origin) {
            net.minecraft.core.BlockPos.MutableBlockPos cursor =
                new net.minecraft.core.BlockPos.MutableBlockPos();
            net.minecraft.core.BlockPos selected = null;
            int matchCount = 0;
            for (int dx = -this.searchRange; dx <= this.searchRange; dx++) {
                for (int dz = -this.searchRange; dz <= this.searchRange; dz++) {
                    for (int dy = -this.searchHeight; dy <= this.searchHeight; dy++) {
                        cursor.setWithOffset(origin, dx, dy, dz);
                        if (!this.mob.level().hasChunkAt(cursor)
                            || !matchesTarget(this.mob.level().getBlockState(cursor))) continue;
                        matchCount++;
                        if (this.mob.getRandom().nextInt(matchCount) == 0) {
                            selected = cursor.immutable();
                        }
                    }
                }
            }
            return selected;
        }

        private boolean matchesTarget(net.minecraft.world.level.block.state.BlockState state) {
            for (TargetBlock target : this.targets) {
                if (!target.matches(state)) continue;
                BedrockBlockFilterRuntime.Result filter =
                    BedrockBlockFilterRuntime.evaluate(state, this.targetBlockFilters);
                if (filter.supported() && filter.matches()) return true;
            }
            return false;
        }

        @Override
        public void start() {
            this.started = this.destination != null && this.destinationPath != null
                && this.mob.getNavigation().moveTo(this.destinationPath, this.speedMultiplier);
            this.destinationPath = null;
            this.travelTicks = 0;
            this.stayRemaining = this.stayDuration;
            this.reached = false;
            this.completed = false;
        }

        String debugState() {
            net.minecraft.world.level.pathfinder.Path path = this.mob.getNavigation().getPath();
            String pathEnd = path == null || path.getEndNode() == null
                ? "none" : path.getEndNode().toString();
            double distanceSqr = this.destination == null
                ? -1.0D : this.mob.distanceToSqr(this.destination);
            return "targetBlock=" + this.targetBlock
                + ", destination=" + this.destination
                + ", distanceSqr=" + distanceSqr
                + ", goalRadiusSqr=" + this.goalRadiusSqr
                + ", navigationDone=" + this.mob.getNavigation().isDone()
                + ", navigationPathEnd=" + pathEnd
                + ", reached=" + this.reached
                + ", stayRemaining=" + this.stayRemaining
                + ", travelTicks=" + this.travelTicks
                + ", goalTickCalls=" + this.goalTickCalls
                + ", targetChecks=" + this.targetChecks
                + ", approachCandidatesChecked=" + this.approachCandidatesChecked
                + ", reachableApproachCandidates=" + this.reachableApproachCandidates
                + ", approachPathNullCount=" + this.approachPathNullCount
                + ", approachPathUnreachableCount=" + this.approachPathUnreachableCount
                + ", approachPathSamples=" + String.join("|", this.approachPathDiagnostics)
                + ", onGround=" + this.mob.onGround()
                + ", mobDimensions=" + this.mob.getBbWidth() + "x" + this.mob.getBbHeight()
                + ", lastPathFailureReason=" + this.lastPathFailureReason
                + ", lastTargetDistanceSqr=" + this.lastTargetDistanceSqr
                + ", lastNavigationDone=" + this.lastNavigationDone
                + ", lastWithinGoalRadius=" + this.lastWithinGoalRadius
                + ", lastAtTarget=" + this.lastAtTarget;
        }

        private boolean isAtTarget() {
            this.targetChecks++;
            if (this.destination == null) {
                this.lastTargetDistanceSqr = Double.NaN;
                this.lastNavigationDone = this.mob.getNavigation().isDone();
                this.lastWithinGoalRadius = false;
                this.lastAtTarget = false;
                return false;
            }
            double distanceSqr = this.mob.distanceToSqr(this.destination);
            boolean navigationDone = this.mob.getNavigation().isDone();
            boolean withinGoalRadius = distanceSqr <= this.goalRadiusSqr;

            // Preserve the source radius while the path is active. A completed
            // Minecraft path can end at a nearby block node rather than the exact
            // fractional Bedrock target; this remains a bounded completion fallback.
            boolean completedPathFallback = navigationDone && distanceSqr <= 5.0625D;
            this.lastTargetDistanceSqr = distanceSqr;
            this.lastNavigationDone = navigationDone;
            this.lastWithinGoalRadius = withinGoalRadius;
            this.lastAtTarget = withinGoalRadius || completedPathFallback;
            return this.lastAtTarget;
        }

        @Override
        public boolean canContinueToUse() {
            if (!this.started || this.completed || this.destination == null) return false;
            if (this.isAtTarget()) return true;
            return this.travelTicks < 1200 && this.mob.getNavigation().isInProgress();
        }

        @Override
        public void tick() {
            this.goalTickCalls++;
            this.travelTicks++;
            if (!this.isAtTarget()) return;

            this.mob.getNavigation().stop();
            if (!this.reached) {
                this.reached = true;
                if (this.onReachEvent != null && !this.onReachEvent.isBlank()) {
                    this.mob.triggerBedrockEvent(this.onReachEvent);
                }
            }

            if (this.stayRemaining > 0) {
                this.stayRemaining--;
                return;
            }
            if (this.onStayCompletedEvent != null && !this.onStayCompletedEvent.isBlank()) {
                this.mob.triggerBedrockEvent(this.onStayCompletedEvent);
            }
            this.completed = true;
        }

        @Override
        public void stop() {
            this.mob.getNavigation().stop();
            this.targetBlock = null;
            this.destination = null;
            this.destinationPath = null;
            this.started = false;
            this.reached = false;
        }
    }

    /**
     * Java adaptation of Bedrock move_indoors. Bedrock leaves its search algorithm
     * implicit; this adapter looks only in already-loaded nearby space, selects a
     * covered, collision-free stand position with a complete path, and applies the
     * source speed/cooldown values. The bounded search is an implementation safety
     * limit, not a claimed Bedrock component option.
     */
    static final class BedrockMoveIndoorsGoal extends Goal {
        private static final int INDOOR_SEARCH_HORIZONTAL_RADIUS = 8;
        private static final int INDOOR_SEARCH_VERTICAL_RADIUS = 3;
        private static final int MAX_PATH_CANDIDATES = 64;
        private static final int MAX_TRAVEL_TICKS = 600;
        private final CoreCraftEntity mob;
        private final double speedMultiplier;
        private final int timeoutCooldownTicks;
        private net.minecraft.core.BlockPos destination;
        private net.minecraft.world.level.pathfinder.Path destinationPath;
        private net.minecraft.core.BlockPos lastSelectedDestination;
        private String lastSelectedPathEnd = "none";
        private String lastNavigationPathEnd = "none";
        private double lastPositionX;
        private double lastPositionY;
        private double lastPositionZ;
        private int cooldownTicks;
        private int travelTicks;
        private boolean completed;
        private boolean failed;
        private net.minecraft.core.BlockPos firstRejectedCandidate;
        private String lastFailureReason = "not-attempted";
        private final java.util.List<net.minecraft.core.BlockPos> indoorCandidates = new java.util.ArrayList<>();
        private net.minecraft.core.BlockPos candidateSearchOrigin;
        private int candidateIndex;
        private int attemptsForCandidate;
        private int pathAttempts;
        private int nullPaths;
        private int unreachablePaths;
        private int unsafePathEndpoints;
        private String firstRejectedPathEnd = "none";
        private boolean searchPrepared;
        private static final int MAX_ATTEMPTS_PER_CANDIDATE = 2;

        BedrockMoveIndoorsGoal(CoreCraftEntity mob, double speedMultiplier,
                              int timeoutCooldownTicks) {
            this.mob = mob;
            this.speedMultiplier = speedMultiplier;
            this.timeoutCooldownTicks = Math.max(0, timeoutCooldownTicks);
            // Reserve Java movement control so another pathing goal cannot overwrite this route.
            this.setFlags(java.util.EnumSet.of(Goal.Flag.MOVE));
        }

        private boolean isSafeIndoorPosition(net.minecraft.core.BlockPos position) {
            if (!this.mob.level().hasChunkAt(position)
                || !this.mob.level().hasChunkAt(position.below())
                || !this.mob.level().getFluidState(position).isEmpty()
                || this.mob.level().canSeeSky(position)) {
                return false;
            }

            net.minecraft.world.level.block.state.BlockState floor =
                this.mob.level().getBlockState(position.below());
            if (!floor.isFaceSturdy(this.mob.level(), position.below(),
                    net.minecraft.core.Direction.UP)) {
                return false;
            }

            double halfWidth = this.mob.getBbWidth() * 0.5D;
            net.minecraft.world.phys.AABB candidateBox = new net.minecraft.world.phys.AABB(
                position.getX() + 0.5D - halfWidth,
                position.getY(),
                position.getZ() + 0.5D - halfWidth,
                position.getX() + 0.5D + halfWidth,
                position.getY() + this.mob.getBbHeight(),
                position.getZ() + 0.5D + halfWidth
            );
            return this.mob.level().noCollision(this.mob, candidateBox);
        }

        private void prepareIndoorCandidates() {
            // Diagnostics describe this search attempt only. Do not let a failed
            // retry retain the endpoint from an earlier successful attempt.
            this.lastSelectedDestination = null;
            this.lastSelectedPathEnd = "none";
            this.lastNavigationPathEnd = "none";
            this.indoorCandidates.clear();
            this.candidateSearchOrigin = this.mob.blockPosition().immutable();
            this.candidateIndex = 0;
            this.attemptsForCandidate = 0;
            this.pathAttempts = 0;
            this.nullPaths = 0;
            this.unreachablePaths = 0;
            this.unsafePathEndpoints = 0;
            this.firstRejectedCandidate = null;
            this.firstRejectedPathEnd = "none";

            net.minecraft.core.BlockPos origin = this.candidateSearchOrigin;
            for (int dy = -INDOOR_SEARCH_VERTICAL_RADIUS; dy <= INDOOR_SEARCH_VERTICAL_RADIUS; dy++) {
                for (int dx = -INDOOR_SEARCH_HORIZONTAL_RADIUS; dx <= INDOOR_SEARCH_HORIZONTAL_RADIUS; dx++) {
                    for (int dz = -INDOOR_SEARCH_HORIZONTAL_RADIUS; dz <= INDOOR_SEARCH_HORIZONTAL_RADIUS; dz++) {
                        net.minecraft.core.BlockPos candidate = origin.offset(dx, dy, dz);
                        if (candidate.equals(origin) || !isSafeIndoorPosition(candidate)) continue;
                        this.indoorCandidates.add(candidate.immutable());
                    }
                }
            }
            this.indoorCandidates.sort(java.util.Comparator.comparingDouble(position ->
                this.mob.distanceToSqr(position.getX() + 0.5D, position.getY(), position.getZ() + 0.5D)
            ));
            if (this.indoorCandidates.size() > MAX_PATH_CANDIDATES) {
                this.indoorCandidates.subList(MAX_PATH_CANDIDATES, this.indoorCandidates.size()).clear();
            }
            this.searchPrepared = true;
        }

        private void clearIndoorSearch() {
            this.indoorCandidates.clear();
            this.candidateSearchOrigin = null;
            this.candidateIndex = 0;
            this.attemptsForCandidate = 0;
            this.searchPrepared = false;
        }

        private boolean finishIndoorSearchFailure() {
            this.destination = null;
            this.destinationPath = null;
            this.lastFailureReason = this.indoorCandidates.isEmpty()
                ? "no-loaded-covered-stand-position"
                : "no-reachable-covered-position(candidates=" + this.indoorCandidates.size()
                    + ",pathAttempts=" + this.pathAttempts
                    + ",nullPaths=" + this.nullPaths
                    + ",unreachablePaths=" + this.unreachablePaths
                    + ",unsafePathEndpoints=" + this.unsafePathEndpoints
                    + ",firstRejected=" + this.firstRejectedCandidate
                    + ",firstPathEnd=" + this.firstRejectedPathEnd + ")";
            clearIndoorSearch();
            this.cooldownTicks = this.timeoutCooldownTicks;
            return false;
        }

        /**
         * Requests at most one path per GoalSelector opportunity. A path query
         * may transiently return null while another movement goal is finishing
         * its navigation update; retry that candidate on a later selector tick
         * before discarding it. This keeps search bounded without rejecting a
         * destination solely because several path queries ran in one AI tick.
         */
        private boolean findIndoorDestination() {
            if (!this.searchPrepared) prepareIndoorCandidates();
            if (this.indoorCandidates.isEmpty()) return finishIndoorSearchFailure();
            if (this.candidateIndex >= this.indoorCandidates.size()) return finishIndoorSearchFailure();

            net.minecraft.core.BlockPos candidate = this.indoorCandidates.get(this.candidateIndex);
            this.pathAttempts++;
            net.minecraft.world.level.pathfinder.Path path =
                this.mob.getNavigation().createPath(candidate, 0);
            if (path == null) {
                this.nullPaths++;
                if (this.firstRejectedCandidate == null) {
                    this.firstRejectedCandidate = candidate.immutable();
                    this.firstRejectedPathEnd = "null-path";
                }
                this.attemptsForCandidate++;
            } else {
                net.minecraft.world.level.pathfinder.Node selectedEnd = path.getEndNode();
                net.minecraft.core.BlockPos pathEnd = selectedEnd == null ? null
                    : new net.minecraft.core.BlockPos(selectedEnd.x, selectedEnd.y, selectedEnd.z);
                // Path.canReach() only means the pathfinder found a reachable endpoint;
                // it does not guarantee that the endpoint is the requested covered block.
                // Never accept a path that terminates outdoors or in an unsafe stand cell.
                if (pathEnd == null || !isSafeIndoorPosition(pathEnd)
                    || pathEnd.distManhattan(candidate) > 2) {
                    this.unsafePathEndpoints++;
                    if (this.firstRejectedCandidate == null) {
                        this.firstRejectedCandidate = candidate.immutable();
                        this.firstRejectedPathEnd = pathEnd == null ? "missing-path-end"
                            : "unsafe-path-end:" + pathEnd;
                    }
                    this.attemptsForCandidate++;
                } else {
                    this.destination = pathEnd.immutable();
                    this.destinationPath = path;
                    this.lastSelectedDestination = pathEnd.immutable();
                    this.lastSelectedPathEnd = selectedEnd.toString();
                    this.lastFailureReason = "reachable-covered-path-endpoint";
                    clearIndoorSearch();
                    return true;
                }
            }

            if (this.attemptsForCandidate >= MAX_ATTEMPTS_PER_CANDIDATE) {
                this.candidateIndex++;
                this.attemptsForCandidate = 0;
            }
            if (this.candidateIndex >= this.indoorCandidates.size()) {
                return finishIndoorSearchFailure();
            }
            this.lastFailureReason = "searching-covered-position(candidate=" + candidate
                + ",attempt=" + this.attemptsForCandidate + ")";
            return false;
        }

        private boolean isAtIndoorDestination() {
            if (this.destination == null) return false;
            net.minecraft.core.BlockPos current = this.mob.blockPosition();
            return this.mob.distanceToSqr(
                this.destination.getX() + 0.5D,
                this.destination.getY(),
                this.destination.getZ() + 0.5D
            ) <= 2.25D && !this.mob.level().canSeeSky(current);
        }

        @Override
        public boolean canUse() {
            if (this.mob.isPassenger() || this.mob.isLeashed()
                || !this.mob.level().hasChunkAt(this.mob.blockPosition())
                || !this.mob.level().canSeeSky(this.mob.blockPosition())) {
                clearIndoorSearch();
                return false;
            }
            if (this.cooldownTicks > 0) {
                this.cooldownTicks--;
                return false;
            }
            if (!findIndoorDestination()) return false;
            return true;
        }

        @Override
        public void start() {
            this.completed = false;
            this.failed = false;
            this.travelTicks = 0;
            net.minecraft.world.level.pathfinder.Path path = this.destinationPath;
            this.destinationPath = null;
            this.lastPositionX = this.mob.getX();
            this.lastPositionY = this.mob.getY();
            this.lastPositionZ = this.mob.getZ();
            if (path == null || !this.mob.getNavigation().moveTo(path, this.speedMultiplier)) {
                this.failed = true;
                this.lastFailureReason = "navigation-rejected-path";
                this.cooldownTicks = this.timeoutCooldownTicks;
            } else {
                this.lastFailureReason = "navigating-to-covered-position";
            }
        }

        @Override
        public boolean canContinueToUse() {
            if (this.completed || this.failed) return false;
            if (isAtIndoorDestination()) {
                this.completed = true;
                this.mob.getNavigation().stop();
                this.lastFailureReason = "reached-covered-position";
                return false;
            }
            if (this.mob.getNavigation().isDone()) {
                this.failed = true;
                this.cooldownTicks = this.timeoutCooldownTicks;
                net.minecraft.world.level.pathfinder.Path stoppedPath = this.mob.getNavigation().getPath();
                net.minecraft.world.level.pathfinder.Node stoppedEnd =
                    stoppedPath == null ? null : stoppedPath.getEndNode();
                this.lastNavigationPathEnd = stoppedEnd == null ? "none" : stoppedEnd.toString();
                this.lastFailureReason = "navigation-ended-outdoors(destination="
                    + this.lastSelectedDestination + ",pathEnd=" + this.lastSelectedPathEnd
                    + ",navPathEnd=" + this.lastNavigationPathEnd + ",from="
                    + this.lastPositionX + "," + this.lastPositionY + "," + this.lastPositionZ
                    + ",to=" + this.mob.position() + ")";
                return false;
            }
            if (++this.travelTicks >= MAX_TRAVEL_TICKS) {
                this.failed = true;
                this.cooldownTicks = this.timeoutCooldownTicks;
                this.lastFailureReason = "travel-timeout";
                return false;
            }
            return true;
        }

        @Override
        public void tick() {
            if (isAtIndoorDestination()) {
                this.completed = true;
                this.mob.getNavigation().stop();
                this.lastFailureReason = "reached-covered-position";
            }
        }

        @Override
        public void stop() {
            this.mob.getNavigation().stop();
            if (!this.completed && !this.failed) {
                this.cooldownTicks = this.timeoutCooldownTicks;
                this.lastFailureReason = "goal-interrupted";
            }
            this.destination = null;
            this.destinationPath = null;
            clearIndoorSearch();
            this.travelTicks = 0;
        }

        net.minecraft.core.BlockPos getFirstRejectedCandidate() {
            return this.firstRejectedCandidate == null ? null : this.firstRejectedCandidate.immutable();
        }

        net.minecraft.core.BlockPos getLastSelectedDestination() {
            return this.lastSelectedDestination == null ? null : this.lastSelectedDestination.immutable();
        }

        String getDebugState() {
            return "destination=" + this.destination
                + ", cooldownTicks=" + this.cooldownTicks
                + ", travelTicks=" + this.travelTicks
                + ", completed=" + this.completed
                + ", failed=" + this.failed
                + ", lastFailureReason=" + this.lastFailureReason
                + ", navigation=" + this.mob.getNavigation().getClass().getSimpleName()
                + ", noAi=" + this.mob.isNoAi()
                + ", onGround=" + this.mob.onGround()
                + ", tickCount=" + this.mob.tickCount
                + ", lastDestination=" + this.lastSelectedDestination
                + ", lastPathEnd=" + this.lastSelectedPathEnd
                + ", lastNavPathEnd=" + this.lastNavigationPathEnd;
        }
    }

    /**
     * Java adaptation of Bedrock restrict_open_door. At night, a covered entity
     * standing beside a door temporarily disables door opening and passing so
     * competing movement goals cannot take it back outdoors.
     */
    static final class BedrockRestrictOpenDoorGoal extends Goal {
        private static final double DOOR_PROXIMITY_SQR = 6.25D;
        private final CoreCraftEntity mob;
        private net.minecraft.core.BlockPos doorPosition;
        private boolean previousCanOpenDoors;
        private boolean previousCanPassDoors;

        BedrockRestrictOpenDoorGoal(CoreCraftEntity mob) {
            this.mob = mob;
            this.setFlags(java.util.EnumSet.of(Goal.Flag.MOVE));
        }

        private boolean isNight() {
            long timeOfDay = Math.floorMod(this.mob.level().getDayTime(), 24000L);
            return timeOfDay >= 13000L && timeOfDay < 23000L;
        }

        private boolean isIndoors() {
            return this.mob.level().hasChunkAt(this.mob.blockPosition())
                && !this.mob.level().canSeeSky(this.mob.blockPosition());
        }

        private net.minecraft.core.BlockPos findNearbyDoor() {
            net.minecraft.core.BlockPos origin = this.mob.blockPosition();
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        net.minecraft.core.BlockPos candidate = origin.offset(dx, dy, dz);
                        if (!this.mob.level().hasChunkAt(candidate)) continue;
                        net.minecraft.world.level.block.state.BlockState state =
                            this.mob.level().getBlockState(candidate);
                        if (!(state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) continue;
                        net.minecraft.core.BlockPos lower = state.getValue(
                            net.minecraft.world.level.block.DoorBlock.HALF)
                            == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER
                            ? candidate.below() : candidate;
                        if (!(this.mob.level().getBlockState(lower).getBlock()
                            instanceof net.minecraft.world.level.block.DoorBlock)) continue;
                        if (this.mob.distanceToSqr(
                                lower.getX() + 0.5D, lower.getY(), lower.getZ() + 0.5D)
                            <= DOOR_PROXIMITY_SQR) {
                            return lower.immutable();
                        }
                    }
                }
            }
            return null;
        }

        @Override
        public boolean canUse() {
            if (this.mob.isPassenger() || this.mob.isLeashed() || !isNight() || !isIndoors()
                || !(this.mob.getNavigation()
                    instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation)) {
                return false;
            }
            this.doorPosition = findNearbyDoor();
            return this.doorPosition != null;
        }

        @Override
        public boolean canContinueToUse() {
            return this.doorPosition != null && isNight() && isIndoors()
                && this.mob.level().hasChunkAt(this.doorPosition)
                && this.mob.level().getBlockState(this.doorPosition).getBlock()
                    instanceof net.minecraft.world.level.block.DoorBlock
                && this.mob.distanceToSqr(this.doorPosition.getX() + 0.5D,
                    this.doorPosition.getY(), this.doorPosition.getZ() + 0.5D)
                    <= DOOR_PROXIMITY_SQR;
        }

        @Override
        public void start() {
            if (!(this.mob.getNavigation()
                instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation navigation)) {
                this.doorPosition = null;
                return;
            }
            this.previousCanOpenDoors = navigation.canOpenDoors();
            this.previousCanPassDoors = navigation.canPassDoors();
            navigation.stop();
            navigation.setCanOpenDoors(false);
            navigation.setCanPassDoors(false);
        }

        @Override
        public void stop() {
            if (this.mob.getNavigation()
                instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation navigation) {
                navigation.setCanOpenDoors(this.previousCanOpenDoors);
                navigation.setCanPassDoors(this.previousCanPassDoors);
            }
            this.doorPosition = null;
        }
    }

    static final class BedrockGoHomeGoal extends Goal {
        private final CoreCraftEntity mob;
        private final double goalRadiusSqr;
        private final double calculateNewPathRadiusSqr;
        private final int interval;
        private final double speedMultiplier;
        private final java.util.List<String> onHomeEvents;
        private final java.util.List<String> onFailedEvents;
        private net.minecraft.world.level.pathfinder.Path homePath;
        private int nextRepathTick;
        private int travelTicks;
        private boolean started;
        private boolean reached;
        private boolean failed;
        private int pathAttempts;
        private int pathFailures;
        private String lastPathFailureReason = "none";
        private double lastReachedDistanceSqr = Double.NaN;

        BedrockGoHomeGoal(CoreCraftEntity mob, double goalRadius, double calculateNewPathRadius,
                          int interval, double speedMultiplier, java.util.List<String> onHomeEvents,
                          java.util.List<String> onFailedEvents, java.util.EnumSet<Goal.Flag> controlFlags) {
            this.mob = mob;
            this.goalRadiusSqr = goalRadius * goalRadius;
            this.calculateNewPathRadiusSqr = calculateNewPathRadius * calculateNewPathRadius;
            this.interval = interval;
            this.speedMultiplier = speedMultiplier;
            this.onHomeEvents = onHomeEvents;
            this.onFailedEvents = onFailedEvents;
            this.setFlags(controlFlags);
        }

        private net.minecraft.core.BlockPos homePosition() {
            if (this.mob.bedrockHomePosition == null
                && this.mob.hasBedrockComponent("minecraft:home")) {
                this.mob.bedrockHomePosition = this.mob.blockPosition();
            }
            return this.mob.bedrockHomePosition;
        }

        private boolean isAtHome() {
            net.minecraft.core.BlockPos home = homePosition();
            return home != null && this.mob.distanceToSqr(
                home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D) <= this.goalRadiusSqr;
        }

        // PathNavigation's accuracy parameter lets the route terminate near the
        // home block. Match that tolerance to Bedrock goal_radius; isAtHome()
        // remains the authoritative squared-distance check before dispatching events.
        private int homePathAccuracy() {
            return Math.max(1, (int) Math.ceil(Math.sqrt(this.goalRadiusSqr)));
        }

        private boolean isNearPathEnd() {
            net.minecraft.world.level.pathfinder.Path path = this.mob.getNavigation().getPath();
            if (path == null || path.isDone() || path.getEndNode() == null) return true;
            net.minecraft.world.level.pathfinder.Node end = path.getEndNode();
            return this.mob.distanceToSqr(end.x + 0.5D, end.y, end.z + 0.5D)
                <= this.calculateNewPathRadiusSqr;
        }

        private void dispatch(java.util.List<String> events) {
            for (String event : events) this.mob.triggerBedrockEvent(event);
        }

        private void fail() {
            if (this.failed || this.reached) return;
            this.failed = true;
            this.mob.getNavigation().stop();
            dispatch(this.onFailedEvents);
        }

        @Override
        public boolean canUse() {
            net.minecraft.core.BlockPos home = homePosition();
            if (home == null) {
                this.lastPathFailureReason = "missing-home";
                return false;
            }
            if (this.mob.isPassenger() || this.mob.isLeashed()) {
                this.lastPathFailureReason = "passenger-or-leashed";
                return false;
            }
            if (isAtHome()) {
                this.lastPathFailureReason = "already-within-goal-radius";
                return false;
            }
            // Bedrock interval is a 1/interval per-tick selection chance, not a cooldown.
            if (this.interval > 1 && this.mob.getRandom().nextInt(this.interval) != 0) {
                this.lastPathFailureReason = "interval-roll";
                return false;
            }
            this.pathAttempts++;
            net.minecraft.world.level.pathfinder.Path path =
                this.mob.getNavigation().createPath(home, homePathAccuracy());
            if (path == null || !path.canReach()) {
                this.pathFailures++;
                this.lastPathFailureReason = path == null ? "null-home-path" : "unreachable-home-path";
                dispatch(this.onFailedEvents);
                return false;
            }
            this.lastPathFailureReason = "path-created";
            this.homePath = path;
            return true;
        }

        @Override
        public void start() {
            this.started = false;
            this.reached = false;
            this.failed = false;
            this.travelTicks = 0;
            this.lastReachedDistanceSqr = Double.NaN;
            this.mob.bedrockGoHomeReachedDistanceSqr = Double.NaN;
            this.nextRepathTick = this.mob.tickCount + 10;
            net.minecraft.world.level.pathfinder.Path path = this.homePath;
            this.homePath = null;
            if (path == null || !this.mob.getNavigation().moveTo(path, this.speedMultiplier)) {
                this.lastPathFailureReason = "navigation-rejected-start-path";
                fail();
                return;
            }
            this.started = true;
        }

        @Override
        public boolean canContinueToUse() {
            return this.started && !this.reached && !this.failed && this.travelTicks < 1200;
        }

        @Override
        public void tick() {
            if (!this.started || this.reached || this.failed) return;
            if (isAtHome()) {
                net.minecraft.core.BlockPos home = homePosition();
                this.lastReachedDistanceSqr = home == null ? Double.NaN : this.mob.distanceToSqr(
                    home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D);
                this.mob.bedrockGoHomeReachedDistanceSqr = this.lastReachedDistanceSqr;
                this.mob.getNavigation().stop();
                this.reached = true;
                this.lastPathFailureReason = "reached-home";
                dispatch(this.onHomeEvents);
                return;
            }
            if (++this.travelTicks >= 1200) {
                fail();
                return;
            }
            if (this.mob.tickCount < this.nextRepathTick || !isNearPathEnd()) return;
            this.nextRepathTick = this.mob.tickCount + 10;
            net.minecraft.core.BlockPos home = homePosition();
            net.minecraft.world.level.pathfinder.Path path = home == null
                ? null : this.mob.getNavigation().createPath(home, homePathAccuracy());
            if (path == null || !path.canReach()
                || !this.mob.getNavigation().moveTo(path, this.speedMultiplier)) {
                if (!isAtHome()) {
                    this.pathFailures++;
                    this.lastPathFailureReason = path == null ? "repath-null" : "repath-unreachable-or-rejected";
                    fail();
                }
            }
        }


        String debugState() {
            net.minecraft.core.BlockPos home = homePosition();
            net.minecraft.world.level.pathfinder.Path path = this.mob.getNavigation().getPath();
            String pathEnd = path == null || path.getEndNode() == null
                ? "none" : path.getEndNode().toString();
            double distanceSqr = home == null ? Double.NaN : this.mob.distanceToSqr(
                home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D);
            return "home=" + home
                + ", position=" + this.mob.position()
                + ", distanceSqr=" + distanceSqr
                + ", goalRadiusSqr=" + this.goalRadiusSqr
                + ", navigationDone=" + this.mob.getNavigation().isDone()
                + ", navigationInProgress=" + this.mob.getNavigation().isInProgress()
                + ", pathEnd=" + pathEnd
                + ", started=" + this.started
                + ", reached=" + this.reached
                + ", failed=" + this.failed
                + ", travelTicks=" + this.travelTicks
                + ", pathAttempts=" + this.pathAttempts
                + ", pathFailures=" + this.pathFailures
                + ", lastPathFailureReason=" + this.lastPathFailureReason
                + ", lastReachedDistanceSqr=" + this.lastReachedDistanceSqr;
        }

        @Override
        public void stop() {
            this.mob.getNavigation().stop();
            this.homePath = null;
            this.started = false;
            this.reached = false;
            this.failed = false;
            this.travelTicks = 0;
            this.nextRepathTick = 0;
        }
    }

    static final class BedrockFollowOwnerGoal extends Goal {
        private final CoreCraftEntity mob;
        private final double startDistanceSqr;
        private final double stopDistanceSqr;
        private final double speedMultiplier;
        private Player owner;
        private net.minecraft.world.phys.Vec3 lastRequestedOwnerPosition;
        private int repathDelay;

        BedrockFollowOwnerGoal(CoreCraftEntity mob, double startDistance,
                               double stopDistance, double speedMultiplier) {
            this.mob = mob;
            this.startDistanceSqr = startDistance * startDistance;
            this.stopDistanceSqr = stopDistance * stopDistance;
            this.speedMultiplier = speedMultiplier;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private Player resolveOwner() {
            UUID ownerUuid = this.mob.getOwnerUUID();
            if (ownerUuid == null) return null;
            Player candidate = this.mob.level().getPlayerByUUID(ownerUuid);
            return candidate != null && candidate.isAlive()
                && candidate.level() == this.mob.level() ? candidate : null;
        }

        @Override
        public boolean canUse() {
            this.owner = resolveOwner();
            return this.owner != null && !this.mob.isPassenger() && !this.mob.isLeashed()
                && this.mob.distanceToSqr(this.owner) > this.startDistanceSqr;
        }

        @Override
        public boolean canContinueToUse() {
            this.owner = resolveOwner();
            return this.owner != null && !this.mob.isPassenger() && !this.mob.isLeashed()
                && this.mob.distanceToSqr(this.owner) > this.stopDistanceSqr;
        }

        @Override
        public void start() {
            this.repathDelay = 0;
            this.lastRequestedOwnerPosition = null;
        }

        @Override
        public void tick() {
            this.owner = resolveOwner();
            if (this.owner == null) return;
            this.mob.getLookControl().setLookAt(
                this.owner, 10.0F, (float) this.mob.getMaxHeadXRot());
            if (this.repathDelay-- <= 0) {
                this.repathDelay = 10;
                net.minecraft.world.phys.Vec3 ownerPosition = this.owner.position();
                boolean ownerMoved = this.lastRequestedOwnerPosition == null
                    || this.lastRequestedOwnerPosition.distanceToSqr(ownerPosition) > 1.0D;
                // Keep an active path instead of rebuilding it every ten ticks for a
                // stationary owner. Repath when the route ends or the owner has moved
                // far enough that the old destination is stale.
                if (this.mob.getNavigation().isDone() || ownerMoved) {
                    if (this.mob.getNavigation().moveTo(this.owner, this.speedMultiplier)) {
                        this.lastRequestedOwnerPosition = ownerPosition;
                    }
                }
            }
        }

        @Override
        public void stop() {
            this.owner = null;
            this.lastRequestedOwnerPosition = null;
            this.mob.getNavigation().stop();
        }

        String debugState() {
            net.minecraft.world.level.pathfinder.Path path = this.mob.getNavigation().getPath();
            String pathEnd = path == null || path.getEndNode() == null
                ? "none" : path.getEndNode().toString();
            return "owner=" + (this.owner == null ? "none" : this.owner.position())
                + ", mob=" + this.mob.position()
                + ", distance=" + (this.owner == null ? -1.0D : this.mob.distanceTo(this.owner))
                + ", startDistanceSqr=" + this.startDistanceSqr
                + ", stopDistanceSqr=" + this.stopDistanceSqr
                + ", speedMultiplier=" + this.speedMultiplier
                + ", navigationDone=" + this.mob.getNavigation().isDone()
                + ", pathEnd=" + pathEnd
                + ", repathDelay=" + this.repathDelay
                + ", requestedOwner=" + this.lastRequestedOwnerPosition;
        }
    }

    static final class BedrockPickupItemsGoal extends Goal {
        private final CoreCraftEntity owner;
        private final JsonObject options;
        private final int maxDistance;
        private final int searchHeight;
        private final double goalRadius;
        private final double speedMultiplier;
        private ItemEntity target;
        private net.minecraft.world.phys.Vec3 lastTargetPosition;
        private ItemEntity lastAttemptedItem;
        private boolean lastPickupAttempted;
        private Boolean lastPickupSucceeded;
        private int tickCalls;
        private int searchCalls;
        private int candidatesSeen;
        private int eligibleCandidates;
        private String lastCandidateState = "not-scanned";
        private int repathDelay;

        BedrockPickupItemsGoal(CoreCraftEntity owner, JsonObject options) {
            this.owner = owner;
            this.options = options.deepCopy();
            this.maxDistance = readBedrockGoalInteger(options.get("max_dist"), 1, 1, 32);
            this.searchHeight = readBedrockGoalInteger(options.get("search_height"), 1, 0, 32);
            this.goalRadius = readGoalNumber(options, "goal_radius", 0.5D);
            this.speedMultiplier = readGoalNumber(options, "speed_multiplier", 1.0D);
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (this.target != null
                && this.owner.isBedrockPickupItemEligible(this.target, this.options)) return true;
            this.target = null;
            this.searchCalls++;
            this.eligibleCandidates = 0;
            double closestDistance = this.maxDistance * this.maxDistance;
            List<ItemEntity> candidates = this.owner.level().getEntitiesOfClass(
                ItemEntity.class,
                this.owner.getBoundingBox().inflate(this.maxDistance, this.searchHeight, this.maxDistance),
                item -> true);
            this.candidatesSeen = candidates.size();
            this.lastCandidateState = candidates.isEmpty() ? "no-entities-in-search-box" : "not-eligible";
            for (ItemEntity candidate : candidates) {
                double distance = this.owner.distanceToSqr(candidate);
                boolean eligible = this.owner.isBedrockPickupItemEligible(candidate, this.options);
                this.lastCandidateState = "position=" + candidate.position()
                    + ", alive=" + candidate.isAlive()
                    + ", pickupDelay=" + candidate.hasPickUpDelay()
                    + ", stack=" + candidate.getItem()
                    + ", canHold=" + this.owner.canHoldItem(candidate.getItem())
                    + ", eligible=" + eligible
                    + ", distanceSqr=" + distance;
                if (!eligible) continue;
                this.eligibleCandidates++;
                if (distance <= closestDistance) {
                    closestDistance = distance;
                    this.target = candidate;
                }
            }
            if (this.target != null) this.lastTargetPosition = this.target.position();
            return this.target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return this.target != null
                && this.owner.isBedrockPickupItemEligible(this.target, this.options)
                && this.owner.distanceToSqr(this.target)
                    <= (this.maxDistance + 1.0D) * (this.maxDistance + 1.0D);
        }

        @Override
        public void start() {
            this.repathDelay = 0;
            if (this.target != null) {
                this.lastTargetPosition = this.target.position();
                this.owner.getNavigation().moveTo(this.target, this.speedMultiplier);
            }
        }

        @Override
        public void tick() {
            this.tickCalls++;
            if (this.target == null) return;
            if (this.owner.distanceToSqr(this.target) <= this.goalRadius * this.goalRadius) {
                ItemEntity pickup = this.target;
                this.lastTargetPosition = pickup.position();
                this.lastAttemptedItem = pickup;
                this.target = null;
                this.owner.getNavigation().stop();
                this.lastPickupAttempted = true;
                this.lastPickupSucceeded = this.owner.pickUpBedrockItem(pickup, this.options);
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

        String debugState() {
            ItemEntity observed = this.target != null ? this.target : this.lastAttemptedItem;
            double distance = observed == null ? -1.0D : this.owner.distanceTo(observed);
            String mainHand = this.owner.getItemBySlot(
                net.minecraft.world.entity.EquipmentSlot.MAINHAND).toString();
            return "target=" + this.target
                + ", lastTargetPosition=" + this.lastTargetPosition
                + ", observedItemAlive=" + (observed != null && observed.isAlive())
                + ", distance=" + distance
                + ", goalRadius=" + this.goalRadius
                + ", speedMultiplier=" + this.speedMultiplier
                + ", eligible=" + (this.target != null
                    && this.owner.isBedrockPickupItemEligible(this.target, this.options))
                + ", pickupAttempted=" + this.lastPickupAttempted
                + ", pickupSucceeded=" + this.lastPickupSucceeded
                + ", tickCalls=" + this.tickCalls
                + ", searchCalls=" + this.searchCalls
                + ", candidatesSeen=" + this.candidatesSeen
                + ", eligibleCandidates=" + this.eligibleCandidates
                + ", maxDistance=" + this.maxDistance
                + ", searchHeight=" + this.searchHeight
                + ", lastCandidateState=" + this.lastCandidateState
                + ", mainHand=" + mainHand;
        }
    }

    private static final class FilteredHurtByTargetGoal
        extends net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal {
        private final CoreCraftEntity owner;
        private final Predicate<net.minecraft.world.entity.LivingEntity> filter;

        private FilteredHurtByTargetGoal(CoreCraftEntity owner,
            Predicate<net.minecraft.world.entity.LivingEntity> filter) {
            super(owner);
            this.owner = owner;
            this.filter = filter;
        }

        @Override
        public boolean canUse() {
            if (!super.canUse()) return false;
            net.minecraft.world.entity.LivingEntity attacker = this.owner.getLastHurtByMob();
            return attacker != null && this.filter.test(attacker);
        }
    }

    /**
     * Rebuilds the supported vanilla attributes from the source profile and the
     * active Bedrock groups. Later active groups win when they define the same
     * component. Unsupported components remain preserved in the registry but
     * are deliberately not guessed or partially interpreted here.
     */
    private void refreshBedrockComponentAttributes() {
        var entityKey = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType());
        // Source profile JSON is keyed by the path (for example "capybara"),
        // while event plans are keyed by the full Java identifier.
        String entityId = entityKey.toString();
        CoreCraftEntityProfiles.Profile profile = CoreCraftEntityProfiles.get(entityKey.getPath());
        double maxHealth = profile.maxHealth();
        double movementSpeed = 0.25D;
        double attackDamage = profile.attackDamage();

        // Root components establish the baseline; active component groups
        // override them in activation order, matching Bedrock inheritance.
        JsonElement rootHealth = BedrockEntityEventRegistry.getRootComponent(
            entityId, "minecraft:health");
        if (rootHealth != null && rootHealth.isJsonObject()) {
            Double value = readFiniteNumber(rootHealth.getAsJsonObject().get("max"));
            if (value != null && value >= 1.0D && value <= 1024.0D) maxHealth = value;
        }
        JsonElement rootMovement = BedrockEntityEventRegistry.getRootComponent(
            entityId, "minecraft:movement");
        if (rootMovement != null && rootMovement.isJsonObject()) {
            Double value = readFiniteNumber(rootMovement.getAsJsonObject().get("value"));
            if (value != null && value >= 0.0D && value <= 1024.0D) movementSpeed = value;
        }
        JsonElement rootAttack = BedrockEntityEventRegistry.getRootComponent(
            entityId, "minecraft:attack");
        if (rootAttack != null && rootAttack.isJsonObject()) {
            Double value = readFiniteNumber(rootAttack.getAsJsonObject().get("damage"));
            if (value != null && value >= 0.0D && value <= 2048.0D) attackDamage = value;
        }

        for (String groupId : this.bedrockComponentGroups) {
            JsonElement groupElement = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (groupElement == null || !groupElement.isJsonObject()) continue;
            JsonObject components = groupElement.getAsJsonObject();

            JsonElement health = components.get("minecraft:health");
            if (health != null && health.isJsonObject()) {
                Double value = readFiniteNumber(health.getAsJsonObject().get("max"));
                if (value != null && value >= 1.0D && value <= 1024.0D) maxHealth = value;
            }

            JsonElement movement = components.get("minecraft:movement");
            if (movement != null && movement.isJsonObject()) {
                Double value = readFiniteNumber(movement.getAsJsonObject().get("value"));
                if (value != null && value >= 0.0D && value <= 1024.0D) movementSpeed = value;
            }

            JsonElement attack = components.get("minecraft:attack");
            if (attack != null && attack.isJsonObject()) {
                Double value = readFiniteNumber(attack.getAsJsonObject().get("damage"));
                if (value != null && value >= 0.0D && value <= 2048.0D) attackDamage = value;
            }
        }

        var healthAttribute = this.getAttribute(Attributes.MAX_HEALTH);
        if (healthAttribute != null) healthAttribute.setBaseValue(maxHealth);
        var movementAttribute = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movementAttribute != null) movementAttribute.setBaseValue(movementSpeed);
        var flyingAttribute = this.getAttribute(Attributes.FLYING_SPEED);
        if (flyingAttribute != null) flyingAttribute.setBaseValue(movementSpeed);
        var attackAttribute = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attackAttribute != null) attackAttribute.setBaseValue(attackDamage);
        if (this.getHealth() > maxHealth) this.setHealth((float) maxHealth);
    }

    private static Double readFiniteNumber(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()
            || !element.getAsJsonPrimitive().isNumber()) return null;
        double value = element.getAsDouble();
        return Double.isFinite(value) ? value : null;
    }

    public static AttributeSupplier.Builder createAttributes(String id) {
        CoreCraftEntityProfiles.Profile profile = CoreCraftEntityProfiles.get(id);
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, profile.maxHealth())
            .add(Attributes.MOVEMENT_SPEED, 0.25F)
            .add(Attributes.FLYING_SPEED, 0.35F)
            .add(Attributes.ATTACK_DAMAGE, profile.attackDamage());
    }

    /** Compatibility fallback for non-catalogue callers. */
    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 20.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.25F)
            .add(Attributes.FLYING_SPEED, 0.35F)
            .add(Attributes.ATTACK_DAMAGE, 1.0D);
    }
}
