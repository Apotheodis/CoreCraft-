package dev.theosis.corecraft.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Schema validation for {@code data/identifiers.json} produced by tools/import_bedrock_pack.py. */
public final class IdentifiersSchema {
    public static final int SUPPORTED_SCHEMA_VERSION = 1;
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+(/[a-z0-9_.-]+)*");
    private static final String[] CATEGORIES = {"blocks", "items", "entities"};

    private IdentifiersSchema() {}

    /** Returns a list of problems; empty means valid. */
    public static List<String> validate(String json) {
        List<String> problems = new ArrayList<>();
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            problems.add("invalid JSON: " + e.getMessage());
            return problems;
        }
        if (!root.isJsonObject()) {
            problems.add("root must be an object");
            return problems;
        }
        JsonObject o = root.getAsJsonObject();
        if (!o.has("schema_version") || !o.get("schema_version").isJsonPrimitive()) {
            problems.add("missing schema_version");
        } else if (o.get("schema_version").getAsInt() != SUPPORTED_SCHEMA_VERSION) {
            problems.add("unsupported schema_version " + o.get("schema_version"));
        }
        if (!o.has("namespace") || !"corecraft".equals(o.get("namespace").getAsString())) {
            problems.add("namespace must be corecraft");
        }
        for (String category : CATEGORIES) {
            JsonElement el = o.get(category);
            if (el == null || !el.isJsonArray()) {
                problems.add("missing array " + category);
                continue;
            }
            JsonArray arr = el.getAsJsonArray();
            String prev = null;
            for (int i = 0; i < arr.size(); i++) {
                JsonElement entry = arr.get(i);
                if (!entry.isJsonObject() || !entry.getAsJsonObject().has("id")) {
                    problems.add(category + "[" + i + "] must be an object with id");
                    continue;
                }
                String id = entry.getAsJsonObject().get("id").getAsString();
                if (!ID.matcher(id).matches()) {
                    problems.add(category + "[" + i + "] invalid id " + id);
                }
                if (prev != null && prev.compareTo(id) >= 0) {
                    problems.add(category + " not strictly sorted at " + id);
                }
                prev = id;
            }
        }
        for (String category : new String[] {"recipes", "loot_tables"}) {
            if (!o.has(category) || !o.get(category).isJsonArray()) {
                problems.add("missing array " + category);
            }
        }
        return problems;
    }
}
