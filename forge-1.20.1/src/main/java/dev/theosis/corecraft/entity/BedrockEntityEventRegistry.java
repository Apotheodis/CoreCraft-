package dev.theosis.corecraft.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Read-only runtime index for the generated Bedrock entity event plans. */
public final class BedrockEntityEventRegistry {
    private static final String RESOURCE = "/data/corecraft/bedrock_entity_event_plans.json";
    private static final Map<String, EntityPlan> PLANS = load();

    private BedrockEntityEventRegistry() {}

    private record EntityPlan(Map<String, JsonElement> events,
                              Map<String, JsonElement> componentGroups,
                              Map<String, JsonElement> rootComponents,
                              Map<String, JsonElement> propertyDefinitions) {}

    public static JsonElement getEventAction(String javaEntityId, String eventName) {
        if (javaEntityId == null || eventName == null) return null;
        EntityPlan plan = PLANS.get(javaEntityId);
        JsonElement action = plan == null ? null : plan.events().get(eventName);
        return action == null ? null : action.deepCopy();
    }

    public static JsonElement getComponentGroup(String javaEntityId, String groupName) {
        if (javaEntityId == null || groupName == null) return null;
        EntityPlan plan = PLANS.get(javaEntityId);
        JsonElement components = plan == null ? null : plan.componentGroups().get(groupName);
        return components == null ? null : components.deepCopy();
    }

    /** Returns a defensive copy of one source-defined root component payload. */
    public static JsonElement getRootComponent(String javaEntityId, String componentId) {
        if (javaEntityId == null || componentId == null) return null;
        EntityPlan plan = PLANS.get(javaEntityId);
        JsonElement component = plan == null ? null : plan.rootComponents().get(componentId);
        return component == null ? null : component.deepCopy();
    }

    /** Returns source-defined root component identifiers for an entity. */
    public static Set<String> getRootComponentKeys(String javaEntityId) {
        if (javaEntityId == null) return Set.of();
        EntityPlan plan = PLANS.get(javaEntityId);
        return plan == null ? Set.of() : Collections.unmodifiableSet(plan.rootComponents().keySet());
    }

    /** Returns a defensive copy of an entity's Bedrock property definitions. */
    public static JsonObject getPropertyDefinitions(String javaEntityId) {
        if (javaEntityId == null) return new JsonObject();
        EntityPlan plan = PLANS.get(javaEntityId);
        JsonObject result = new JsonObject();
        if (plan != null) {
            for (Map.Entry<String, JsonElement> entry : plan.propertyDefinitions().entrySet()) {
                result.add(entry.getKey(), entry.getValue().deepCopy());
            }
        }
        return result;
    }

    public static int entityCount() {
        return PLANS.size();
    }

    public static int eventCount() {
        return PLANS.values().stream().mapToInt(plan -> plan.events().size()).sum();
    }

    private static Map<String, EntityPlan> load() {
        InputStream stream = BedrockEntityEventRegistry.class.getResourceAsStream(RESOURCE);
        if (stream == null) {
            throw new ExceptionInInitializerError("Missing generated Bedrock event resource " + RESOURCE);
        }
        Map<String, EntityPlan> plans = new LinkedHashMap<>();
        try (InputStream input = stream;
             InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (root.get("schema_version").getAsInt() != 1) {
                throw new IllegalStateException("Unsupported Bedrock event-plan schema");
            }
            JsonArray entities = root.getAsJsonArray("entities");
            if (entities == null) throw new IllegalStateException("Bedrock event plan has no entities array");
            for (JsonElement element : entities) {
                if (!element.isJsonObject()) continue;
                JsonObject entity = element.getAsJsonObject();
                JsonElement javaIdValue = entity.get("java_id");
                if (javaIdValue == null || !javaIdValue.isJsonPrimitive()) continue;
                String javaId = javaIdValue.getAsString();
                if (javaId.isBlank()) continue;

                Map<String, JsonElement> events = new LinkedHashMap<>();
                JsonArray eventArray = entity.getAsJsonArray("events");
                if (eventArray != null) {
                    for (JsonElement eventElement : eventArray) {
                        if (!eventElement.isJsonObject()) continue;
                        JsonObject event = eventElement.getAsJsonObject();
                        if (event.has("name") && event.has("action")) {
                            events.put(event.get("name").getAsString(), event.get("action").deepCopy());
                        }
                    }
                }

                Map<String, JsonElement> groups = new LinkedHashMap<>();
                JsonArray groupArray = entity.getAsJsonArray("component_groups");
                if (groupArray != null) {
                    for (JsonElement groupElement : groupArray) {
                        if (!groupElement.isJsonObject()) continue;
                        JsonObject group = groupElement.getAsJsonObject();
                        if (group.has("name") && group.has("components")) {
                            groups.put(group.get("name").getAsString(), group.get("components").deepCopy());
                        }
                    }
                }
                Map<String, JsonElement> rootComponents = new LinkedHashMap<>();
                JsonObject rootComponentsObject = entity.getAsJsonObject("root_components");
                if (rootComponentsObject != null) {
                    for (Map.Entry<String, JsonElement> entry : rootComponentsObject.entrySet()) {
                        rootComponents.put(entry.getKey(), entry.getValue().deepCopy());
                    }
                }
                Map<String, JsonElement> propertyDefinitions = new LinkedHashMap<>();
                JsonObject propertiesObject = entity.getAsJsonObject("properties");
                if (propertiesObject != null) {
                    for (Map.Entry<String, JsonElement> entry : propertiesObject.entrySet()) {
                        propertyDefinitions.put(entry.getKey(), entry.getValue().deepCopy());
                    }
                }
                if (plans.putIfAbsent(javaId, new EntityPlan(
                    Collections.unmodifiableMap(events),
                    Collections.unmodifiableMap(groups),
                    Collections.unmodifiableMap(rootComponents),
                    Collections.unmodifiableMap(propertyDefinitions))) != null) {
                    throw new IllegalStateException("Duplicate Bedrock Java entity id: " + javaId);
                }
            }
        } catch (IOException | RuntimeException exception) {
            throw new ExceptionInInitializerError(exception);
        }
        return Collections.unmodifiableMap(plans);
    }
}
