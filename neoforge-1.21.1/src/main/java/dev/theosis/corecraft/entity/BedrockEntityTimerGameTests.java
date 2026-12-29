package dev.theosis.corecraft.entity;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Regression tests for source-backed Bedrock entity timers. */
@GameTestHolder("corecraft")
public final class BedrockEntityTimerGameTests {
    private BedrockEntityTimerGameTests() {}

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 100)
    public static void groupTimerDispatchesItsBedrockEvent(GameTestHelper helper) {
        ResourceLocation bearId = ResourceLocation.tryParse("corecraft:bear");
        helper.assertTrue(bearId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(bearId),
            "source bear entity type is registered");
        var spawned = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(bearId),
            new Vec3(1.5D, 1.0D, 1.5D));
        helper.assertTrue(spawned instanceof CoreCraftEntity,
            "bear uses the generic CoreCraft runtime");
        CoreCraftEntity bear = (CoreCraftEntity) spawned;
        bear.setItemSlot(EquipmentSlot.MAINHAND, Items.HONEYCOMB.getDefaultInstance());
        helper.assertTrue(bear.addBedrockComponentGroup("cc:is_eating"),
            "eating group activates its source timer");
        helper.assertTrue(bear.getBedrockTimerState().containsKey("cc:is_eating"),
            "active group timer is tracked");

        helper.runAfterDelay(61, () -> {
            helper.assertTrue(!bear.hasBedrockComponentGroup("cc:is_eating"),
                "timer event removes the eating group");
            helper.assertTrue(bear.hasBedrockComponentGroup("cc:tamed"),
                "timer event applies the source tamed group");
            helper.assertTrue(bear.getMainHandItem().isEmpty(),
                "timer event executes the source main-hand clear command");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 100)
    public static void removingTimerGroupCancelsItsPendingEvent(GameTestHelper helper) {
        ResourceLocation bearId = ResourceLocation.tryParse("corecraft:bear");
        var spawned = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(bearId),
            new Vec3(1.5D, 1.0D, 1.5D));
        CoreCraftEntity bear = (CoreCraftEntity) spawned;
        bear.setItemSlot(EquipmentSlot.MAINHAND, Items.HONEYCOMB.getDefaultInstance());
        bear.addBedrockComponentGroup("cc:is_eating");
        helper.assertTrue(bear.removeBedrockComponentGroup("cc:is_eating"),
            "removing the active timer group succeeds");
        helper.assertTrue(!bear.getBedrockTimerState().containsKey("cc:is_eating"),
            "removing a group cancels its timer state");

        helper.runAfterDelay(61, () -> {
            helper.assertTrue(!bear.hasBedrockComponentGroup("cc:tamed"),
                "cancelled timer does not dispatch its event");
            helper.assertTrue(bear.getMainHandItem().is(Items.HONEYCOMB),
                "cancelled timer does not run its queued command");
            helper.succeed();
        });
    }
}
