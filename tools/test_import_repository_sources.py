#!/usr/bin/env python3
"""Regression tests for source-driven Bedrock entity behavior auditing."""
from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import import_repository_sources as source_audit  # noqa: E402


class EntityBehaviorAuditTests(unittest.TestCase):
    def test_behavior_payloads_preserve_root_components_groups_and_events(self):
        source = {
            "description": {"identifier": "cc:guard"},
            "components": {
                "minecraft:behavior.melee_attack": {"priority": 3, "speed_multiplier": 1.1},
                "minecraft:health": {"value": 30, "max": 30},
            },
            "component_groups": {
                "archer": {
                    "components": {
                        "minecraft:shooter": {"def": "cc:guard_arrow"},
                        "minecraft:behavior.ranged_attack": {"priority": 2},
                    }
                },
                "unarmed": {"components": {"minecraft:attack": {"damage": 1}}},
            },
            "events": {
                "become_archer": {
                    "remove": {"component_groups": ["unarmed"]},
                    "add": {"component_groups": ["archer"]},
                },
                "start_patrol": {
                    "sequence": [
                        {"add": {"component_groups": ["patrol"]}},
                        {"trigger": {"event": "patrol_started"}},
                    ]
                },
            },
        }

        result = source_audit.behavior_payloads({"minecraft:entity": source})

        self.assertEqual(
            result["root_components"],
            source["components"],
            "root component values must be retained exactly",
        )
        self.assertEqual(
            result["component_group_keys"],
            {
                "archer": ["minecraft:behavior.ranged_attack", "minecraft:shooter"],
                "unarmed": ["minecraft:attack"],
            },
        )
        self.assertEqual(
            result["component_group_components"],
            {name: group["components"] for name, group in source["component_groups"].items()},
        )
        self.assertEqual(result["events"], source["events"])
        self.assertEqual(result["event_action_counts"], {
            "add": 2,
            "remove": 1,
            "sequence": 1,
            "trigger": 1,
        })

    def test_behavior_payloads_handles_absent_or_malformed_sections(self):
        result = source_audit.behavior_payloads({
            "components": [],
            "component_groups": None,
            "events": "not-an-object",
        })
        self.assertEqual(result["root_components"], {})
        self.assertEqual(result["component_group_keys"], {})
        self.assertEqual(result["component_group_components"], {})
        self.assertEqual(result["events"], {})
        self.assertEqual(result["event_action_counts"], {})

    def test_event_action_counter_walks_nested_sequence_and_lists(self):
        counts = source_audit.Counter()
        source_audit.count_event_actions({
            "sequence": [
                {"add": {"component_groups": ["one"]}},
                {"randomize": [{"trigger": {"event": "a"}}, {"remove": {"component_groups": ["one"]}}]},
            ]
        }, counts)
        self.assertEqual(dict(counts), {
            "sequence": 1,
            "add": 1,
            "randomize": 1,
            "trigger": 1,
            "remove": 1,
        })


if __name__ == "__main__":
    unittest.main()
