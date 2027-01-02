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
            "description": {
                "identifier": "cc:guard",
                "properties": {
                    "cc:shield": {"type": "int", "default": 3, "range": [0, 3]},
                    "cc:blocking": {"type": "bool", "default": False},
                    "cc:mode": {"type": "enum", "default": "melee", "values": ["melee", "ranged"]},
                },
            },
            "components": {
                "minecraft:behavior.melee_attack": {"priority": 3, "speed_multiplier": 1.1},
                "minecraft:health": {"value": 30, "max": 30},
            },
            "component_groups": {
                "archer": {
                    "minecraft:shooter": {"def": "cc:guard_arrow"},
                    "minecraft:behavior.ranged_attack": {"priority": 2},
                    "cc:shield_state": {"blocking": True},
                },
                "unarmed": {"minecraft:attack": {"damage": 1}},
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

        result = source_audit.behavior_payloads(source)

        self.assertEqual(
            result["root_components"],
            source["components"],
            "root component values must be retained exactly",
        )
        self.assertEqual(
            result["entity_property_definitions"],
            source["description"]["properties"],
            "entity property declarations and typed defaults must be retained exactly",
        )
        self.assertEqual(
            result["component_group_keys"],
            {
                "archer": ["cc:shield_state", "minecraft:behavior.ranged_attack", "minecraft:shooter"],
                "unarmed": ["minecraft:attack"],
            },
        )
        self.assertEqual(
            result["component_group_components"],
            source["component_groups"],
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
            "description": {"properties": ["not-an-object"]},
            "components": [],
            "component_groups": None,
            "events": "not-an-object",
        })
        self.assertEqual(result["root_components"], {})
        self.assertEqual(result["entity_property_definitions"], {})
        self.assertEqual(result["component_group_keys"], {})
        self.assertEqual(result["component_group_components"], {})
        self.assertEqual(result["events"], {})
        self.assertEqual(result["event_action_counts"], {})

    def test_ai_goal_audit_preserves_root_and_component_group_source_payloads(self):
        root = {
            "minecraft:behavior.move_indoors": {
                "priority": 2,
                "speed_multiplier": 0.8,
                "timeout_cooldown": 8,
            },
            "minecraft:behavior.random_stroll": {"priority": 5},
        }
        groups = {
            "night": {
                "minecraft:behavior.move_outdoors": {
                    "priority": 4,
                    "search_count": 10,
                    "search_range": 15,
                },
            },
            "village": {
                "minecraft:behavior.move_towards_dwelling_restriction": {
                    "priority": 3,
                    "speed_multiplier": 1.0,
                },
            },
        }

        result = source_audit.collect_ai_goal_definitions(root, groups)

        self.assertEqual(result, [
            {
                "component": "minecraft:behavior.move_indoors",
                "scope": "root",
                "options": root["minecraft:behavior.move_indoors"],
            },
            {
                "component": "minecraft:behavior.move_outdoors",
                "scope": "component_group:night",
                "options": groups["night"]["minecraft:behavior.move_outdoors"],
            },
            {
                "component": "minecraft:behavior.move_towards_dwelling_restriction",
                "scope": "component_group:village",
                "options": groups["village"]["minecraft:behavior.move_towards_dwelling_restriction"],
            },
        ])

    def test_ai_goal_audit_preserves_home_and_dweller_components(self):
        home = {
            "home_block_list": ["minecraft:bed", "minecraft:bell"],
            "restriction_radius": 64,
            "restriction_type": "all",
        }
        dweller = {
            "dwelling_type": "village",
            "can_find_poi": True,
        }
        root = {
            "minecraft:home": home,
            "minecraft:dweller": dweller,
        }
        groups = {
            "night": {
                "minecraft:behavior.move_towards_home_restriction": {
                    "priority": 3,
                    "speed_multiplier": 0.6,
                },
            },
        }

        result = source_audit.collect_ai_goal_definitions(root, groups)

        self.assertEqual(result, [
            {"component": "minecraft:home", "scope": "root", "options": home},
            {"component": "minecraft:dweller", "scope": "root", "options": dweller},
            {
                "component": "minecraft:behavior.move_towards_home_restriction",
                "scope": "component_group:night",
                "options": groups["night"]["minecraft:behavior.move_towards_home_restriction"],
            },
        ])

    def test_ai_goal_audit_ignores_non_target_goals_and_malformed_sections(self):
        self.assertEqual(
            source_audit.collect_ai_goal_definitions(
                ["not-an-object"],
                {"bad": None},
            ),
            [],
        )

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
