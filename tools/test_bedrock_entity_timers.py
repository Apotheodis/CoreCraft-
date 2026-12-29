import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOADERS = ("forge-1.20.1", "neoforge-1.21.1")


class BedrockEntityTimerTests(unittest.TestCase):
    def test_timer_filter_adapter_is_identical_across_loaders(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityTimerRuntime.java")
        sources = [(ROOT / loader / relative).read_text(encoding="utf-8") for loader in LOADERS]
        self.assertEqual(sources[0], sources[1])
        source = sources[0]
        self.assertIn("JsonElement filters", source)
        self.assertIn('filters = eventObject.get("filters")', source)
        self.assertIn('action.add("filters", filters.deepCopy())', source)
        self.assertIn('action.add("trigger", trigger)', source)
        self.assertIn("BedrockEntityEventRuntime.execute(entity, action)", source)

    def test_loader_gametests_cover_conditional_timer_filter_outcomes(self):
        relative = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityTimerGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / relative).read_text(encoding="utf-8")
            self.assertIn("conditionalTimerEventUsesBedrockFilters", source)
            self.assertIn('"has_target"', source)
            self.assertIn('"target_distance"', source)
            self.assertIn('"all_of"', source)


if __name__ == "__main__":
    unittest.main()
