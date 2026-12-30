package dev.theosis.corecraft.entity;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Runtime checks for source-backed door navigation and component-group AI lifecycle. */
@GameTestHolder("corecraft")
public final class CoreCraftEntityNavigationGameTests {
    private CoreCraftEntityNavigationGameTests() {}

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void openDoorBehaviorUsesSourceNavigationSettings(GameTestHelper helper) {
        ResourceLocation npcId = ResourceLocation.tryParse("corecraft:adventure_1_1_quest_npc");
        CoreCraftEntity npc = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(npcId), new Vec3(1.5D, 1.0D, 1.5D));

        helper.assertTrue(npc.hasBedrockGoal(OpenDoorGoal.class),
            "the source open_door behavior registers its Java goal");
        helper.assertTrue(npc.getNavigation() instanceof GroundPathNavigation,
            "the generic ground entity retains ground path navigation");
        GroundPathNavigation navigation = (GroundPathNavigation) npc.getNavigation();
        helper.assertTrue(navigation.canOpenDoors(),
            "the source navigation component enables opening doors");
        helper.assertTrue(navigation.canPassDoors(),
            "the source navigation component enables passing through doors");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void componentGroupRemovalRemovesSourceGoals(GameTestHelper helper) {
        ResourceLocation bearId = ResourceLocation.tryParse("corecraft:bear");
        CoreCraftEntity bear = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(bearId), new Vec3(1.5D, 1.0D, 1.5D));

        helper.assertTrue(bear.addBedrockComponentGroup("cc:normal_targeting"),
            "the source targeting group activates");
        helper.assertTrue(bear.hasBedrockGoal(NearestAttackableTargetGoal.class),
            "the active group registers its nearest-target goal");
        helper.assertTrue(bear.removeBedrockComponentGroup("cc:normal_targeting"),
            "the source targeting group is removed");
        helper.assertTrue(!bear.hasBedrockGoal(NearestAttackableTargetGoal.class),
            "removing the group removes the no-longer-active goal");
        helper.succeed();
    }
}
