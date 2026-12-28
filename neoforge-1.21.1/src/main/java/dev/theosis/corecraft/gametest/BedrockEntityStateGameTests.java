package dev.theosis.corecraft.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.theosis.corecraft.entity.BedrockEntityEventRuntime;
import dev.theosis.corecraft.entity.CoreCraftEntity;
import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.PrefixGameTestTemplate;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;

/** In-game regression coverage for persisted Bedrock groups, properties and event actions. */
@GameTestHolder("corecraft")
@PrefixGameTestTemplate(false)
public final class BedrockEntityStateGameTests {
    private static final String ACTIVE_GROUP = "corecraft:test_active_group";
    private static final String BLOCKED_GROUP = "corecraft:test_filtered_group";

    private BedrockEntityStateGameTests() {}

    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockEntityStatePersistsAndExecutesSupportedActions(GameTestHelper helper) {
        helper.assertTrue(!EntityRegistry.GENERATED_BULK.isEmpty(),
            "at least one source-profiled generic entity must be registered");
        var entityType = EntityRegistry.GENERATED_BULK.get(0).get();
        CoreCraftEntity source = helper.spawn(entityType, new Vec3(1.5D, 1.0D, 1.5D));

        JsonElement action = JsonParser.parseString("""
            {
              "add": { "component_groups": ["corecraft:test_active_group"] },
              "set_property": {
                "corecraft:charge": 17,
                "corecraft:mode": "charged",
                "corecraft:enabled": true
              }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult applied = BedrockEntityEventRuntime.execute(source, action);
        helper.assertTrue(applied.appliedOperations() == 4 && applied.unsupportedOperations() == 0,
            "supported add and primitive property actions must be fully applied");
        helper.assertTrue(source.hasBedrockComponentGroup(ACTIVE_GROUP),
            "add action must activate its Bedrock component group");

        helper.assertTrue(source.getBedrockProperty("corecraft:charge") instanceof IntTag charge
                && charge.getAsInt() == 17,
            "integer Bedrock properties must retain their NBT type and value");
        helper.assertTrue(source.getBedrockProperty("corecraft:mode") instanceof StringTag mode
                && "charged".equals(mode.getAsString()),
            "string Bedrock properties must retain their NBT type and value");
        helper.assertTrue(source.getBedrockProperty("corecraft:enabled") instanceof ByteTag enabled
                && enabled.getAsByte() == 1,
            "boolean Bedrock properties must persist as byte tags");

        CompoundTag nested = new CompoundTag();
        nested.putString("value", "original");
        source.setBedrockProperty("corecraft:nested", nested);
        CompoundTag exposedCopy = (CompoundTag) source.getBedrockProperty("corecraft:nested");
        exposedCopy.putString("value", "mutated");
        helper.assertTrue("original".equals(
                ((CompoundTag) source.getBedrockProperty("corecraft:nested")).getString("value")),
            "getBedrockProperty must return a defensive copy");

        CompoundTag savedState = new CompoundTag();
        source.addAdditionalSaveData(savedState);
        CoreCraftEntity restored = helper.spawn(entityType, new Vec3(3.5D, 1.0D, 1.5D));
        restored.readAdditionalSaveData(savedState);
        helper.assertTrue(restored.hasBedrockComponentGroup(ACTIVE_GROUP),
            "active Bedrock component groups must survive save/load");
        helper.assertTrue(restored.getBedrockProperty("corecraft:charge") instanceof IntTag restoredCharge
                && restoredCharge.getAsInt() == 17,
            "numeric Bedrock properties must survive save/load");
        helper.assertTrue(restored.getBedrockProperty("corecraft:mode") instanceof StringTag restoredMode
                && "charged".equals(restoredMode.getAsString()),
            "string Bedrock properties must survive save/load");
        helper.assertTrue(restored.getBedrockProperty("corecraft:nested") instanceof CompoundTag restoredNested
                && "original".equals(restoredNested.getString("value")),
            "compound Bedrock properties must survive save/load without exposing mutable state");

        JsonElement removeAction = JsonParser.parseString("""
            { "remove": { "component_groups": "corecraft:test_active_group" } }
            """);
        BedrockEntityEventRuntime.ExecutionResult removed =
            BedrockEntityEventRuntime.execute(restored, removeAction);
        helper.assertTrue(removed.appliedOperations() == 1 && removed.unsupportedOperations() == 0,
            "supported remove actions must report successful execution");
        helper.assertTrue(!restored.hasBedrockComponentGroup(ACTIVE_GROUP),
            "remove action must deactivate its Bedrock component group");

        JsonElement filteredAction = JsonParser.parseString("""
            {
              "filters": { "test": true },
              "add": { "component_groups": ["corecraft:test_filtered_group"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult filtered =
            BedrockEntityEventRuntime.execute(restored, filteredAction);
        helper.assertTrue(filtered.appliedOperations() == 0 && filtered.unsupportedOperations() == 1,
            "filtered actions must be diagnosed until a filter evaluator exists");
        helper.assertTrue(!restored.hasBedrockComponentGroup(BLOCKED_GROUP),
            "unsupported filtered actions must not apply their nested operations");

        helper.succeed();
    }
}
