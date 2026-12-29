package dev.theosis.corecraft.entity;

import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Regression tests for the deliberately restricted Bedrock replaceitem adapter. */
@GameTestHolder("corecraft")
public final class BedrockQueueCommandGameTests {
    private BedrockQueueCommandGameTests() {}

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void replaceitemOnlyChangesTheSelfMainHandSlot(GameTestHelper helper) {
        ResourceLocation bearId = ResourceLocation.tryParse("corecraft:bear");
        helper.assertTrue(bearId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(bearId),
            "source bear entity type is registered");
        var spawned = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(bearId),
            new Vec3(1.5D, 1.0D, 1.5D));
        helper.assertTrue(spawned instanceof CoreCraftEntity,
            "bear uses the generic CoreCraft runtime");
        CoreCraftEntity entity = (CoreCraftEntity) spawned;

        var honeycomb = BedrockEntityEventRuntime.execute(entity, JsonParser.parseString(
            "{\\"queue_command\\":{\\"command\\":\\"replaceitem entity @s slot.weapon.mainhand 0 honeycomb\\"}}"));
        helper.assertTrue(honeycomb.appliedOperations() == 1 && honeycomb.unsupportedOperations() == 0,
            "valid self main-hand replacement is applied");
        helper.assertTrue(entity.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.HONEYCOMB),
            "replacement resolves the vanilla honeycomb item");

        var salmon = BedrockEntityEventRuntime.execute(entity, JsonParser.parseString(
            "{\\"queue_command\\":{\\"command\\":\\"replaceitem entity @s slot.weapon.mainhand 0 salmon\\"}}"));
        helper.assertTrue(salmon.appliedOperations() == 1 && entity.getMainHandItem().is(Items.SALMON),
            "a subsequent replacement overwrites the existing main-hand item");

        var clear = BedrockEntityEventRuntime.execute(entity, JsonParser.parseString(
            "{\\"queue_command\\":{\\"command\\":\\"replaceitem entity @s slot.weapon.mainhand 0 air\\"}}"));
        helper.assertTrue(clear.appliedOperations() == 1 && entity.getMainHandItem().isEmpty(),
            "air clears the main-hand slot");

        var unsupported = BedrockEntityEventRuntime.execute(entity, JsonParser.parseString(
            "{\\"queue_command\\":{\\"command\\":\\"replaceitem entity @p slot.weapon.mainhand 0 honeycomb\\"}}"));
        helper.assertTrue(unsupported.appliedOperations() == 0 && unsupported.unsupportedOperations() == 1,
            "non-self selectors remain unsupported");
        helper.assertTrue(entity.getMainHandItem().isEmpty(),
            "rejected commands do not mutate equipment");
        helper.succeed();
    }
}
