import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOADERS = ("forge-1.20.1", "neoforge-1.21.1")


class GenericBedrockDoorAiTests(unittest.TestCase):
    def test_door_navigation_adapter_is_identical_across_loaders(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        sources = [(ROOT / loader / relative).read_text(encoding="utf-8") for loader in LOADERS]
        self.assertEqual(sources[0], sources[1])
        source = sources[0]
        for marker in (
            "configureBedrockNavigation(entityId)",
            "minecraft:navigation.walk",
            "minecraft:behavior.open_door",
            "GroundPathNavigation",
            "setCanOpenDoors",
            "setCanPassDoors",
            "OpenDoorGoal",
            "close_door_after",
        ):
            self.assertIn(marker, source)

    def test_component_group_changes_refresh_navigation_but_defer_goal_rebuild(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        for loader in LOADERS:
            source = (ROOT / loader / relative).read_text(encoding="utf-8")
            add_start = source.index("public final boolean addBedrockComponentGroup")
            add_end = source.index("public final boolean removeBedrockComponentGroup", add_start)
            add_method = source[add_start:add_end]
            remove_start = add_end
            remove_end = source.index("public final boolean hasBedrockComponentGroup", remove_start)
            remove_method = source[remove_start:remove_end]

            for method in (add_method, remove_method):
                self.assertIn("this.bedrockGoalsDirty = true;", method)
                self.assertIn("if (!this.bedrockAiTicking) {", method)
                self.assertIn("configureBedrockNavigation(getBedrockEntityId());", method)
                self.assertNotIn("rebuildBedrockGoals();", method)

            self.assertIn("BedrockEntityTimerRuntime.onGroupRemoved(this, key);", remove_method)
            self.assertIn("refreshBedrockComponentAttributes();", remove_method)

            tick_start = source.index("public void tick()")
            tick_end = source.index("final String getBedrockEntityId()", tick_start)
            tick = source[tick_start:tick_end]
            self.assertIn("this.bedrockAiTicking = true;", tick)
            self.assertIn("if (this.bedrockGoalsDirty) rebuildBedrockGoals();", tick)

            goal_probe = source.index("final boolean hasBedrockGoal")
            self.assertIn("this.bedrockGoalsDirty && !this.bedrockAiTicking",
                          source[goal_probe:goal_probe + 260])

    def test_loader_gametests_cover_navigation_and_group_removal(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntityNavigationGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / relative).read_text(encoding="utf-8")
            self.assertIn("openDoorBehaviorUsesSourceNavigationSettings", source)
            self.assertIn("componentGroupRemovalRemovesSourceGoals", source)
            self.assertIn("OpenDoorGoal.class", source)
            self.assertIn("setCanOpenDoors", source) if "setCanOpenDoors" in source else self.assertIn("canOpenDoors()", source)


if __name__ == "__main__":
    unittest.main()
