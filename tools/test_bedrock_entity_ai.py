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


class OptionalIntegrationBoundaryTests(unittest.TestCase):
    def test_optional_api_references_are_isolated_to_compat_bridges(self):
        for loader in LOADERS:
            source_root = ROOT / loader / "src/main/java"
            java_sources = {
                path.relative_to(source_root): path.read_text(encoding="utf-8")
                for path in source_root.rglob("*.java")
            }
            fancy_references = [
                path for path, source in java_sources.items()
                if "net.mcexpanded.fancytabsections" in source
            ]
            ftb_references = [
                path for path, source in java_sources.items()
                if "dev.ftb.mods.ftbquests" in source
            ]
            self.assertEqual(
                set(fancy_references),
                {
                    Path("dev/theosis/corecraft/compat/FancyTabIntegration.java"),
                    Path("dev/theosis/corecraft/tabs/CoreCraftSection.java"),
                },
                "Fancy Tab Sections API references must stay in its isolated adapter surface",
            )
            self.assertEqual(
                ftb_references,
                [Path("dev/theosis/corecraft/compat/FtbQuestsBridge.java")],
                "FTB Quests API class names must stay in its reflective bridge",
            )

            core = java_sources[Path("dev/theosis/corecraft/CoreCraftMod.java")]
            fancy_bridge = java_sources[Path("dev/theosis/corecraft/compat/FancyTabIntegration.java")]
            fancy_section = java_sources[Path("dev/theosis/corecraft/tabs/CoreCraftSection.java")]
            ftb_bridge = java_sources[Path("dev/theosis/corecraft/compat/FtbQuestsBridge.java")]
            self.assertIn('isLoaded("fancytabsections")', core)
            self.assertIn("catch (LinkageError | RuntimeException", core)
            self.assertIn("FancyTabSections.addSection", fancy_bridge)
            self.assertIn("new CoreCraftSection()", fancy_bridge)
            self.assertIn("extends SectionColored", fancy_section)
            self.assertIn("Class.forName(name, false", ftb_bridge)
            self.assertIn("ClassNotFoundException | LinkageError", ftb_bridge)
            self.assertNotIn("import dev.ftb.mods.ftbquests", ftb_bridge)


if __name__ == "__main__":
    unittest.main()
