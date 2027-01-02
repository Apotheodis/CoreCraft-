package dev.theosis.corecraft.entity;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable, source-resolved view of Bedrock's {@code minecraft:dweller} component.
 *
 * <p>This class only resolves and validates imported component data. It does not
 * discover villages, assign POI anchors, migrate entities, or implement movement.</p>
 */
public record BedrockDwellerProfile(
    String dwellingType,
    String role,
    boolean canFindPoi,
    boolean canMigrate,
    int firstFoundingReward,
    int updateIntervalBase,
    int updateIntervalVariant,
    String preferredProfession
) {
    private static final String COMPONENT_ID = "minecraft:dweller";

    /**
     * Resolves the effective source component. Root data is the default; an active
     * source-defined group containing {@code minecraft:dweller} overrides it in
     * activation order. Unknown group IDs are ignored and cannot fabricate data.
     */
    public static Optional<BedrockDwellerProfile> resolve(
        String javaEntityId,
        Set<String> activeComponentGroups
    ) {
        if (javaEntityId == null || javaEntityId.isBlank()) return Optional.empty();

        JsonElement effective = BedrockEntityEventRegistry.getRootComponent(javaEntityId, COMPONENT_ID);
        if (activeComponentGroups != null) {
            for (String groupId : activeComponentGroups) {
                if (groupId == null || groupId.isBlank()) continue;
                JsonElement group = BedrockEntityEventRegistry.getComponentGroup(javaEntityId, groupId);
                if (group == null || !group.isJsonObject()) continue;
                JsonElement override = group.getAsJsonObject().get(COMPONENT_ID);
                if (override == null) continue;
                // A malformed active override must fail closed, not silently fall back
                // to a different component payload.
                if (!override.isJsonObject()) return Optional.empty();
                effective = override.deepCopy();
            }
        }
        return parse(effective);
    }

    private static Optional<BedrockDwellerProfile> parse(JsonElement element) {
        if (element == null || !element.isJsonObject()) return Optional.empty();
        JsonObject data = element.getAsJsonObject();

        String dwellingType = readString(data, "dwelling_type");
        String role = readString(data, "dweller_role");
        Boolean canFindPoi = readBoolean(data, "can_find_poi");
        Boolean canMigrate = readBoolean(data, "can_migrate");
        Integer firstFoundingReward = readNonNegativeInt(data, "first_founding_reward");
        Integer updateIntervalBase = readPositiveInt(data, "update_interval_base");
        Integer updateIntervalVariant = readNonNegativeInt(data, "update_interval_variant");
        String preferredProfession = data.has("preferred_profession")
            ? readString(data, "preferred_profession") : null;

        if (dwellingType == null || role == null || canFindPoi == null || canMigrate == null
            || firstFoundingReward == null || updateIntervalBase == null
            || updateIntervalVariant == null
            || (data.has("preferred_profession") && preferredProfession == null)) {
            return Optional.empty();
        }

        return Optional.of(new BedrockDwellerProfile(
            dwellingType, role, canFindPoi, canMigrate, firstFoundingReward,
            updateIntervalBase, updateIntervalVariant, preferredProfession
        ));
    }

    private static String readString(JsonObject data, String key) {
        JsonElement value = data.get(key);
        if (value == null || !value.isJsonPrimitive()) return null;
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (!primitive.isString()) return null;
        String result = primitive.getAsString();
        return result.isBlank() ? null : result;
    }

    private static Boolean readBoolean(JsonObject data, String key) {
        JsonElement value = data.get(key);
        if (value == null || !value.isJsonPrimitive()) return null;
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        return primitive.isBoolean() ? primitive.getAsBoolean() : null;
    }

    private static Integer readPositiveInt(JsonObject data, String key) {
        Integer value = readNonNegativeInt(data, key);
        return value != null && value > 0 ? value : null;
    }

    private static Integer readNonNegativeInt(JsonObject data, String key) {
        JsonElement value = data.get(key);
        if (value == null || !value.isJsonPrimitive()) return null;
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (!primitive.isNumber()) return null;
        try {
            int parsed = primitive.getAsBigDecimal().intValueExact();
            return parsed >= 0 ? parsed : null;
        } catch (ArithmeticException | NumberFormatException invalidInteger) {
            return null;
        }
    }
}
