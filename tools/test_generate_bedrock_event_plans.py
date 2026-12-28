import unittest

from generate_bedrock_event_plans import build_plan, compile_action


class BedrockEventPlanTests(unittest.TestCase):
    def test_preserves_sequence_order(self):
        action = compile_action({"sequence": [{"add": {"component_groups": ["a"]}},
                                               {"remove": {"component_groups": ["b"]}}]})
        self.assertEqual(action["kind"], "sequence")
        self.assertEqual([x["operation"] for x in action["children"]], ["add", "remove"])

    def test_filters_gate_the_whole_action(self):
        action = compile_action({"add": {"component_groups": ["archer"]},
                                 "filters": {"test": "has_equipment", "value": "minecraft:bow"}})
        self.assertEqual(action["kind"], "conditional")
        self.assertEqual(action["filters"]["test"], "has_equipment")
        self.assertEqual(action["action"]["operation"], "add")

    def test_nested_filter_inside_sequence_is_preserved(self):
        action = compile_action({"sequence": [
            {"remove": {"component_groups": ["unarmed"]}},
            {"add": {"component_groups": ["archer"]},
             "filters": {"test": "has_equipment", "value": "minecraft:bow"}},
        ]})
        conditional = action["children"][1]
        self.assertEqual(conditional["kind"], "conditional")
        self.assertEqual(conditional["action"]["operation"], "add")

    def test_build_plan_validates_schema_and_indexes_java_ids(self):
        plan = build_plan({"schema_version": 2, "entities": [{
            "bedrock_identifier": "cc:test", "java_id": "corecraft:test",
            "event_data": {"spawn": {"set_property": {"test:ready": True}}},
            "component_group_data": {"adult": {"minecraft:scale": {"value": 1.0}}},
        }]})
        self.assertEqual(plan["event_count"], 1)
        self.assertEqual(plan["entities"][0]["java_id"], "corecraft:test")
        self.assertEqual(plan["entities"][0]["events"][0]["action"]["operation"], "set_property")

    def test_runtime_boundary_reports_supported_attribute_adapters(self):
        plan = build_plan({"schema_version": 2, "entities": []})
        implemented = plan["runtime_boundary"]["implemented_by_this_plan"]
        unsupported = plan["runtime_boundary"]["not_executed_here"]
        self.assertIn("health, movement and attack vanilla-attribute adapters", implemented)
        self.assertTrue(any("AI, effects and collision" in item for item in unsupported))

    def test_rejects_unknown_index_schema(self):
        with self.assertRaises(ValueError):
            build_plan({"schema_version": 1, "entities": []})


if __name__ == "__main__":
    unittest.main()
