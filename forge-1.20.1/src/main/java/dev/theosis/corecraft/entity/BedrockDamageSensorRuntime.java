package dev.theosis.corecraft.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * Evaluates source-defined minecraft:damage_sensor triggers against a real
 * damage sequence. Non-fatal triggers run at the incoming-damage stage;
 * fatal filters are deferred until the loader's final-damage stage.
 */
public final class BedrockDamageSensorRuntime {
    private BedrockDamageSensorRuntime() {}

    public enum Phase {
        INCOMING,
        FINAL
    }

    private record TriggerResult(boolean supported, boolean preventDamage) {}

    /**
     * @param amount damage at this phase
     * @param finalAmountIncludesAbsorption true for Forge LivingDamageEvent,
     *                                      false for NeoForge LivingDamageEvent.Pre
     */
    public static boolean handleDamage(LivingEntity victim, DamageSource source, float amount,
                                       Phase phase, boolean finalAmountIncludesAbsorption) {
        if (victim == null || source == null || victim.level().isClientSide
            || !(victim instanceof CoreCraftEntity || victim instanceof AdvancedVillager)
            || !Float.isFinite(amount) || amount <= 0.0F) {
            return false;
        }

        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString();
        Entity other = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
        Set<String> damageTypes = classifyDamage(source);
        boolean lethal = false;
        if (phase == Phase.FINAL) {
            float healthDamage = finalAmountIncludesAbsorption
                ? amount : Math.max(0.0F, amount - victim.getAbsorptionAmount());
            lethal = healthDamage >= victim.getHealth() && victim.getHealth() > 0.0F;
            if (lethal) damageTypes.add("fatal");
        }

        Set<String> otherFamilies = new LinkedHashSet<>();
        if (other == null && source.is(DamageTypes.LIGHTNING_BOLT)) {
            otherFamilies.add("lightning");
        }
        BedrockEntityEventRuntime.DamageContext context =
            new BedrockEntityEventRuntime.DamageContext(victim, damageTypes, otherFamilies);

        boolean preventDamage = false;
        JsonElement rootSensor = readSensor(
            BedrockEntityEventRegistry.getRootComponent(entityId, "minecraft:damage_sensor"));
        TriggerResult rootResult = processSensor(victim, other, rootSensor, context, phase, lethal);
        preventDamage |= rootResult.preventDamage();

        Set<String> groups = activeGroups(victim);
        for (String groupId : groups) {
            JsonElement groupComponents = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (groupComponents == null || !groupComponents.isJsonObject()) continue;
            JsonElement sensor = readSensor(groupComponents);
            TriggerResult groupResult = processSensor(victim, other, sensor, context, phase, lethal);
            preventDamage |= groupResult.preventDamage();
        }
        return preventDamage;
    }

    private static Set<String> activeGroups(LivingEntity victim) {
        if (victim instanceof CoreCraftEntity core) return core.getBedrockComponentGroups();
        if (victim instanceof AdvancedVillager villager) return villager.getBedrockComponentGroups();
        return Set.of();
    }

    private static JsonElement readSensor(JsonElement components) {
        if (components == null || !components.isJsonObject()) return null;
        return components.getAsJsonObject().get("minecraft:damage_sensor");
    }

