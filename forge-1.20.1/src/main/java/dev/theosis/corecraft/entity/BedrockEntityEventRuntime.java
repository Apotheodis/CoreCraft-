package dev.theosis.corecraft.entity;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;

/** Executes the safe, state-only subset of Bedrock entity event actions and compiled plans. */
public final class BedrockEntityEventRuntime {
    private static final int MAX_TRIGGER_DEPTH = 16;

    private BedrockEntityEventRuntime() {}

    public record ExecutionResult(int appliedOperations, int unsupportedOperations) {
        public boolean fullySupported() { return this.unsupportedOperations == 0; }
    }

    private static final class Counter {
        private int applied;
        private int unsupported;
    }

    public static ExecutionResult execute(CoreCraftEntity entity, JsonElement action) {
        if (entity == null || action == null || action.isJsonNull()) return new ExecutionResult(0, 1);
        Counter counter = new Counter();
        executeNode(entity, action, counter, 0);
        return new ExecutionResult(counter.applied, counter.unsupported);
    }

    private static void executeNode(CoreCraftEntity entity, JsonElement node, Counter counter, int triggerDepth) {
        if (node.isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray()) executeNode(entity, child, counter, triggerDepth);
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
                            executeNode(entity, child, counter, triggerDepth);
                        }
                    } else counter.unsupported++;
                }
                case "operation" -> {
                    JsonElement operation = object.get("operation");
                    JsonElement payload = object.get("payload");
                    if (operation == null || payload == null) counter.unsupported++;
                    else executeOperation(entity, operation.getAsString(), payload, counter, triggerDepth);
                }
                // A filtered or randomized action must never execute without its evaluator.
                case "conditional", "randomize", "literal" -> counter.unsupported++;
                default -> counter.unsupported++;
            }
            return;
        }

        // Never run raw conditional actions without a filter evaluator.
        if (object.has("filters")) {
            counter.unsupported++;
            return;
        }
        // Backward compatibility for direct execution of uncompiled Bedrock action JSON.
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            executeOperation(entity, entry.getKey(), entry.getValue(), counter, triggerDepth);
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
        if (object.has("filters")) return true;
        JsonElement kind = object.get("kind");
        if (kind != null && kind.isJsonPrimitive()
            && "operation".equals(kind.getAsString())) {
            JsonElement operation = object.get("operation");
            if (operation != null && operation.isJsonPrimitive()
                && "filters".equals(operation.getAsString())) return true;
        }
        JsonElement children = object.get("children");
        return children != null && containsFilterGuard(children);
    }

    private static void executeOperation(CoreCraftEntity entity, String operation,
                                          JsonElement payload, Counter counter, int triggerDepth) {
        switch (operation) {
            case "sequence" -> executeNode(entity, payload, counter, triggerDepth);
            case "trigger" -> applyTrigger(entity, payload, counter, triggerDepth);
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
    private static void applyTrigger(CoreCraftEntity entity, JsonElement payload,
                                     Counter counter, int triggerDepth) {
        if (triggerDepth >= MAX_TRIGGER_DEPTH) {
            counter.unsupported++;
            return;
        }

        String eventName;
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
            if (target != null && (!target.isJsonPrimitive()
                || !target.getAsJsonPrimitive().isString()
                || !"self".equals(target.getAsString()))) {
                counter.unsupported++;
                return;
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

        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        JsonElement nestedAction = BedrockEntityEventRegistry.getEventAction(entityId, eventName);
        if (nestedAction == null) {
            counter.unsupported++;
            return;
        }

        // Count the event dispatch itself; its supported child operations are
        // counted as they execute. A finite depth protects edited or corrupt plans.
        counter.applied++;
        executeNode(entity, nestedAction, counter, triggerDepth + 1);
    }

    private static void applyGroups(CoreCraftEntity entity, JsonElement payload,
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

    private static void applyGroup(CoreCraftEntity entity, JsonElement group,
                                   boolean add, Counter counter) {
        if (!group.isJsonPrimitive() || !group.getAsJsonPrimitive().isString()) {
            counter.unsupported++;
            return;
        }
        String groupId = group.getAsString();
        if (add) entity.addBedrockComponentGroup(groupId);
        else entity.removeBedrockComponentGroup(groupId);
        counter.applied++;
    }

    private static void applyProperties(CoreCraftEntity entity, JsonElement payload, Counter counter) {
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
