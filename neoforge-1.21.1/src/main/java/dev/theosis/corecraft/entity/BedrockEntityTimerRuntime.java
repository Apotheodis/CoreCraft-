package dev.theosis.corecraft.entity;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Map;

/**
 * Executes the audited, self-targeted and unfiltered Bedrock minecraft:timer
 * subset for generic CoreCraftEntity instances. Timers are scoped to the root
 * entity or to one active component group and are persisted by the entity.
 */
final class BedrockEntityTimerRuntime {
    static final String ROOT_SCOPE = "@root";
    private static final int MAX_TIMER_TICKS = 20 * 60 * 60 * 24 * 7;

    private record TimerDefinition(int durationTicks, boolean looping, String eventName,
                                   JsonElement filters) {}

    private BedrockEntityTimerRuntime() {}

    static void tick(CoreCraftEntity entity) {
        ensureRootTimer(entity);
        ensureActiveGroupTimers(entity);

        Map<String, Integer> timers = entity.getBedrockTimerState();
        if (timers.isEmpty()) return;
        for (String scope : new ArrayList<>(timers.keySet())) {
            Integer remaining = timers.get(scope);
            if (remaining == null || remaining <= 0) continue;
            if (remaining > 1) {
                timers.put(scope, remaining - 1);
                continue;
            }

            TimerDefinition definition = definitionFor(entity, scope);
            if (definition == null) {
                timers.put(scope, 0);
                continue;
            }
            if (definition.looping()) {
                // Schedule before dispatch: the event may remove or re-add this
                // component group, which must take precedence over this timer.
                timers.put(scope, definition.durationTicks());
            } else {
                // Keep a completed one-shot scope marked as initialized so the
                // active group scanner cannot accidentally restart it next tick.
                timers.put(scope, 0);
            }
            dispatchTimerEvent(entity, definition.eventName(), definition.filters());
        }
    }

    static void onGroupAdded(CoreCraftEntity entity, String groupId) {
        start(entity, groupId, componentForGroup(entity, groupId));
    }

    static void onGroupRemoved(CoreCraftEntity entity, String groupId) {
        entity.getBedrockTimerState().remove(groupId);
    }

    static void restoreActiveTimers(CoreCraftEntity entity) {
        ensureRootTimer(entity);
        ensureActiveGroupTimers(entity);
    }

    private static void ensureRootTimer(CoreCraftEntity entity) {
        if (entity.isBedrockRootTimerInitialized()) return;
        entity.setBedrockRootTimerInitialized(true);
        start(entity, ROOT_SCOPE, BedrockEntityEventRegistry.getRootComponent(
            entity.getBedrockEntityId(), "minecraft:timer"));
    }

    private static void ensureActiveGroupTimers(CoreCraftEntity entity) {
        for (String groupId : entity.getBedrockComponentGroups()) {
            if (!entity.getBedrockTimerState().containsKey(groupId)) {
                start(entity, groupId, componentForGroup(entity, groupId));
            }
        }
    }

    private static JsonElement componentForGroup(CoreCraftEntity entity, String groupId) {
        JsonElement group = BedrockEntityEventRegistry.getComponentGroup(
            entity.getBedrockEntityId(), groupId);
        if (group == null || !group.isJsonObject()) return null;
        return group.getAsJsonObject().get("minecraft:timer");
    }

    private static TimerDefinition definitionFor(CoreCraftEntity entity, String scope) {
        JsonElement component = ROOT_SCOPE.equals(scope)
            ? BedrockEntityEventRegistry.getRootComponent(entity.getBedrockEntityId(), "minecraft:timer")
            : componentForGroup(entity, scope);
        return parseDefinition(entity, component);
    }

