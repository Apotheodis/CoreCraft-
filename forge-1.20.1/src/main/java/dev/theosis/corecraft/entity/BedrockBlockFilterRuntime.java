package dev.theosis.corecraft.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Conservative evaluator for Bedrock move_to_block target-block filters.
 * Unknown tests and malformed expressions are unsupported and fail closed.
 */
final class BedrockBlockFilterRuntime {
    record Result(boolean supported, boolean matches) {}

    private BedrockBlockFilterRuntime() {}

    static Result evaluate(BlockState blockState, JsonElement filters) {
        if (blockState == null) return new Result(false, false);
        if (filters == null || filters.isJsonNull()) return new Result(true, true);
        if (filters.isJsonArray()) {
            return evaluateGroup(blockState, filters.getAsJsonArray(), "all_of");
        }
        if (!filters.isJsonObject()) return new Result(false, false);

        JsonObject object = filters.getAsJsonObject();
        boolean hasGroups = object.has("all_of") || object.has("any_of") || object.has("none_of");
        if (!hasGroups) return evaluateLeaf(blockState, object);

        boolean matches = true;
        for (String key : object.keySet()) {
            JsonElement value = object.get(key);
            if ("all_of".equals(key) || "any_of".equals(key) || "none_of".equals(key)) {
                if (!value.isJsonArray()) return new Result(false, false);
                Result group = evaluateGroup(blockState, value.getAsJsonArray(), key);
                if (!group.supported()) return group;
                matches &= group.matches();
            } else {
                return new Result(false, false);
            }
        }
        return new Result(true, matches);
    }

    private static Result evaluateGroup(BlockState blockState, JsonArray children, String kind) {
        boolean any = false;
        boolean all = true;
        for (JsonElement child : children) {
            Result result = evaluate(blockState, child);
            if (!result.supported()) return result;
            any |= result.matches();
            all &= result.matches();
        }
        return switch (kind) {
            case "all_of" -> new Result(true, all);
            case "any_of" -> new Result(true, any);
            case "none_of" -> new Result(true, !any);
            default -> new Result(false, false);
        };
    }

    private static Result evaluateLeaf(BlockState blockState, JsonObject filter) {
        for (String key : filter.keySet()) {
            if (!"test".equals(key) && !"subject".equals(key)
                && !"operator".equals(key) && !"value".equals(key)) {
                return new Result(false, false);
            }
        }

        JsonElement testValue = filter.get("test");
        if (testValue == null || !testValue.isJsonPrimitive()
            || !testValue.getAsJsonPrimitive().isString()
            || !"is_waterlogged".equals(testValue.getAsString())) {
            return new Result(false, false);
        }

        JsonElement subjectValue = filter.get("subject");
        if (subjectValue != null && (!subjectValue.isJsonPrimitive()
            || !subjectValue.getAsJsonPrimitive().isString()
            || !"block".equals(subjectValue.getAsString()))) {
            return new Result(false, false);
        }

        JsonElement expectedValue = filter.get("value");
        if (expectedValue == null || !expectedValue.isJsonPrimitive()
            || !expectedValue.getAsJsonPrimitive().isBoolean()) {
            return new Result(false, false);
        }

        String operator = "==";
        JsonElement operatorValue = filter.get("operator");
        if (operatorValue != null) {
            if (!operatorValue.isJsonPrimitive()
                || !operatorValue.getAsJsonPrimitive().isString()) {
                return new Result(false, false);
            }
            operator = operatorValue.getAsString();
        }

        boolean actual = blockState.hasProperty(BlockStateProperties.WATERLOGGED)
            && blockState.getValue(BlockStateProperties.WATERLOGGED);
        boolean expected = expectedValue.getAsBoolean();
        return switch (operator) {
            case "==", "equals", "=" -> new Result(true, actual == expected);
            case "!=", "not", "<>" -> new Result(true, actual != expected);
            default -> new Result(false, false);
        };
    }
}
