package dev.theosis.corecraft.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundSource;

/** Executes the safe, state-only subset of Bedrock entity event actions and compiled plans. */
public final class BedrockEntityEventRuntime {
    private static final int MAX_TRIGGER_DEPTH = 16;
    private static final Pattern SELF_TAG_COMMAND =
        Pattern.compile("tag[ ]+@s[ ]+(add|remove)[ ]+([A-Za-z0-9_:.-]+)");
    private static final Pattern REPLACE_MAINHAND_COMMAND =
        Pattern.compile("replaceitem[ ]+entity[ ]+@s[ ]+slot\\.weapon\\.mainhand[ ]+0[ ]+([A-Za-z0-9_:.\\-]+)");

    private BedrockEntityEventRuntime() {}

    public record ExecutionResult(int appliedOperations, int unsupportedOperations) {
        public boolean fullySupported() { return this.unsupportedOperations == 0; }
    }

    private record WeightedAction(double weight, JsonElement action) {}
    record FilterResult(boolean supported, boolean matches) {}

    private static final class Counter {
        private int applied;
        private int unsupported;
    }

    public static ExecutionResult execute(BedrockEntityEventSubject entity, JsonElement action) {
        return execute(entity, null, action);
    }

    /** Executes an event with the interaction's actual "other" entity, when available. */
    public static ExecutionResult execute(BedrockEntityEventSubject entity, Entity other, JsonElement action) {
        if (entity == null || action == null || action.isJsonNull()) return new ExecutionResult(0, 1);
        Counter counter = new Counter();
        executeNode(entity, action, counter, 0, other);
        return new ExecutionResult(counter.applied, counter.unsupported);
    }

    private static void executeNode(BedrockEntityEventSubject entity, JsonElement node, Counter counter, int triggerDepth, Entity other) {
        if (node.isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray()) executeNode(entity, child, counter, triggerDepth, other);
            return;
        }
        if (!node.isJsonObject()) {
            counter.unsupported++;
            return;
        }

        JsonObject object = node.getAsJsonObject();
        JsonElement kindValue = object.get("kind");
        if (kindValue != null && kindValue.isJsonPrimitive()) {
            String kind = kindValue.getAsString();
            switch (kind) {
                case "sequence" -> {
                    JsonElement children = object.get("children");
                    if (children != null && children.isJsonArray()) {
                        // A filter is a guard on its action sequence, not an independent
                        // operation. Fail closed rather than running later siblings.
                        for (JsonElement child : children.getAsJsonArray()) {
                            if (containsFilterGuard(child)) {
                                counter.unsupported++;
                                return;
                            }
                        }
                        for (JsonElement child : children.getAsJsonArray()) {
                            executeNode(entity, child, counter, triggerDepth, other);
                        }
                    } else counter.unsupported++;
                }
                case "operation" -> {
                    JsonElement operation = object.get("operation");
                    JsonElement payload = object.get("payload");
                    if (operation == null || payload == null) counter.unsupported++;
                    else executeOperation(entity, operation.getAsString(), payload, counter, triggerDepth, other);
                }
                // A filtered or randomized action must never execute without its evaluator.
                case "randomize" -> executeRandomize(entity, object, counter, triggerDepth, other);
                case "conditional" -> executeConditional(
                    entity, object.get("filters"), object.get("action"), counter, triggerDepth, other
                );
                case "literal" -> counter.unsupported++;
                default -> counter.unsupported++;
            }
            return;
        }

