"""Tests for optional Better Combat weapon-attribute resource generation."""
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_bedrock_entity_assets as exporter  # noqa: E402


class BetterCombatWeaponAttributeTests(unittest.TestCase):
    def test_generates_optional_parent_profiles_for_corecraft_weapons(self):
        catalog = {
            "items": [
                {"id": "spear_of_dawn", "bedrock_identifier": "cc:spear_of_dawn", "weapon": "lunge"},
                {"id": "javelin_iron", "bedrock_identifier": "cc:javelin_iron", "weapon": "lunge"},
                {"id": "battle_axe", "bedrock_identifier": "cc:battle_axe", "weapon": "heavy"},
                {"id": "stormbreaker", "bedrock_identifier": "cc:stormbreaker", "weapon": "heavy"},
                {"id": "war_hammer", "bedrock_identifier": "cc:war_hammer", "weapon": "heavy"},
                {"id": "fire_sword", "bedrock_identifier": "cc:fire_sword", "weapon": "heavy"},
                {"id": "ice_sword", "bedrock_identifier": "cc:ice_sword", "weapon": "heavy"},
                {"id": "battle_staff", "bedrock_identifier": "cc:battle_staff", "weapon": "heavy"},
                {"id": "reaper_scythe", "bedrock_identifier": "cc:reaper_scythe", "weapon": "sweep"},
                {"id": "greatsword", "bedrock_identifier": "cc:greatsword", "weapon": "heavy"},
                {"id": "ordinary_food", "bedrock_identifier": "cc:ordinary_food", "weapon": None},
            ],
        }

        with tempfile.TemporaryDirectory(prefix="corecraft-bettercombat-") as temp:
            output = Path(temp)
            report = exporter.export_better_combat_weapon_attributes(catalog, output)
            manifest_path = output / report["manifest_resource"]
            manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
            entries = {entry["id"]: entry for entry in manifest["items"]}

            expected = {
                "spear_of_dawn": "bettercombat:spear",
                "javelin_iron": "bettercombat:spear",
                "battle_axe": "bettercombat:heavy_axe",
                "stormbreaker": "bettercombat:heavy_axe",
                "war_hammer": "bettercombat:hammer",
                "fire_sword": "bettercombat:sword",
                "ice_sword": "bettercombat:sword",
                "battle_staff": "bettercombat:battlestaff",
                "reaper_scythe": "bettercombat:scythe",
                "greatsword": "bettercombat:claymore",
            }
            self.assertEqual(report["weapon_items"], len(expected))
            self.assertEqual(set(entries), set(expected))
            self.assertTrue(manifest["optional_dependency"])

            for item_id, parent in expected.items():
                resource = output / "data/corecraft/weapon_attributes" / f"{item_id}.json"
                self.assertTrue(resource.is_file(), item_id)
                self.assertEqual(
                    json.loads(resource.read_text(encoding="utf-8")),
                    {"parent": parent},
                )
                self.assertEqual(entries[item_id]["parent"], parent)
                self.assertIn(item_id, entries[item_id]["resource"])

            self.assertFalse(
                (output / "data/corecraft/weapon_attributes/ordinary_food.json").exists()
            )

    def test_mirrors_runtime_weapon_classification_and_defaults_unmapped_weapon_to_sword(self):
        self.assertEqual(
            exporter.classify_better_combat_weapon({"id": "greatsword", "weapon": None}),
            "claymore",
        )
        self.assertEqual(
            exporter.classify_better_combat_weapon({"id": "unknown_heavy_weapon", "weapon": "heavy"}),
            "sword",
        )
        self.assertIsNone(
            exporter.classify_better_combat_weapon({"id": "unrelated_item", "weapon": None})
        )

    def test_rejects_unsafe_and_duplicate_item_paths(self):
        with tempfile.TemporaryDirectory(prefix="corecraft-bettercombat-invalid-") as temp:
            output = Path(temp)
            with self.assertRaises(ValueError):
                exporter.export_better_combat_weapon_attributes(
                    {"items": [{"id": "../escape", "weapon": "heavy"}]}, output
                )
            with self.assertRaises(ValueError):
                exporter.export_better_combat_weapon_attributes(
                    {"items": [
                        {"id": "battle_axe", "weapon": "heavy"},
                        {"id": "battle_axe", "weapon": "heavy"},
                    ]},
                    output,
                )


if __name__ == "__main__":
    unittest.main()
