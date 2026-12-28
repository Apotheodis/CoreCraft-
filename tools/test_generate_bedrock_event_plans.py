#!/usr/bin/env python3
"""Regression tests for the Bedrock entity event execution-plan compiler."""
from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_bedrock_event_plans as plans  # noqa: E402


class BedrockEventPlanTests(unittest.TestCase):
    def test_compiles_groups_events_and_nested_actions_losslessly(self):
        source = {
            "schema_version": 2,
            "entities": [{
                "bedrock_identifier": "cc:guard",
                "java_id": "guard",
                "behavior_file": "entities/guard.json",
                "entity_property_definitions": {
                    "cc:anger": {"type": "int", "default": 0, "range": [0, 3]},
                    "cc:mode": {"type": "enum", "default": "calm", "values": ["calm", "angry"]},
                },
                "root_component_data": {
                    "minecraft:health": {"value": 20},
                    "minecraft:type_family": {"family": ["guard", "monster"]},
                },
                "component_group_data": {
                    "cc:angry": {"minecraft:damage": {"value": 4}},
                    "cc:variant": {"minecraft:variant": {"value": 3}},
                },
                "event_data": {
                    "on_angry": {
                        "sequence": [
                            {"remove": {"component_groups": ["cc:calm"]}},
                            {"add": {"component_groups": ["cc:angry"]}},
                            {"set_property": {"cc:anger": "1"}},
                            {"play_sound": {"sound": "cc:roar"}},
                        ]
                    }
                },
            }],
        }
        plan = plans.build_plan(source)
        self.assertEqual(plan["event_count"], 1)
        self.assertEqual(plan["entities_with_events"], 1)
        entity = plan["entities"][0]
        self.assertEqual(entity["properties"], source["entities"][0]["entity_property_definitions"])
        self.assertEqual(entity["root_components"], source["entities"][0]["root_component_data"])
        self.assertEqual(entity["component_groups"][0]["name"], "cc:angry")
        event = entity["events"][0]
        self.assertEqual(event["name"], "on_angry")
        children = event["action"]["children"]
        self.assertEqual([node["operation"] for node in children], [
            "remove", "add", "set_property", "play_sound"
        ])
        self.assertEqual(children[0]["support"], "runtime_candidate")
        self.assertEqual(children[3]["support"], "adapter_required")
        self.assertEqual(event["source"], source["entities"][0]["event_data"]["on_angry"])

    def test_preserves_sequence_order_and_randomize_weights(self):
        action = plans.compile_action({
            "randomize": [
                {"weight": 2, "sequence": [{"add": {"component_groups": ["a"]}}]},
                {"weight": 5, "trigger": "cc:other"},
            ]
        })
        branches = action["branches"]
        self.assertEqual([branch["weight"] for branch in branches], [2, 5])
        self.assertEqual(branches[0]["source"]["weight"], 2)
        self.assertEqual(branches[1]["action"]["operation"], "trigger")
        self.assertEqual(branches[1]["action"]["support"], "runtime_candidate")

    def test_compiles_filters_as_guards_around_their_sibling_actions(self):
        source = {
            "filters": [
                {"test": "int_property", "domain": "cc:charge", "operator": ">=", "value": 2}
            ],
            "add": {"component_groups": ["cc:charged"]},
            "trigger": "cc:on_charged",
        }
        action = plans.compile_action(source)
        self.assertEqual(action["kind"], "conditional")
        self.assertEqual(action["filters"], source["filters"])
        self.assertEqual(action["source"], source)
        self.assertEqual(action["action"]["kind"], "sequence")
        children = action["action"]["children"]
        self.assertEqual([node["operation"] for node in children], ["add", "trigger"])
        self.assertEqual(children[1]["support"], "runtime_candidate")

    def test_filter_guards_wrap_sequence_and_randomize_branch_actions(self):
        sequence = plans.compile_action([
            {"filters": [{"test": "bool_property", "domain": "cc:enabled"}],
             "add": {"component_groups": ["cc:enabled"]}}
        ])
        self.assertEqual(sequence["kind"], "sequence")
        self.assertEqual(sequence["children"][0]["kind"], "conditional")
        self.assertEqual(sequence["children"][0]["action"]["operation"], "add")

        randomize = plans.compile_action({
            "randomize": [
                {"weight": 1, "filters": [{"test": "enum_property", "domain": "cc:mode", "value": "ranged"}],
                 "trigger": "cc:shoot"}
            ]
        })
        self.assertEqual(randomize["branches"][0]["action"]["kind"], "conditional")
        self.assertEqual(randomize["branches"][0]["action"]["action"]["operation"], "trigger")

    def test_sorts_entity_and_event_names_deterministically(self):
        plan = plans.build_plan({"schema_version": 2, "entities": [
            {"bedrock_identifier": "cc:z", "event_data": {"z": {}, "a": {}}},
            {"bedrock_identifier": "cc:a", "event_data": {}},
        ]})
        self.assertEqual([item["bedrock_identifier"] for item in plan["entities"]], ["cc:a", "cc:z"])
        self.assertEqual([item["name"] for item in plan["entities"][1]["events"]], ["a", "z"])

    def test_missing_property_definitions_compile_to_empty_map(self):
        plan = plans.build_plan({
            "schema_version": 2,
            "entities": [{"bedrock_identifier": "cc:empty", "java_id": "corecraft:empty"}],
        })
        self.assertEqual(plan["entities"][0]["properties"], {})
        self.assertEqual(plan["entities"][0]["root_components"], {})

    def test_rejects_wrong_index_schema_and_shape(self):
        with self.assertRaises(ValueError):
            plans.build_plan({"schema_version": 1, "entities": []})
        with self.assertRaises(ValueError):
            plans.build_plan({"schema_version": 2, "entities": {}})


if __name__ == "__main__":
    unittest.main()
