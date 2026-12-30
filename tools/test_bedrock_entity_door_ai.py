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

    def test_removing_a_component_group_rebuilds_source_ai(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        for loader in LOADERS:
            source = (ROOT / loader / relative).read_text(encoding="utf-8")
            start = source.index("public final boolean removeBedrockComponentGroup")
            end = source.index("public final boolean hasBedrockComponentGroup", start)
            method = source[start:end]
            self.assertIn("BedrockEntityTimerRuntime.onGroupRemoved(this, key);", method)
            self.assertIn("refreshBedrockComponentAttributes();", method)
            self.assertIn("rebuildBedrockGoals();", method)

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