    private static TriggerResult processSensor(LivingEntity victim, Entity other,
                                               JsonElement sensor,
                                               BedrockEntityEventRuntime.DamageContext context,
                                               Phase phase, boolean lethal) {
        if (sensor == null || !sensor.isJsonObject()) return new TriggerResult(true, false);
        JsonElement triggersValue = sensor.getAsJsonObject().get("triggers");
        if (triggersValue == null || !triggersValue.isJsonArray()) {
            return new TriggerResult(false, false);
        }

        boolean preventDamage = false;
        boolean allSupported = true;
        JsonArray triggers = triggersValue.getAsJsonArray();
        for (JsonElement triggerValue : triggers) {
            if (!triggerValue.isJsonObject()) {
                allSupported = false;
                continue;
            }
            JsonObject trigger = triggerValue.getAsJsonObject();
            JsonElement onDamageValue = trigger.get("on_damage");
            JsonObject onDamage = onDamageValue != null && onDamageValue.isJsonObject()
                ? onDamageValue.getAsJsonObject() : null;
            JsonElement filters = onDamage == null ? null : onDamage.get("filters");
            boolean fatalFilter = containsFatalDamageFilter(filters);
            if (phase == Phase.INCOMING && fatalFilter) continue;
            if (phase == Phase.FINAL && !fatalFilter) continue;

            if (!matchesCause(trigger.get("cause"), context, victim)) continue;
            if (filters != null) {
                BedrockEntityEventRuntime.FilterResult filterResult =
                    BedrockEntityEventRuntime.evaluateDamageFilters(victim, other, filters, context);
                if (!filterResult.supported()) {
                    allSupported = false;
                    continue;
                }
                if (!filterResult.matches()) continue;
            }

            String eventName = null;
            if (onDamage != null) {
                JsonElement eventValue = onDamage.get("event");
                if (eventValue != null && eventValue.isJsonPrimitive()
                    && eventValue.getAsJsonPrimitive().isString()) {
                    eventName = eventValue.getAsString();
                }
            }
            if (eventName != null && !eventName.isBlank()) {
                BedrockEntityEventRuntime.ExecutionResult eventResult;
                if (victim instanceof CoreCraftEntity core) {
                    eventResult = core.triggerBedrockEvent(eventName, other);
                } else if (victim instanceof AdvancedVillager villager) {
                    eventResult = villager.triggerBedrockEvent(eventName, other);
                } else {
                    allSupported = false;
                    continue;
                }
                allSupported &= eventResult.fullySupported();
            }

            boolean damageAllowed = dealsDamage(trigger.get("deals_damage"));
            if (!damageAllowed) preventDamage = true;
            if (phase == Phase.FINAL && lethal && hasActiveTransformation(victim)) {
                preventDamage = true;
            }
        }
        return new TriggerResult(allSupported, preventDamage);
    }

    private static boolean containsFatalDamageFilter(JsonElement filters) {
        if (filters == null || filters.isJsonNull()) return false;
        if (filters.isJsonArray()) {
            for (JsonElement child : filters.getAsJsonArray()) {
                if (containsFatalDamageFilter(child)) return true;
            }
            return false;
        }
        if (!filters.isJsonObject()) return false;
        JsonObject object = filters.getAsJsonObject();
        JsonElement test = object.get("test");
        JsonElement value = object.get("value");
        if (test != null && test.isJsonPrimitive() && "has_damage".equals(test.getAsString())
            && value != null && value.isJsonPrimitive() && "fatal".equals(value.getAsString())) {
            return true;
        }
        for (JsonElement child : object.asMap().values()) {
            if (containsFatalDamageFilter(child)) return true;
        }
        return false;
    }

    private static boolean matchesCause(JsonElement causeValue,
                                        BedrockEntityEventRuntime.DamageContext context,
                                        LivingEntity victim) {
        if (causeValue == null) return true;
        if (!causeValue.isJsonPrimitive() || !causeValue.getAsJsonPrimitive().isString()) return false;
        String cause = causeValue.getAsString();
        DamageSource source = null;
        // Damage type matching is performed through the damage context where possible.
        return switch (cause) {
            case "all" -> true;
            case "entity_attack" -> context.damageTypes().contains("attack");
            case "projectile" -> context.damageTypes().contains("projectile");
            case "fall" -> context.damageTypes().contains("fall");
            case "void" -> context.damageTypes().contains("void");
            case "suffocation" -> context.damageTypes().contains("suffocation");
            case "drowning" -> context.damageTypes().contains("drowning");
            default -> false;
        };
    }

    private static Set<String> classifyDamage(DamageSource source) {
        Set<String> types = new LinkedHashSet<>();
        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();
        if (direct instanceof Projectile) {
            types.add("projectile");
        } else if (attacker instanceof LivingEntity) {
            types.add("attack");
        }
        if (source.is(DamageTypes.FALL)) types.add("fall");
        if (source.is(DamageTypes.OUT_OF_WORLD)) types.add("void");
        if (source.is(DamageTypes.IN_WALL)) types.add("suffocation");
        if (source.is(DamageTypes.DROWN)) types.add("drowning");
        return types;
    }

    private static boolean dealsDamage(JsonElement value) {
        if (value == null || value.isJsonNull()) return true;
        if (!value.isJsonPrimitive()) return true;
        if (value.getAsJsonPrimitive().isBoolean()) return value.getAsBoolean();
        if (value.getAsJsonPrimitive().isString()) {
            String text = value.getAsString();
            return !("no".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text));
        }
        return true;
    }

    private static boolean hasActiveTransformation(LivingEntity victim) {
        if (!(victim instanceof Mob)) return false;
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString();
        for (String groupId : activeGroups(victim)) {
            JsonElement components = BedrockEntityEventRegistry.getComponentGroup(entityId, groupId);
            if (components != null && components.isJsonObject()
                && components.getAsJsonObject().has("minecraft:transformation")) {
                return true;
            }
        }
        return false;
    }
}