        // Direct raw event JSON follows the same conditional semantics as the
        // compiled plan representation, keeping filters attached to sibling actions.
        if (object.has("filters")) {
            JsonObject guardedAction = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                if (!"filters".equals(entry.getKey())) {
                    guardedAction.add(entry.getKey(), entry.getValue().deepCopy());
                }
            }
            executeConditional(entity, object.get("filters"), guardedAction, counter, triggerDepth, other);
            return;
        }
        // Backward compatibility for direct execution of uncompiled Bedrock action JSON.
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            executeOperation(entity, entry.getKey(), entry.getValue(), counter, triggerDepth, other);
        }
    }

    private static boolean containsFilterGuard(JsonElement node) {
        if (node == null || node.isJsonNull()) return false;
        if (node.isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray()) {
                if (containsFilterGuard(child)) return true;
            }
            return false;
        }
        if (!node.isJsonObject()) return false;

        JsonObject object = node.getAsJsonObject();
        JsonElement kind = object.get("kind");
        if (kind != null && kind.isJsonPrimitive()
            && "conditional".equals(kind.getAsString())) return false;
        if (object.has("filters")) return true;
        if (kind != null && kind.isJsonPrimitive()
            && "operation".equals(kind.getAsString())) {
            JsonElement operation = object.get("operation");
            if (operation != null && operation.isJsonPrimitive()
                && "filters".equals(operation.getAsString())) return true;
        }
        JsonElement children = object.get("children");
        return children != null && containsFilterGuard(children);
    }

    private static void executeConditional(BedrockEntityEventSubject entity, JsonElement filters,
                                            JsonElement action, Counter counter, int triggerDepth, Entity other) {
        if (filters == null || action == null) {
            counter.unsupported++;
            return;
        }
        FilterResult result = evaluateFilters(entity.getBedrockEntity(), other, filters);
        if (!result.supported()) {
            counter.unsupported++;
            return;
        }
        counter.applied++;
        if (result.matches()) {
            executeNode(entity, action, counter, triggerDepth, other);
        }
    }

    /**
     * Bedrock filter arrays are conjunctive. Filter groups may recursively
     * combine all_of, any_of and none_of clauses. Unknown predicates fail closed.
     */
    static FilterResult evaluateFilters(Entity entity, Entity other, JsonElement filters) {
        if (filters == null || filters.isJsonNull()) return new FilterResult(false, false);
        if (filters.isJsonArray()) {
            return evaluateFilterGroup(entity, other, filters.getAsJsonArray(), "all_of");
        }
        if (!filters.isJsonObject()) return new FilterResult(false, false);

        JsonObject object = filters.getAsJsonObject();
        boolean hasGroup = object.has("all_of") || object.has("any_of") || object.has("none_of");
        if (!hasGroup) return evaluateFilterLeaf(entity, other, object);

        boolean matches = true;
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            String groupName = entry.getKey();
            if (!"all_of".equals(groupName) && !"any_of".equals(groupName)
                && !"none_of".equals(groupName)) {
                return new FilterResult(false, false);
            }
            if (!entry.getValue().isJsonArray()) return new FilterResult(false, false);
            FilterResult group = evaluateFilterGroup(entity, other, entry.getValue().getAsJsonArray(), groupName);
            if (!group.supported()) return group;
            matches &= group.matches();
        }
        return new FilterResult(true, matches);
    }

    private static FilterResult evaluateFilterGroup(Entity entity, Entity other, JsonArray filters,
                                                    String groupName) {
        boolean any = false;
        boolean all = true;
        for (JsonElement child : filters) {
            FilterResult result = evaluateFilters(entity, other, child);
            if (!result.supported()) return result;
            any |= result.matches();
            all &= result.matches();
        }
        if ("all_of".equals(groupName)) return new FilterResult(true, all);
        if ("any_of".equals(groupName)) return new FilterResult(true, any);
        if ("none_of".equals(groupName)) return new FilterResult(true, !any);
        return new FilterResult(false, false);
    }

    static FilterResult evaluateFilterLeaf(Entity entity, Entity other, JsonObject filter) {
        for (String key : filter.keySet()) {
            if (!"test".equals(key) && !"subject".equals(key) && !"domain".equals(key)
                && !"operator".equals(key) && !"value".equals(key)) {
                return new FilterResult(false, false);
            }
        }

        JsonElement subject = filter.get("subject");
        String subjectName = "self";
        if (subject != null) {
            if (!subject.isJsonPrimitive() || !subject.getAsJsonPrimitive().isString()) {
                return new FilterResult(false, false);
            }
            subjectName = subject.getAsString();
            if (!"self".equals(subjectName) && !"other".equals(subjectName)
                && !"target".equals(subjectName)) {
                return new FilterResult(false, false);
            }
        }
        Entity filterSubject = switch (subjectName) {
            case "self" -> entity;
            case "other" -> other;
            case "target" -> entity instanceof Mob mob ? mob.getTarget() : null;
            default -> null;
        };
        if (filterSubject == null) return new FilterResult(false, false);
        BedrockEntityEventSubject subjectCore = filterSubject instanceof BedrockEntityEventSubject core ? core : null;
        BedrockVariantSubject subjectVariant = filterSubject instanceof BedrockVariantSubject variant ? variant : null;
        Mob subjectMob = filterSubject instanceof Mob mob ? mob : null;
        LivingEntity subjectLiving = filterSubject instanceof LivingEntity living ? living : null;

        JsonElement testValue = filter.get("test");
        if (testValue == null || !testValue.isJsonPrimitive()
            || !testValue.getAsJsonPrimitive().isString()) {
            return new FilterResult(false, false);
        }
        String test = testValue.getAsString();

        String operator = "==";
        JsonElement operatorValue = filter.get("operator");
        if (operatorValue != null) {
            if (!operatorValue.isJsonPrimitive()
                || !operatorValue.getAsJsonPrimitive().isString()) {
                return new FilterResult(false, false);
            }
            operator = operatorValue.getAsString();
        }

        if (isBooleanEntityStateFilter(test)) {
            if (filter.has("domain")) return new FilterResult(false, false);
            JsonElement expectedState = filter.get("value");
            // Bedrock's in_lava predicate defaults to true when value is omitted.
            if (expectedState == null && "in_lava".equals(test)) {
                expectedState = new JsonPrimitive(true);
            }
            return evaluateBooleanFilter(readBooleanEntityState(test, filterSubject), expectedState, operator);
        }

        if ("has_tag".equals(test)) {
            if (filter.has("domain")) return new FilterResult(false, false);
            return evaluateHasComponentGroup(filterSubject.getTags(), filter.get("value"), operator);
        }

        if ("has_trade_supply".equals(test)) {
            if (filter.has("domain")) return new FilterResult(false, false);
            JsonElement expectedSupply = filter.get("value");
            // Bedrock defaults has_trade_supply to true when value is omitted.
            if (expectedSupply == null) expectedSupply = new JsonPrimitive(true);
            boolean hasSupply = filterSubject instanceof Merchant merchant
                && merchant.getOffers().stream().anyMatch(offer -> !offer.isOutOfStock());
            return evaluateBooleanFilter(hasSupply, expectedSupply, operator);
        }

        if ("is_owner".equals(test)) {
            if (filter.has("domain") || !(entity instanceof OwnableEntity ownable)) {
                return new FilterResult(false, false);
            }
            JsonElement expectedOwner = filter.get("value");
            // Bedrock's is_owner predicate defaults to true when value is omitted.
            if (expectedOwner == null) expectedOwner = new JsonPrimitive(true);
            java.util.UUID ownerUUID = ownable.getOwnerUUID();
            boolean subjectIsOwner = ownerUUID != null && ownerUUID.equals(filterSubject.getUUID());
            return evaluateBooleanFilter(subjectIsOwner, expectedOwner, operator);
        }

        if ("has_target".equals(test)) {
            if (filter.has("domain") || subjectMob == null) return new FilterResult(false, false);
            JsonElement expectedTarget = filter.get("value");
            // Bedrock's has_target predicate defaults to true when value is omitted.
            if (expectedTarget == null) expectedTarget = new JsonPrimitive(true);
            return evaluateBooleanFilter(subjectMob.getTarget() != null, expectedTarget, operator);
        }

        if ("target_distance".equals(test)) {
            if (filter.has("domain")) return new FilterResult(false, false);
            if (subjectMob == null) return new FilterResult(false, false);
            var target = subjectMob.getTarget();
            Double actualDistance = target == null ? null : (double) subjectMob.distanceTo(target);
            return evaluateTargetDistance(actualDistance, filter.get("value"), operator);
        }

        if ("has_biome_tag".equals(test)) {
            if (filter.has("domain")) return new FilterResult(false, false);
            return evaluateHasBiomeTag(filterSubject, filter.get("value"), operator);
        }

        if ("is_variant".equals(test)) {
            if (filter.has("domain")) return new FilterResult(false, false);
            if (subjectVariant == null) return new FilterResult(false, false);
            return evaluateIsVariant(subjectVariant.getBedrockVariant(), filter.get("value"), operator);
        }

        if ("is_skin_id".equals(test) || "is_mark_variant".equals(test)) {
            if (filter.has("domain") || subjectVariant == null) return new FilterResult(false, false);
            Integer actual = "is_skin_id".equals(test)
                ? subjectVariant.getBedrockSkinId()
                : subjectVariant.getBedrockMarkVariant();
            return evaluateIsVariant(actual, filter.get("value"), operator);
        }

        if ("has_component".equals(test)) {
            if (filter.has("domain")) return new FilterResult(false, false);
            if (subjectCore == null) return new FilterResult(false, false);
            return evaluateHasComponent(subjectCore.getBedrockComponentIds(), filter.get("value"), operator);
        }

        if ("has_component_group".equals(test)) {
            if (filter.has("domain")) return new FilterResult(false, false);
            if (subjectCore == null) return new FilterResult(false, false);
            return evaluateHasComponentGroup(subjectCore.getBedrockComponentGroups(), filter.get("value"), operator);
        }

        if ("is_family".equals(test)) {
            if (filter.has("domain")) return new FilterResult(false, false);
            return evaluateIsFamily(getEntityFamilies(filterSubject), filter.get("value"), operator);
        }

        if ("is_snow_covered".equals(test)) {
            if (filter.has("domain")) return new FilterResult(false, false);
            JsonElement expectedSnowCover = filter.get("value");
            if (expectedSnowCover == null) expectedSnowCover = new JsonPrimitive(true);
            var position = filterSubject.blockPosition();
            boolean snowCovered = filterSubject.level().getBiome(position).value()
                .shouldSnow(filterSubject.level(), position);
            return evaluateBooleanFilter(snowCovered, expectedSnowCover, operator);
        }

        if ("is_difficulty".equals(test)) {
            JsonElement expectedValue = filter.get("value");
            if (expectedValue == null || !expectedValue.isJsonPrimitive()
                || !expectedValue.getAsJsonPrimitive().isString()) {
                return new FilterResult(false, false);
            }
            String actual = filterSubject.level().getDifficulty().name().toLowerCase(Locale.ROOT);
            return compareStrings(actual, expectedValue.getAsString(), operator);
        }

        JsonElement domainValue = filter.get("domain");
        String domain = "any"; // Bedrock has_equipment defaults to any when domain is omitted.
        if (domainValue != null) {
            if (!domainValue.isJsonPrimitive()
                || !domainValue.getAsJsonPrimitive().isString()
                || domainValue.getAsString().isBlank()) {
                return new FilterResult(false, false);
            }
            domain = domainValue.getAsString();
        }
        if ("has_equipment".equals(test)) {
            if (subjectLiving == null) return new FilterResult(false, false);
            return evaluateHasEquipment(subjectLiving, domain, filter.get("value"), operator);
        }
        if (domainValue == null) return new FilterResult(false, false);
        if (subjectCore == null) return new FilterResult(false, false);
        Tag property = subjectCore.getBedrockProperty(domain);
        // A missing runtime value is a supported predicate with a false result,
        // not an unknown filter operation. This keeps the guarded action closed.
        if (property == null) return new FilterResult(true, false);

        if ("int_property".equals(test)) {
            JsonElement expectedValue = filter.get("value");
            if (!(property instanceof IntTag numeric) || expectedValue == null
                || !expectedValue.isJsonPrimitive()
                || !expectedValue.getAsJsonPrimitive().isNumber()) {
                return new FilterResult(false, false);
            }
            double actual = numeric.getAsInt();
            double expected = expectedValue.getAsDouble();
            if (!Double.isFinite(expected) || expected != Math.rint(expected)) {
                return new FilterResult(false, false);
            }
            return compareNumbers(actual, expected, operator);
        }

        if ("enum_property".equals(test)) {
            JsonElement expectedValue = filter.get("value");
            if (!(property instanceof StringTag actual) || expectedValue == null
                || !expectedValue.isJsonPrimitive()
                || !expectedValue.getAsJsonPrimitive().isString()) {
                return new FilterResult(false, false);
            }
            return compareStrings(actual.getAsString(), expectedValue.getAsString(), operator);
        }

        if ("bool_property".equals(test)) {
            boolean expected = true; // Bedrock's bool_property filter defaults value to true.
            JsonElement expectedValue = filter.get("value");
            if (expectedValue != null) {
                if (!expectedValue.isJsonPrimitive()
                    || !expectedValue.getAsJsonPrimitive().isBoolean()) {
                    return new FilterResult(false, false);
                }
                expected = expectedValue.getAsBoolean();
            }
            if (!(property instanceof ByteTag actual)) return new FilterResult(false, false);
            boolean actualValue = actual.getAsByte() != 0;
            if ("==".equals(operator)) return new FilterResult(true, actualValue == expected);
            if ("!=".equals(operator)) return new FilterResult(true, actualValue != expected);
            return new FilterResult(false, false);
        }

        return new FilterResult(false, false);
    }

    static FilterResult evaluateIsVariant(Integer actualVariant,
                                                JsonElement expectedValue, String operator) {
        if (actualVariant == null || expectedValue == null || !expectedValue.isJsonPrimitive()
            || !expectedValue.getAsJsonPrimitive().isNumber()) {
            return new FilterResult(false, false);
        }
        double expected = expectedValue.getAsDouble();
        if (!Double.isFinite(expected) || expected != Math.rint(expected)
            || expected < Integer.MIN_VALUE || expected > Integer.MAX_VALUE) {
            return new FilterResult(false, false);
        }
        int expectedVariant = (int) expected;
        return switch (operator) {
            case "==" -> new FilterResult(true, actualVariant == expectedVariant);
            case "!=" -> new FilterResult(true, actualVariant != expectedVariant);
            default -> new FilterResult(false, false);
        };
    }

    private static boolean isBooleanEntityStateFilter(String test) {
        return switch (test) {
            case "in_lava", "in_water", "is_alive", "is_baby", "is_daytime", "is_in_water",
                 "is_leashed", "is_moving", "is_on_ground", "on_ground", "is_riding", "is_sleeping", "is_underwater",
                 "is_sneaking", "is_sprinting", "is_tamed", "is_wet" -> true;
            default -> false;
        };
    }

    private static Boolean readBooleanEntityState(String test, Entity subject) {
        return switch (test) {
            case "is_alive" -> subject.isAlive();
            case "is_baby" -> subject instanceof AgeableMob ageable ? ageable.isBaby() : null;
            case "is_daytime" -> subject.level().isDay();
            case "in_lava" -> subject.isInLava();
            case "in_water", "is_in_water" -> subject.isInWater();
            case "is_underwater" -> subject.isUnderWater();
            case "is_leashed" -> subject instanceof Mob mob ? mob.isLeashed() : null;
            case "is_moving" -> subject.getDeltaMovement().lengthSqr() > 1.0E-6D;
            case "on_ground", "is_on_ground" -> subject.onGround();
            case "is_riding" -> subject.isPassenger();
            case "is_sleeping" -> subject instanceof LivingEntity living ? living.isSleeping() : null;
            case "is_sneaking" -> subject.isShiftKeyDown();
            case "is_sprinting" -> subject.isSprinting();
            case "is_tamed" -> subject instanceof TamableAnimal animal
                ? animal.isTame()
                : subject instanceof OwnableEntity ownable ? ownable.getOwnerUUID() != null : null;
            case "is_wet" -> subject.isInWaterOrRain();
            default -> null;
        };
    }

    static FilterResult evaluateBooleanFilter(Boolean actual, JsonElement expectedValue, String operator) {
        if (actual == null || expectedValue == null || !expectedValue.isJsonPrimitive()
            || !expectedValue.getAsJsonPrimitive().isBoolean()) {
            return new FilterResult(false, false);
        }
        boolean expected = expectedValue.getAsBoolean();
        return switch (operator) {
            case "==", "equals" -> new FilterResult(true, actual == expected);
            case "!=", "not" -> new FilterResult(true, actual != expected);
            default -> new FilterResult(false, false);
        };
    }

    static FilterResult evaluateTargetDistance(Double actualDistance,
                                                     JsonElement expectedValue, String operator) {
        if (expectedValue == null || !expectedValue.isJsonPrimitive()
            || !expectedValue.getAsJsonPrimitive().isNumber()) {
            return new FilterResult(false, false);
        }
        double expected = expectedValue.getAsDouble();
        if (!Double.isFinite(expected)) return new FilterResult(false, false);
        if (actualDistance == null) return new FilterResult(true, false);
        if (!Double.isFinite(actualDistance) || actualDistance < 0) {
            return new FilterResult(false, false);
        }
        return compareNumbers(actualDistance, expected, operator);
    }

    static FilterResult evaluateHasComponent(Set<String> activeComponents,
                                                JsonElement expectedValue, String operator) {
        return evaluateHasComponentGroup(activeComponents, expectedValue, operator);
    }

    /**
     * Supplies conservative Java-side family aliases when a Bedrock filter's
     * subject is a vanilla entity rather than a CoreCraftEntity. The registry
     * path is always included; broad families are added only from Java types.
     */
    private static Set<String> getEntityFamilies(Entity entity) {
        if (entity instanceof BedrockFamilySubject familySubject) {
            return familySubject.getBedrockFamilies();
        }
        java.util.Set<String> families = new java.util.LinkedHashSet<>();
        ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (entityId != null) {
            families.add(entityId.getPath());
            families.add(entityId.toString());
        }
        if (entity instanceof Mob) families.add("mob");
        if (entity instanceof Player) families.add("player");
        if (entity instanceof Villager) families.add("villager");
        if (entity instanceof Animal) {
            families.add("animal");
            families.add("passive");
        }
        if (entity instanceof Monster) {
            families.add("monster");
            families.add("hostile");
        }
        if (entity instanceof FlyingMob) families.add("flying");
        if (entity instanceof WaterAnimal) {
            families.add("water");
            families.add("aquatic");
        }
        return families;
    }

    static FilterResult evaluateIsFamily(Set<String> activeFamilies,
                                             JsonElement expectedValue, String operator) {
        return evaluateHasComponentGroup(activeFamilies, expectedValue, operator);
    }

    static FilterResult evaluateHasComponentGroup(Set<String> activeGroups,
                                                       JsonElement expectedValue, String operator) {
        if (activeGroups == null || expectedValue == null || !expectedValue.isJsonPrimitive()
            || !expectedValue.getAsJsonPrimitive().isString()
            || expectedValue.getAsString().isBlank()) {
            return new FilterResult(false, false);
        }

        boolean active = activeGroups.contains(expectedValue.getAsString());
        return switch (operator) {
            case "==", "=", "equals" -> new FilterResult(true, active);
            case "!=", "<>", "not" -> new FilterResult(true, !active);
            default -> new FilterResult(false, false);
        };
    }

    /**
     * Bedrock's "hand" domain is the general hand slot. It matches an item in
     * either Java hand. This adapter intentionally supports only the source-used
     * hand domain for whichever concrete LivingEntity the filter subject resolves to.
     */
    private static FilterResult evaluateHasBiomeTag(Entity entity,
                                                       JsonElement expectedValue, String operator) {
        return evaluateHasBiomeTag(
            entity.level().getBiome(entity.blockPosition()), expectedValue, operator
        );
    }

    static FilterResult evaluateHasBiomeTag(net.minecraft.core.Holder<Biome> actualBiome,
                                             JsonElement expectedValue, String operator) {
        if (actualBiome == null || expectedValue == null || !expectedValue.isJsonPrimitive()
            || !expectedValue.getAsJsonPrimitive().isString()
            || expectedValue.getAsString().isBlank()) {
            return new FilterResult(false, false);
        }

        String tagName = switch (expectedValue.getAsString()) {
            case "cold", "desert", "jungle", "savanna", "frozen", "swamp",
                "mangrove_swamp", "taiga", "mesa", "ocean", "extreme_hills" ->
                expectedValue.getAsString();
            default -> null;
        };
        if (tagName == null) return new FilterResult(false, false);

        ResourceLocation tagId = ResourceLocation.tryParse(
            "corecraft:bedrock_biome_tags/" + tagName
        );
        if (tagId == null) return new FilterResult(false, false);
        TagKey<Biome> biomeTag = TagKey.create(Registries.BIOME, tagId);
        boolean matches = actualBiome.is(biomeTag);

        return switch (operator) {
            case "==", "=", "equals" -> new FilterResult(true, matches);
            case "!=", "<>", "not" -> new FilterResult(true, !matches);
            default -> new FilterResult(false, false);
        };
    }

    private static FilterResult evaluateHasEquipment(LivingEntity entity, String domain,
                                                      JsonElement expectedValue, String operator) {
        if (entity == null || expectedValue == null || !expectedValue.isJsonPrimitive()
            || !expectedValue.getAsJsonPrimitive().isString()
            || expectedValue.getAsString().isBlank()) {
            return new FilterResult(false, false);
        }

        ResourceLocation itemId = ResourceLocation.tryParse(expectedValue.getAsString());
        if (itemId != null && "cc".equals(itemId.getNamespace())) {
            // Bedrock add-on items use the "cc" namespace; Core Craft's Java
            // DeferredRegister publishes their paths under "corecraft".
            itemId = ResourceLocation.tryParse("corecraft:" + itemId.getPath());
        }
        if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) {
            // An unknown Java item mapping must not turn an unresolvable source
            // predicate into a false positive for an inequality filter.
            return new FilterResult(false, false);
        }

        Item expectedItem = BuiltInRegistries.ITEM.get(itemId);
        boolean equipped;
        switch (domain) {
            case "any" -> equipped = hasEquipmentInSlots(entity, expectedItem,
                EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
                EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD);
            case "armor" -> equipped = hasEquipmentInSlots(entity, expectedItem,
                EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD);
            case "feet" -> equipped = hasEquipmentInSlots(entity, expectedItem, EquipmentSlot.FEET);
            case "hand" -> equipped = hasEquipmentInSlots(entity, expectedItem,
                EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND);
            case "head" -> equipped = hasEquipmentInSlots(entity, expectedItem, EquipmentSlot.HEAD);
            case "leg" -> equipped = hasEquipmentInSlots(entity, expectedItem, EquipmentSlot.LEGS);
            case "main_hand" -> equipped = hasEquipmentInSlots(entity, expectedItem, EquipmentSlot.MAINHAND);
            case "torso" -> equipped = hasEquipmentInSlots(entity, expectedItem, EquipmentSlot.CHEST);
            // body, interaction_hand and inventory require runtime context or
            // inventory APIs that are not equivalent across the two target versions.
            default -> { return new FilterResult(false, false); }
        }

        return switch (operator) {
            case "==", "=", "equals" -> new FilterResult(true, equipped);
            case "!=", "<>", "not" -> new FilterResult(true, !equipped);
            default -> new FilterResult(false, false);
        };
    }

    private static boolean hasEquipmentInSlots(LivingEntity entity, Item expectedItem,
                                               EquipmentSlot... slots) {
        for (EquipmentSlot slot : slots) {
            if (entity.getItemBySlot(slot).is(expectedItem)) return true;
        }
        return false;
    }

    private static FilterResult compareNumbers(double actual, double expected, String operator) {
        return switch (operator) {
            case "==" -> new FilterResult(true, actual == expected);
            case "!=" -> new FilterResult(true, actual != expected);
            case "<" -> new FilterResult(true, actual < expected);
            case "<=" -> new FilterResult(true, actual <= expected);
            case ">" -> new FilterResult(true, actual > expected);
            case ">=" -> new FilterResult(true, actual >= expected);
            default -> new FilterResult(false, false);
        };
    }

    private static FilterResult compareStrings(String actual, String expected, String operator) {
        return switch (operator) {
            case "==" -> new FilterResult(true, actual.equals(expected));
            case "!=" -> new FilterResult(true, !actual.equals(expected));
            default -> new FilterResult(false, false);
        };
    }

    private static void executeOperation(BedrockEntityEventSubject entity, String operation,
                                          JsonElement payload, Counter counter, int triggerDepth, Entity other) {
        switch (operation) {
            case "sequence" -> executeNode(entity, payload, counter, triggerDepth, other);
            case "trigger" -> applyTrigger(entity, payload, counter, triggerDepth, other);
            case "randomize" -> executeRandomize(entity, payload, counter, triggerDepth, other);
            case "queue_command" -> applyQueuedCommands(entity, payload, counter);
            case "add" -> applyGroups(entity, payload, true, counter);
            case "remove" -> applyGroups(entity, payload, false, counter);
            case "set_property" -> applyProperties(entity, payload, counter);
            default -> counter.unsupported++;
        }
    }

    /**
     * Dispatches Bedrock trigger actions that target this entity. String payloads
     * use Bedrock's implicit self target; object payloads are accepted only when
     * their explicit target is "self". Unsupported targets are never redirected.
     */
    /**
     * Selects exactly one randomize branch using source weights. A missing
     * weight defaults to 1.0. Zero-weight branches are never selected.
     * Supports both raw Bedrock arrays and the compiled lossless plan IR.
     */
    private static void executeRandomize(BedrockEntityEventSubject entity, JsonElement payload,
                                         Counter counter, int triggerDepth, Entity other) {
        JsonArray branchArray;
        boolean compiledBranches = false;
        if (payload != null && payload.isJsonArray()) {
            branchArray = payload.getAsJsonArray();
        } else if (payload != null && payload.isJsonObject()
            && payload.getAsJsonObject().has("branches")
            && payload.getAsJsonObject().get("branches").isJsonArray()) {
            branchArray = payload.getAsJsonObject().getAsJsonArray("branches");
            compiledBranches = true;
        } else {
            counter.unsupported++;
            return;
        }

        if (branchArray.isEmpty()) {
            counter.unsupported++;
            return;
        }

        List<WeightedAction> choices = new ArrayList<>(branchArray.size());
        double maxWeight = 0.0D;
        for (JsonElement branchElement : branchArray) {
            if (branchElement == null || !branchElement.isJsonObject()) {
                counter.unsupported++;
                return;
            }
            JsonObject branch = branchElement.getAsJsonObject();
            JsonElement weightElement = branch.get("weight");
            double weight = 1.0D;
            if (weightElement != null && !weightElement.isJsonNull()) {
                if (!weightElement.isJsonPrimitive()
                    || !weightElement.getAsJsonPrimitive().isNumber()) {
                    counter.unsupported++;
                    return;
                }
                weight = weightElement.getAsDouble();
            }
            if (!Double.isFinite(weight) || weight < 0.0D) {
                counter.unsupported++;
                return;
            }

            JsonElement action;
            if (compiledBranches) {
                action = branch.get("action");
                if (action == null) {
                    counter.unsupported++;
                    return;
                }
            } else {
                JsonObject rawAction = new JsonObject();
                for (Map.Entry<String, JsonElement> entry : branch.entrySet()) {
                    if (!"weight".equals(entry.getKey())) {
                        rawAction.add(entry.getKey(), entry.getValue().deepCopy());
                    }
                }
                action = rawAction;
            }

            choices.add(new WeightedAction(weight, action));
            if (weight > maxWeight) maxWeight = weight;
        }

        if (maxWeight <= 0.0D) {
            counter.unsupported++;
            return;
        }

        // Scale before summing to avoid overflowing if a future source pack
        // contains extremely large but finite weights.
        double totalWeight = 0.0D;
        for (WeightedAction choice : choices) {
            totalWeight += choice.weight() / maxWeight;
        }
        if (!(totalWeight > 0.0D) || !Double.isFinite(totalWeight)) {
            counter.unsupported++;
            return;
        }

        double selection = RandomSource.create().nextDouble() * totalWeight;
        WeightedAction selected = null;
        for (WeightedAction choice : choices) {
            double scaledWeight = choice.weight() / maxWeight;
            if (selection < scaledWeight) {
                selected = choice;
                break;
            }
            selection -= scaledWeight;
        }
        if (selected == null) {
            // Floating-point rounding at the upper bound: choose the last
            // positive-weight branch, never a zero-weight branch.
            for (int index = choices.size() - 1; index >= 0; index--) {
                if (choices.get(index).weight() > 0.0D) {
                    selected = choices.get(index);
                    break;
                }
            }
        }
        if (selected == null) {
            counter.unsupported++;
            return;
        }

        executeNode(entity, selected.action(), counter, triggerDepth, other);
    }

    /**
     * Dispatches a Bedrock event to an explicitly selected source entity.
     * String payloads retain Bedrock's shorthand self target. Object payloads
     * support self, the supplied interaction counterpart, and the caller Mob's
     * current target. Recipients must be CoreCraft entities with a source event
     * plan; unresolved and unsupported targets are never redirected to self.
     */
    private static void applyTrigger(BedrockEntityEventSubject entity, JsonElement payload,
                                     Counter counter, int triggerDepth, Entity other) {
        if (triggerDepth >= MAX_TRIGGER_DEPTH) {
            counter.unsupported++;
            return;
        }

        String eventName;
        String targetName = "self";
        if (payload != null && payload.isJsonPrimitive()
            && payload.getAsJsonPrimitive().isString()) {
            eventName = payload.getAsString();
        } else if (payload != null && payload.isJsonObject()) {
            JsonObject trigger = payload.getAsJsonObject();
            JsonElement event = trigger.get("event");
            JsonElement target = trigger.get("target");
            if (event == null || !event.isJsonPrimitive()
                || !event.getAsJsonPrimitive().isString()) {
                counter.unsupported++;
                return;
            }
            if (target != null) {
                if (!target.isJsonPrimitive()
                    || !target.getAsJsonPrimitive().isString()) {
                    counter.unsupported++;
                    return;
                }
                targetName = target.getAsString();
            }
            for (String key : trigger.keySet()) {
                if (!"event".equals(key) && !"target".equals(key)) {
                    counter.unsupported++;
                    return;
                }
            }
            eventName = event.getAsString();
        } else {
            counter.unsupported++;
            return;
        }

        if (eventName.isBlank()) {
            counter.unsupported++;
            return;
        }

        BedrockEntityEventSubject triggerEntity = resolveTriggerRecipient(entity, other, targetName);
        if (triggerEntity == null) {
            counter.unsupported++;
            return;
        }

        String entityId = triggerEntity.getBedrockEntityId();
        if (entityId == null || entityId.isBlank()) {
            counter.unsupported++;
            return;
        }
        JsonElement nestedAction = BedrockEntityEventRegistry.getEventAction(entityId, eventName);
        if (nestedAction == null) {
            counter.unsupported++;
            return;
        }

        // The event runs on its recipient. Inside that event, the original caller
        // is the counterpart ("other"), preserving the interaction context.
        counter.applied++;
        executeNode(triggerEntity, nestedAction, counter, triggerDepth + 1, entity.getBedrockEntity());
    }

    private static BedrockEntityEventSubject resolveTriggerRecipient(BedrockEntityEventSubject entity, Entity other,
                                                             String targetName) {
        return switch (targetName) {
            case "self" -> entity;
            case "other" -> other instanceof BedrockEntityEventSubject otherSubject ? otherSubject : null;
            case "target" -> entity.getBedrockEntity() instanceof Mob mob && mob.getTarget() instanceof BedrockEntityEventSubject currentTarget
                ? currentTarget : null;
            default -> null;
        };
    }

    /**
     * Applies only the Bedrock queue_command subset that maps directly to
     * persistent vanilla entity tags. Arbitrary commands, selectors and
     * script events remain unsupported and are never evaluated as commands.
     */
    private static void applyQueuedCommands(BedrockEntityEventSubject entity, JsonElement payload,
                                            Counter counter) {
        if (payload == null || !payload.isJsonObject()) {
            counter.unsupported++;
            return;
        }
        JsonElement command = payload.getAsJsonObject().get("command");
        if (command == null) {
            counter.unsupported++;
            return;
        }
        if (command.isJsonPrimitive() && command.getAsJsonPrimitive().isString()) {
            applyQueuedCommand(entity, command.getAsString(), counter);
            return;
        }
        if (command.isJsonArray()) {
            for (JsonElement entry : command.getAsJsonArray()) {
                if (entry != null && entry.isJsonPrimitive()
                    && entry.getAsJsonPrimitive().isString()) {
                    applyQueuedCommand(entity, entry.getAsString(), counter);
                } else {
                    counter.unsupported++;
                }
            }
            return;
        }
        counter.unsupported++;
    }

    private static void applyQueuedCommand(BedrockEntityEventSubject entity, String command,
                                           Counter counter) {
        Matcher matcher = SELF_TAG_COMMAND.matcher(command == null ? "" : command.trim());
        if (matcher.matches()) {
            String operation = matcher.group(1);
            String tag = matcher.group(2);
            if ("add".equals(operation)) entity.getBedrockEntity().addTag(tag);
            else entity.getBedrockEntity().removeTag(tag);
            counter.applied++;
            return;
        }
        if (applyReplaceItemMainhandCommand(entity.getBedrockEntity(), command)) {
            counter.applied++;
            return;
        }
        if (applyPlaySoundCommand(entity.getBedrockEntity(), command)) {
            counter.applied++;
            return;
        }
        counter.unsupported++;
    }

    /**
     * Supports only Bedrock's self-targeted main-hand replacement form. This
     * intentionally rejects selectors, other slots, slot indices and counts
     * until their semantics have dedicated cross-loader tests.
     */
    private static boolean applyReplaceItemMainhandCommand(Entity entity, String command) {
        Matcher matcher = REPLACE_MAINHAND_COMMAND.matcher(command == null ? "" : command.trim());
        if (!matcher.matches()) return false;

        String itemName = matcher.group(1);
        if (!(entity instanceof LivingEntity living)) return false;
        if ("air".equals(itemName) || "minecraft:air".equals(itemName)) {
            living.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            return true;
        }

        String identifier = itemName.startsWith("cc:")
            ? "corecraft:" + itemName.substring("cc:".length())
            : itemName.indexOf(':') >= 0 ? itemName : "minecraft:" + itemName;
        ResourceLocation itemId = ResourceLocation.tryParse(identifier);
        if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) return false;

        Item item = BuiltInRegistries.ITEM.get(itemId);
        if (item == null || item == net.minecraft.world.item.Items.AIR) return false;
        living.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
        return true;
    }

    /**
     * Executes only the Bedrock playsound form targeted at this entity, with
     * relative coordinates. Selectors, absolute coordinates and extra options
     * are rejected rather than being interpreted as arbitrary command syntax.
     */
    private static boolean applyPlaySoundCommand(Entity entity, String command) {
        if (command == null || command.isBlank()) return false;
        String[] parts = command.trim().split("\\s+");
        if (parts.length < 2 || !"playsound".equals(parts[0])) return false;

        String selector = parts.length >= 3 ? parts[2] : null;
        if (!isSupportedBedrockPlaySoundSelector(selector)) return false;

        ResourceLocation soundId = resolveBedrockSoundId(parts[1]);
        if (soundId == null) return false;
        var sound = BuiltInRegistries.SOUND_EVENT.getOptional(soundId).orElse(null);
        if (sound == null) return false;

        double originX = entity.getX();
        double originY = entity.getY();
        double originZ = entity.getZ();
        Vec3 position = new Vec3(originX, originY, originZ);
        int argumentStart = parts.length;
        if (parts.length > 3) {
            // Some imported source commands encode the three zero-relative
            // coordinates as the compact token "~~~". Standard "~ ~ ~"
            // coordinates and relative offsets are supported as well.
            if ("~~~".equals(parts[3])) {
                argumentStart = 4;
            } else {
                position = parseBedrockPlaySoundPosition(parts, 3, originX, originY, originZ);
                if (position == null) return false;
                argumentStart = 6;
            }
        }

        int parameterCount = parts.length - argumentStart;
        if (parameterCount < 0 || parameterCount > 3) return false;
        float volume = 1.0F;
        float pitch = 1.0F;
        float minimumVolume = 0.0F;
        try {
            if (parameterCount >= 1) volume = Float.parseFloat(parts[argumentStart]);
            if (parameterCount >= 2) pitch = Float.parseFloat(parts[argumentStart + 1]);
            if (parameterCount >= 3) minimumVolume = Float.parseFloat(parts[argumentStart + 2]);
        } catch (NumberFormatException invalidParameter) {
            return false;
        }
        if (!isValidBedrockPlaySoundParameters(volume, pitch, minimumVolume)) return false;
        if (!(entity.level() instanceof ServerLevel serverLevel)) return false;

        var soundHolder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
        long seed = RandomSource.create().nextLong();
        double maximumAudibleDistance = 16.0D * volume;
        double maximumAudibleDistanceSqr = maximumAudibleDistance * maximumAudibleDistance;
        for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
            if (!isBedrockPlaySoundRecipient(selector, player.level() == serverLevel,
                    originX, originY, originZ, player.getX(), player.getY(), player.getZ())) {
                continue;
            }

            double soundX = position.x;
            double soundY = position.y;
            double soundZ = position.z;
            float recipientVolume = volume;
            if (minimumVolume > 0.0F
                && player.distanceToSqr(soundX, soundY, soundZ) > maximumAudibleDistanceSqr) {
                // Bedrock's minimumVolume keeps the effect audible outside the
                // positional attenuation sphere. Center that fallback at the
                // recipient so Java's positional attenuation does not erase it.
                soundX = player.getX();
                soundY = player.getY();
                soundZ = player.getZ();
                recipientVolume = minimumVolume;
            }

            player.connection.send(new ClientboundSoundPacket(soundHolder, SoundSource.NEUTRAL,
                soundX, soundY, soundZ, recipientVolume, pitch, seed));
        }
        return true;
    }

    static boolean isSupportedBedrockPlaySoundSelector(String selector) {
        return selector == null || "@a".equals(selector) || "@a[r=15]".equals(selector);
    }

    static boolean isBedrockPlaySoundRecipient(String selector, boolean sameDimension,
                                               double originX, double originY, double originZ,
                                               double playerX, double playerY, double playerZ) {
        if (!isSupportedBedrockPlaySoundSelector(selector)) return false;
        if (selector == null || "@a".equals(selector)) return true;
        if (!sameDimension) return false;
        double dx = playerX - originX;
        double dy = playerY - originY;
        double dz = playerZ - originZ;
        return dx * dx + dy * dy + dz * dz <= 225.0D;
    }

    static Vec3 parseBedrockPlaySoundPosition(String[] parts, int start,
                                              double originX, double originY, double originZ) {
        if (parts == null || start < 0) return null;
        if (start >= parts.length || "~~~".equals(parts[start])) {
            return new Vec3(originX, originY, originZ);
        }
        if (start + 2 >= parts.length) return null;
        Double x = parseRelativeCoordinate(parts[start], originX);
        Double y = parseRelativeCoordinate(parts[start + 1], originY);
        Double z = parseRelativeCoordinate(parts[start + 2], originZ);
        if (x == null || y == null || z == null) return null;
        return new Vec3(x, y, z);
    }

    static boolean isValidBedrockPlaySoundParameters(float volume, float pitch, float minimumVolume) {
        return Float.isFinite(volume) && volume >= 0.0F && volume <= 1.0F
            && Float.isFinite(pitch) && pitch >= 0.0F && pitch <= 256.0F
            && Float.isFinite(minimumVolume) && minimumVolume >= 0.0F && minimumVolume <= 1.0F;
    }

    static ResourceLocation resolveBedrockSoundId(String soundName) {
        if (soundName == null || soundName.isBlank()) return null;
        String mapped = switch (soundName) {
            case "random.break" -> "minecraft:entity.item.break";
            case "random.pop" -> "minecraft:entity.item.pickup";
            case "random.eat" -> "minecraft:entity.generic.eat";
            case "mob.villager.yes" -> "minecraft:entity.villager.yes";
            case "mob.villager.no" -> "minecraft:entity.villager.no";
            case "mob.sheep.shear" -> "minecraft:entity.sheep.shear";
            case "mob.cat.eat" -> "minecraft:entity.cat.eat";
            case "mob.armor_stand.land" -> "minecraft:entity.armor_stand.fall";
            case "item.shield.block" -> "minecraft:item.shield.block";
            case "step.dirt_with_roots" -> "minecraft:block.rooted_dirt.step";
            case "fall.dirt_with_roots" -> "minecraft:block.rooted_dirt.fall";
            default -> soundName.indexOf(':') >= 0 ? soundName : "minecraft:" + soundName;
        };
        return ResourceLocation.tryParse(mapped);
    }

    static Double parseRelativeCoordinate(String coordinate, double origin) {
        if (coordinate == null || !coordinate.startsWith("~")) return null;
        String offset = coordinate.substring(1);
        if (offset.isEmpty()) return origin;
        try {
            double value = origin + Double.parseDouble(offset);
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException invalidOffset) {
            return null;
        }
    }

    private static void applyGroups(BedrockEntityEventSubject entity, JsonElement payload,
                                    boolean add, Counter counter) {
        if (!payload.isJsonObject()) {
            counter.unsupported++;
            return;
        }
        JsonElement groups = payload.getAsJsonObject().get("component_groups");
        if (groups == null) {
            counter.unsupported++;
            return;
        }
        if (groups.isJsonArray()) {
            for (JsonElement group : groups.getAsJsonArray()) applyGroup(entity, group, add, counter);
        } else applyGroup(entity, groups, add, counter);
    }

    private static void applyGroup(BedrockEntityEventSubject entity, JsonElement group,
                                   boolean add, Counter counter) {
        if (!group.isJsonPrimitive() || !group.getAsJsonPrimitive().isString()) {
            counter.unsupported++;
            return;
        }
        String groupId = group.getAsString();
        // Component-group actions must reference a group in this entity's imported
        // Bedrock definition. Do not persist typoed or cross-entity group IDs.
        JsonElement sourceGroup = BedrockEntityEventRegistry.getComponentGroup(
            entity.getBedrockEntityId(), groupId);
        if (sourceGroup == null || !sourceGroup.isJsonObject()) {
            counter.unsupported++;
            return;
        }
        if (add) entity.addBedrockComponentGroup(groupId);
        else entity.removeBedrockComponentGroup(groupId);
        counter.applied++;
    }

    private static void applyProperties(BedrockEntityEventSubject entity, JsonElement payload, Counter counter) {
        if (!payload.isJsonObject()) {
            counter.unsupported++;
            return;
        }
        for (Map.Entry<String, JsonElement> property : payload.getAsJsonObject().entrySet()) {
            JsonElement value = property.getValue();
            if (!value.isJsonPrimitive()) {
                counter.unsupported++;
                continue;
            }
            JsonPrimitive primitive = value.getAsJsonPrimitive();
            if (primitive.isString()) {
                entity.setBedrockProperty(property.getKey(), StringTag.valueOf(primitive.getAsString()));
            } else if (primitive.isBoolean()) {
                entity.setBedrockProperty(property.getKey(), ByteTag.valueOf(primitive.getAsBoolean()));
            } else if (primitive.isNumber()) {
                BigDecimal number = primitive.getAsBigDecimal();
                try {
                    entity.setBedrockProperty(property.getKey(), IntTag.valueOf(number.intValueExact()));
                } catch (ArithmeticException notAnInt) {
                    try {
                        entity.setBedrockProperty(property.getKey(), LongTag.valueOf(number.longValueExact()));
                    } catch (ArithmeticException notAnExactLong) {
                        double decimal = number.doubleValue();
                        if (!Double.isFinite(decimal)) {
                            counter.unsupported++;
                            continue;
                        }
                        entity.setBedrockProperty(property.getKey(), DoubleTag.valueOf(decimal));
                    }
                }
            } else {
                counter.unsupported++;
                continue;
            }
            counter.applied++;
        }
    }
}