    static void dispatchTimerEvent(CoreCraftEntity entity, String eventName, JsonElement filters) {
        if (filters == null) {
            entity.triggerBedrockEvent(eventName);
            return;
        }

        // Reuse the event runtime's established filter evaluator. Wrapping the
        // trigger in a raw filtered action preserves Bedrock all_of/any_of/
        // none_of semantics and keeps unknown predicates fail-closed.
        JsonObject action = new JsonObject();
        action.add("filters", filters.deepCopy());
        JsonObject trigger = new JsonObject();
        trigger.addProperty("event", eventName);
        trigger.addProperty("target", "self");
        action.add("trigger", trigger);
        BedrockEntityEventRuntime.execute(entity, action);
    }

    private static void start(CoreCraftEntity entity, String scope, JsonElement component) {
        TimerDefinition definition = parseDefinition(entity, component);
        // Zero is a persisted "examined but inactive" marker. It prevents
        // unsupported conditional timers and completed one-shots from being
        // reparsed/restarted on every entity tick.
        entity.getBedrockTimerState().put(scope,
            definition == null ? 0 : definition.durationTicks());
    }

    private static TimerDefinition parseDefinition(CoreCraftEntity entity, JsonElement component) {
        if (component == null || !component.isJsonObject()) return null;
        JsonObject timer = component.getAsJsonObject();

        JsonElement time = timer.get("time");
        double seconds;
        if (time != null && time.isJsonPrimitive() && time.getAsJsonPrimitive().isNumber()) {
            seconds = time.getAsDouble();
        } else if (time != null && time.isJsonArray() && time.getAsJsonArray().size() == 2) {
            JsonElement min = time.getAsJsonArray().get(0);
            JsonElement max = time.getAsJsonArray().get(1);
            if (!isFiniteNumber(min) || !isFiniteNumber(max)) return null;
            double lower = min.getAsDouble();
            double upper = max.getAsDouble();
            if (lower < 0.0D || upper < lower) return null;
            seconds = lower + entity.getRandom().nextDouble() * (upper - lower);
        } else {
            return null;
        }
        if (!Double.isFinite(seconds) || seconds < 0.0D
            || seconds > MAX_TIMER_TICKS / 20.0D) return null;
        int ticks = Math.max(1, (int) Math.ceil(seconds * 20.0D));

        boolean looping = false;
        JsonElement loopingElement = timer.get("looping");
        if (loopingElement != null) {
            if (!loopingElement.isJsonPrimitive()
                || !loopingElement.getAsJsonPrimitive().isBoolean()) return null;
            looping = loopingElement.getAsBoolean();
        }

        JsonElement event = timer.get("time_down_event");
        String eventName;
        JsonElement filters = null;
        if (event != null && event.isJsonPrimitive()
            && event.getAsJsonPrimitive().isString()) {
            eventName = event.getAsString();
        } else if (event != null && event.isJsonObject()) {
            JsonObject eventObject = event.getAsJsonObject();
            JsonElement name = eventObject.get("event");
            JsonElement target = eventObject.get("target");
            if (name == null || !name.isJsonPrimitive()
                || !name.getAsJsonPrimitive().isString()) return null;
            if (target != null && (!target.isJsonPrimitive()
                || !target.getAsJsonPrimitive().isString()
                || !"self".equals(target.getAsString()))) return null;
            filters = eventObject.get("filters") == null
                ? null : eventObject.get("filters").deepCopy();
            for (String key : eventObject.keySet()) {
                if (!"event".equals(key) && !"target".equals(key) && !"filters".equals(key)) return null;
            }
            eventName = name.getAsString();
        } else {
            return null;
        }

        if (eventName.isBlank()
            || BedrockEntityEventRegistry.getEventAction(entity.getBedrockEntityId(), eventName) == null) {
            return null;
        }
        return new TimerDefinition(ticks, looping, eventName, filters);
    }

    private static boolean isFiniteNumber(JsonElement element) {
        return element != null && element.isJsonPrimitive()
            && element.getAsJsonPrimitive().isNumber()
            && Double.isFinite(element.getAsDouble());
    }
}
