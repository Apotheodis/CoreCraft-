package dev.theosis.corecraft.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** Immutable, source-backed view of the generated Bedrock wearable renderer manifest. */
public final class BedrockWearableAssets {
    private static final String RESOURCE = "/assets/corecraft/bedrock/wearable-renderers.json";
    private static final Map<String, Asset> ASSETS = load();

    private BedrockWearableAssets() {}

    public static Asset get(String itemId) {
        return ASSETS.get(itemId);
    }

    private static Map<String, Asset> load() {
        try (InputStream input = BedrockWearableAssets.class.getResourceAsStream(RESOURCE)) {
            if (input == null) return Map.of();
            JsonObject root = JsonParser.parseReader(
                new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!root.has("schema_version") || root.get("schema_version").getAsInt() != 1
                || !root.has("items") || !root.get("items").isJsonArray()) {
                return Map.of();
            }

            Map<String, Asset> assets = new HashMap<>();
            for (JsonElement element : root.getAsJsonArray("items")) {
                if (!element.isJsonObject()) continue;
                JsonObject item = element.getAsJsonObject();
                String id = string(item, "id");
                if (id == null || id.isBlank()) continue;

                String modelVariant = string(item, "render_model_variant");
                String textureVariant = string(item, "render_texture_variant");
                String overlayModelVariant = string(item, "render_overlay_model_variant");
                String overlayTextureVariant = string(item, "render_overlay_texture_variant");
                ResourceLocation model = resource(item, "geometry_variants", modelVariant);
                ResourceLocation texture = resource(item, "texture_variants", textureVariant);
                ResourceLocation overlayModel = resource(item, "geometry_variants", overlayModelVariant);
                ResourceLocation overlayTexture = resource(item, "texture_variants", overlayTextureVariant);

                Asset asset = new Asset(
                    string(item, "slot"),
                    model,
                    texture,
                    overlayModel,
                    overlayTexture,
                    bool(item, "runtime_armor_supported"),
                    bool(item, "runtime_armor_overlay_supported"),
                    bool(item, "runtime_backpack_supported"),
                    strings(item.get("parent_bones")),
                    strings(item.get("overlay_parent_bones"))
                );
                assets.put(id, asset);
            }
            return Map.copyOf(assets);
        } catch (Exception ignored) {
            // A malformed optional renderer manifest must not prevent the mod from loading.
            return Map.of();
        }
    }

    private static ResourceLocation resource(JsonObject item, String variantsKey, String variantKey) {
        if (variantKey == null || !item.has(variantsKey) || !item.get(variantsKey).isJsonObject()) return null;
        JsonObject variants = item.getAsJsonObject(variantsKey);
        if (!variants.has(variantKey) || !variants.get(variantKey).isJsonObject()) return null;
        String value = string(variants.getAsJsonObject(variantKey), "resource");
        return value == null ? null : ResourceLocation.tryParse(value);
    }

    private static String string(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonPrimitive()
            && object.getAsJsonPrimitive(key).isString() ? object.get(key).getAsString() : null;
    }

    private static boolean bool(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonPrimitive()
            && object.getAsJsonPrimitive(key).isBoolean() && object.get(key).getAsBoolean();
    }

    private static Set<String> strings(JsonElement element) {
        if (element == null || !element.isJsonArray()) return Set.of();
        Set<String> values = new HashSet<>();
        for (JsonElement value : element.getAsJsonArray()) {
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                values.add(value.getAsString());
            }
        }
        return Set.copyOf(values);
    }

    public record Asset(
        String slot,
        ResourceLocation model,
        ResourceLocation texture,
        ResourceLocation overlayModel,
        ResourceLocation overlayTexture,
        boolean runtimeArmorSupported,
        boolean runtimeArmorOverlaySupported,
        boolean runtimeBackpackSupported,
        Set<String> parentBones,
        Set<String> overlayParentBones
    ) {}
}
