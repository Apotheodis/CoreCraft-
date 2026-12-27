package dev.theosis.corecraft.client;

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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * Client-only index of source-derived Bedrock entity model and texture resources.
 * The resource is generated from the original Core Craft 1.2.10 BP/RP during
 * processResources; unresolved entities deliberately remain on their safe fallback renderer.
 */
public final class BedrockEntityAssets {
    private static final String RESOURCE = "/assets/corecraft/bedrock/entity-renderers.json";
    private static final Map<String, Asset> ASSETS = load();

    private BedrockEntityAssets() {}

    public record Asset(ResourceLocation model, ResourceLocation texture) {}

    public static boolean contains(String entityId) {
        return ASSETS.containsKey(entityId);
    }

    public static boolean contains(Entity entity) {
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key != null && contains(key.getPath());
    }

    public static ResourceLocation modelLocation(Entity entity) {
        return asset(entity).model();
    }

    public static ResourceLocation textureLocation(Entity entity) {
        return asset(entity).texture();
    }

    private static Asset asset(Entity entity) {
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (key == null) {
            throw new IllegalStateException("Unregistered entity type while resolving Bedrock renderer: " + entity.getType());
        }
        Asset asset = ASSETS.get(key.getPath());
        if (asset == null) {
            throw new IllegalStateException("No imported Bedrock model/texture mapping for " + key);
        }
        return asset;
    }

    private static Map<String, Asset> load() {
        InputStream stream = BedrockEntityAssets.class.getResourceAsStream(RESOURCE);
        if (stream == null) {
            // Dev environments can still launch before generated sources are built;
            // render registration will use the legacy fallback for all entities.
            return Collections.emptyMap();
        }

        Map<String, Asset> assets = new LinkedHashMap<>();
        try (InputStream input = stream;
             InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (root.get("schema_version") == null || root.get("schema_version").getAsInt() != 1) {
                throw new IllegalStateException("Unsupported Bedrock entity renderer resource schema");
            }
            JsonObject entities = root.getAsJsonObject("entities");
            if (entities == null) {
                throw new IllegalStateException("Bedrock entity renderer resource has no entities object");
            }

            for (Map.Entry<String, JsonElement> entry : entities.entrySet()) {
                JsonObject value = entry.getValue().getAsJsonObject();
                ResourceLocation model = parseResource(value, "model", entry.getKey());
                ResourceLocation texture = parseResource(value, "texture", entry.getKey());
                if (assets.putIfAbsent(entry.getKey(), new Asset(model, texture)) != null) {
                    throw new IllegalStateException("Duplicate Bedrock entity renderer mapping: " + entry.getKey());
                }
            }
        } catch (IOException | RuntimeException exception) {
            throw new ExceptionInInitializerError(exception);
        }
        return Collections.unmodifiableMap(assets);
    }

    private static ResourceLocation parseResource(JsonObject value, String field, String entityId) {
        if (value.get(field) == null || !value.get(field).isJsonPrimitive()) {
            throw new IllegalStateException("Missing " + field + " resource for " + entityId);
        }
        String raw = value.get(field).getAsString();
        ResourceLocation parsed = ResourceLocation.tryParse(raw);
        if (parsed == null || !"corecraft".equals(parsed.getNamespace())) {
            throw new IllegalStateException("Invalid " + field + " resource for " + entityId + ": " + raw);
        }
        return parsed;
    }
}
