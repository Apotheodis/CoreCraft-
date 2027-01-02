import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOADERS = ("forge-1.20.1", "neoforge-1.21.1")


class GenericBedrockAiTests(unittest.TestCase):
    def test_generic_ai_adapter_is_identical_across_loaders(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        sources = [(ROOT / loader / relative).read_text(encoding="utf-8") for loader in LOADERS]
        self.assertEqual(sources[0], sources[1])
        source = sources[0]
        for behavior in (
            "minecraft:behavior.float",
            "minecraft:behavior.look_at_player",
            "minecraft:behavior.random_look_around",
            "minecraft:behavior.random_stroll",
            "minecraft:behavior.panic",
            "minecraft:behavior.hurt_by_target",
            "minecraft:behavior.nearest_attackable_target",
            "minecraft:behavior.avoid_mob_type",
            "minecraft:behavior.melee_attack",
            "minecraft:behavior.tempt",
        ):
            self.assertIn(behavior, source)
        self.assertIn("rebuildBedrockGoals();", source)
        self.assertIn("getRootComponentKeys(entityId)", source)
        self.assertIn("matchesBedrockTargetTypes", source)
        self.assertIn("FilteredHurtByTargetGoal", source)

    def test_move_indoors_adapter_is_identical_and_registered_from_source(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        sources = [(ROOT / loader / relative).read_text(encoding="utf-8") for loader in LOADERS]
        self.assertEqual(sources[0], sources[1])
        source = sources[0]
        self.assertIn('"minecraft:behavior.move_indoors"', source)
        self.assertIn("BedrockMoveIndoorsGoal", source)
        self.assertIn("isSafeIndoorPosition", source)
        self.assertIn("INDOOR_SEARCH_HORIZONTAL_RADIUS", source)
        self.assertIn("timeout_cooldown", source)
        self.assertIn("isSafeIndoorPosition(pathEnd)", source)
        self.assertIn("lastSelectedDestination = pathEnd.immutable()", source)
        self.assertIn("lastSelectedDestination = null", source)
        self.assertIn('lastSelectedPathEnd = "none"', source)
        self.assertIn("unsafePathEndpoints", source)

    def test_go_home_path_accuracy_respects_source_goal_radius(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        sources = [(ROOT / loader / relative).read_text(encoding="utf-8") for loader in LOADERS]
        self.assertEqual(sources[0], sources[1])
        source = sources[0]
        self.assertIn("private int homePathAccuracy()", source)
        self.assertIn("Math.ceil(Math.sqrt(this.goalRadiusSqr))", source)
        self.assertEqual(source.count("createPath(home, homePathAccuracy())"), 2)
        self.assertNotIn("createPath(home, 0)", source)

    def test_move_indoors_gametest_covers_navigation_and_arrival_on_both_loaders(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntityAiGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / relative).read_text(encoding="utf-8")
            self.assertIn("moveIndoorsFindsAndReachesNearbyCoveredPosition", source)
            self.assertIn("the NPC starts outdoors", source)
            self.assertIn("the NPC reaches a covered position using a reachable path", source)

    def test_move_indoors_fixture_uses_source_entity_and_loaded_floor(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntityAiGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / relative).read_text(encoding="utf-8")
            marker = "public static void moveIndoorsFindsAndReachesNearbyCoveredPosition"
            self.assertIn(marker, source)
            test_body = source.split(marker, 1)[1].split("\n    @PrefixGameTestTemplate", 1)[0]
            self.assertIn('"corecraft:quest_master_adventure"', test_body)
            self.assertIn("outdoorStart.below()", test_body)
            self.assertIn("getMaxBuildHeight()", test_body)
            self.assertIn("the expected interior stand position is actually covered", test_body)
            self.assertIn("the NPC starts outdoors", test_body)

    def test_bedrock_event_runtime_accepts_persisted_advanced_villager_subjects(self):
        interface_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventSubject.java")
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        villager_path = Path("src/main/java/dev/theosis/corecraft/entity/AdvancedVillager.java")
        core_path = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        interfaces = [(ROOT / loader / interface_path).read_text(encoding="utf-8") for loader in LOADERS]
        runtimes = [(ROOT / loader / runtime_path).read_text(encoding="utf-8") for loader in LOADERS]
        villagers = [(ROOT / loader / villager_path).read_text(encoding="utf-8") for loader in LOADERS]
        cores = [(ROOT / loader / core_path).read_text(encoding="utf-8") for loader in LOADERS]
        self.assertEqual(interfaces[0], interfaces[1])
        self.assertEqual(runtimes[0], runtimes[1])
        self.assertEqual(villagers[0], villagers[1])
        self.assertEqual(cores[0], cores[1])
        self.assertIn("interface BedrockEntityEventSubject", interfaces[0])
        self.assertIn("execute(BedrockEntityEventSubject entity", runtimes[0])
        self.assertIn("applyGroups(BedrockEntityEventSubject entity", runtimes[0])
        self.assertIn("implements BedrockVariantSubject, BedrockFamilySubject, BedrockEntityEventSubject", villagers[0])
        self.assertIn("CoreCraftBedrockProperties", villagers[0])
        self.assertIn("BedrockEntityEventSubject", cores[0])

    def test_advanced_villager_event_gametest_covers_group_properties_and_nbt(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntityAiGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / relative).read_text(encoding="utf-8")
            self.assertIn("advancedVillagerExecutesAndPersistsBedrockGroupAndPropertyEvents", source)
            self.assertIn("minecraft:celebrate", source)
            self.assertIn("source event properties survive entity save/load", source)

    def test_target_filters_support_vanilla_family_aliases(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        sources = [(ROOT / loader / relative).read_text(encoding="utf-8") for loader in LOADERS]
        self.assertEqual(sources[0], sources[1])
        self.assertIn("static FilterResult evaluateFilters", sources[0])
        self.assertIn("getEntityFamilies(filterSubject)", sources[0])
        self.assertIn('families.add("animal")', sources[0])
        self.assertIn('families.add("monster")', sources[0])

    def test_loader_gametests_cover_common_bear_ai_goals(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntityAiGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / relative).read_text(encoding="utf-8")
            self.assertIn("bearRegistersItsCommonBedrockAiGoals", source)
            self.assertIn("FloatGoal.class", source)
            self.assertIn("LookAtPlayerGoal.class", source)
            self.assertIn("TemptGoal.class", source)
            self.assertIn("nearestAttackableTargetUsesSourceFamilyFilters", source)
            self.assertIn("avoidMobTypeUsesSourceFilters", source)
            self.assertIn("hurtByTargetHonorsSourceEntityFilters", source)
            self.assertIn("AvoidEntityGoal.class", source)


    def test_indoor_navigation_uses_near_target_path_and_validates_endpoint(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        sources = [(ROOT / loader / relative).read_text(encoding="utf-8") for loader in LOADERS]
        self.assertEqual(sources[0], sources[1])
        for source in sources:
            self.assertIn("createPath(candidate, 1)", source)
            self.assertIn("isSafeIndoorPosition(pathEnd)", source)
            self.assertIn("pathEnd.distManhattan(candidate) > 2", source)


if __name__ == "__main__":
    unittest.main()
