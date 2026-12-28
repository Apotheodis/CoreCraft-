package dev.theosis.corecraft.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** Client-only index of source-derived Bedrock model, texture, and animation resources. */
public final class BedrockEntityAssets {
    private static final String RESOURCE = "/assets/corecraft/bedrock/entity-renderers.json";
    private static final Map<String, Asset> ASSETS = load();

    private BedrockEntityAssets() {}

    public record Asset(
        ResourceLocation model,
        ResourceLocation texture,
        List<ResourceLocation> animationFiles,
        List<String> animationNames,
        String idleAnimation,
        String walkAnimation,
        String deathAnimation
    ) {}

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

    public static Asset getAsset(String entityId) {
        Asset asset = ASSETS.get(entityId);
        if (asset == null) {
            throw new IllegalStateException("No imported Bedrock renderer mapping for corecraft:" + entityId);
        }
        return asset;
    }

    private static Asset asset(Entity entity) {
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (key == null) {
            throw new IllegalStateException("Unregistered entity type while resolving Bedrock renderer: " + entity.getType());
        }
        return getAsset(key.getPath());
    }

    private static Map<String, Asset> load() {
        InputStream stream = BedrockEntityAssets.class.getResourceAsStream(RESOURCE);
        if (stream == null) {
            return Collections.emptyMap();
        }

        Map<String, Asset> assets = new LinkedHashMap<>();
        try (InputStream input = stream;
             InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (root.get("schema_version") == null || root.get("schema_version").getAsInt() != 2) {
                throw new IllegalStateException("Unsupported Bedrock entity renderer resource schema");
            }
            JsonObject entities = root.getAsJsonObject("entities");
            if (entities == null) {
                throw new IllegalStateException("Bedrock entity renderer resource has no entities object");
            }

            for (Map.Entry<String, JsonElement> entry : entities.entrySet()) {
                JsonObject value = entry.getValue().getAsJsonObject();
                ResourceLocation model = parseModelResource(value, entry.getKey());
                ResourceLocation texture = parseResource(value, "texture", entry.getKey());
                List<ResourceLocation> animationFiles = parseResourceArray(value.get("animation_files"), entry.getKey());
                List<String> animationNames = parseAnimationNames(value.getAsJsonObject("animation_aliases"));
                JsonObject states = value.getAsJsonObject("automatic_states");
                String idle = optionalString(states, "idle");
                String walk = optionalString(states, "walk");
                String death = optionalString(states, "death");
                Asset asset = new Asset(
                    model,
                    texture,
                    List.copyOf(animationFiles),
                    List.copyOf(animationNames),
                    idle,
                    walk,
                    death
                );
                if (assets.putIfAbsent(entry.getKey(), asset) != null) {
                    throw new IllegalStateException("Duplicate Bedrock entity renderer mapping: " + entry.getKey());
                }
            }
        } catch (IOException | RuntimeException exception) {
            throw new ExceptionInInitializerError(exception);
        }
        return Collections.unmodifiableMap(assets);
    }

    private static ResourceLocation parseModelResource(JsonObject value, String entityId) {
        JsonObject variants = value.getAsJsonObject("geometry_variant_resources");
        String preferredVariant = entityId.endsWith("_chest_boat") ? "chest" : "default";
        if (variants != null) {
            JsonElement selected = variants.get(preferredVariant);
            if (selected != null && selected.isJsonPrimitive()) {
                return parseResource(selected.getAsString(), "model", entityId);
            }
        }
        return parseResource(value, "model", entityId);
    }

    private static ResourceLocation parseResource(JsonObject value, String field, String entityId) {
        if (value.get(field) == null || !value.get(field).isJsonPrimitive()) {
            throw new IllegalStateException("Missing " + field + " resource for " + entityId);
        }
        return parseResource(value.get(field).getAsString(), field, entityId);
    }

    private static List<ResourceLocation> parseResourceArray(JsonElement element, String entityId) {
        if (element == null || !element.isJsonArray()) {
            return List.of();
        }
        List<ResourceLocation> resources = new ArrayList<>();
        JsonArray array = element.getAsJsonArray();
        for (JsonElement value : array) {
            if (!value.isJsonPrimitive()) {
                throw new IllegalStateException("Invalid animation resource for " + entityId);
            }
            resources.add(parseResource(value.getAsString(), "animation", entityId));
        }
        return resources;
    }

    private static ResourceLocation parseResource(String raw, String field, String entityId) {
        ResourceLocation parsed = ResourceLocation.tryParse(raw);
        if (parsed == null || !"corecraft".equals(parsed.getNamespace())) {
            throw new IllegalStateException("Invalid " + field + " resource for " + entityId + ": " + raw);
        }
        return parsed;
    }

    private static List<String> parseAnimationNames(JsonObject aliases) {
        if (aliases == null) {
            return List.of();
        }
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (Map.Entry<String, JsonElement> entry : aliases.entrySet()) {
            if (entry.getValue().isJsonPrimitive()) {
                names.add(entry.getValue().getAsString());
            }
        }
        return new ArrayList<>(names);
    }

    private static String optionalString(JsonObject value, String field) {
        if (value == null || value.get(field) == null || !value.get(field).isJsonPrimitive()) {
            return null;
        }
        return value.get(field).getAsString();
    }
}
