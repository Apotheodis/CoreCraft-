#!/usr/bin/env python3
"""Regression tests for the per-entity Bedrock event-action coverage report."""
from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_entity_event_coverage as coverage  # noqa: E402


class EventActionCoverageTests(unittest.TestCase):
    def test_report_groups_action_nodes_by_entity_deterministically(self):
        index = {
            "entities": [
                {
                    "bedrock_identifier": "cc:zombie",
                    "behavior_file": "entities/zombie.json",
                    "event_names": ["start", "stop"],
                    "event_action_counts": {"trigger": 2, "add": 1},
                },
                {
                    "bedrock_identifier": "cc:bat",
                    "behavior_file": "entities/bat.json",
                    "event_names": ["attack"],
                    "event_action_counts": {"trigger": 1, "sequence": 1},
                },
                {
                    "bedrock_identifier": "cc:empty",
                    "event_names": [],
                    "event_action_counts": {},
                },
            ]
        }

        report = coverage.build_report(index)

        self.assertEqual(report["source_entity_count"], 3)
        self.assertEqual(report["entities_with_events"], 2)
        self.assertEqual(report["event_action_type_count"], 3)
        self.assertEqual(report["total_event_action_nodes"], 5)
        self.assertEqual(
            [item["action"] for item in report["actions"]],
            ["add", "sequence", "trigger"],
        )
        trigger = report["actions"][2]
        self.assertEqual(trigger["entity_count"], 2)
        self.assertEqual(trigger["total_nodes"], 3)
        self.assertEqual(
            [item["bedrock_identifier"] for item in trigger["entities"]],
            ["cc:bat", "cc:zombie"],
        )

    def test_invalid_counts_and_malformed_entities_are_ignored(self):
        report = coverage.build_report({
            "entities": [
                None,
                {
                    "bedrock_identifier": "cc:mob",
                    "event_names": "not-a-list",
                    "event_action_counts": {
                        "add": 2,
                        "remove": 0,
                        "bad": -1,
                        "bool_is_not_a_count": True,
                        "invalid": "3",
                    },
                },
            ]
        })
        self.assertEqual(report["entities_with_events"], 0)
        self.assertEqual(report["total_event_action_nodes"], 2)
        self.assertEqual(report["actions"][0]["action"], "add")

    def test_rejects_invalid_index_shapes(self):
        with self.assertRaises(ValueError):
            coverage.build_report([])
        with self.assertRaises(ValueError):
            coverage.build_report({"entities": {}})


if __name__ == "__main__":
    unittest.main()
