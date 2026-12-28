import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOADERS = ("forge-1.20.1", "neoforge-1.21.1")
EXPECTED = {
    "copper_battle_axe": "bettercombat:heavy_axe",
    "diamond_battle_axe": "bettercombat:heavy_axe",
    "golden_battle_axe": "bettercombat:heavy_axe",
    "iron_battle_axe": "bettercombat:heavy_axe",
    "netherite_battle_axe": "bettercombat:heavy_axe",
    "stone_battle_axe": "bettercombat:heavy_axe",
    "wooden_battle_axe": "bettercombat:heavy_axe",
    "stormbreaker": "bettercombat:heavy_axe",
    "copper_javelin": "bettercombat:spear",
    "diamond_javelin": "bettercombat:spear",
    "golden_javelin": "bettercombat:spear",
    "iron_javelin": "bettercombat:spear",
    "netherite_javelin": "bettercombat:spear",
    "poison_javelin": "bettercombat:spear",
    "stone_javelin": "bettercombat:spear",
    "wooden_javelin": "bettercombat:spear",
    "copper_scythe": "bettercombat:scythe",
    "diamond_scythe": "bettercombat:scythe",
    "golden_scythe": "bettercombat:scythe",
    "iron_scythe": "bettercombat:scythe",
    "netherite_scythe": "bettercombat:scythe",
    "soul_scythe": "bettercombat:scythe",
    "soul_scythe_charged": "bettercombat:scythe",
    "stone_scythe": "bettercombat:scythe",
    "wooden_scythe": "bettercombat:scythe",
    "pharaoh_staff": "bettercombat:staff",
    "siren_staff": "bettercombat:staff",
    "voidshard_staff": "bettercombat:staff",
    "fire_sword": "bettercombat:claymore",
}

class BetterCombatCompatibilityTests(unittest.TestCase):
    def test_both_loader_resource_sets_are_complete_and_identical(self):
        resource_sets = []
        for loader in LOADERS:
            directory = ROOT / loader / "src/main/resources/data/corecraft/weapon_attributes"
            self.assertTrue(directory.is_dir(), f"{loader}: missing Better Combat resource directory")
            resources = {}
            for path in sorted(directory.glob("*.json")):
                with path.open(encoding="utf-8") as stream:
                    data = json.load(stream)
                self.assertEqual(set(data), {"parent"}, f"{loader}/{path.name}: unexpected resource shape")
                self.assertIsInstance(data["parent"], str)
                resources[path.stem] = data["parent"]
            self.assertEqual(resources, EXPECTED, f"{loader}: weapon attributes differ from expected mapping")
            resource_sets.append(resources)
        self.assertEqual(resource_sets[0], resource_sets[1], "Forge and NeoForge compatibility resources must match")

    def test_every_catalog_weapon_has_a_compatibility_definition(self):
        catalog_path = ROOT / "data/identifiers.json"
        with catalog_path.open(encoding="utf-8") as stream:
            catalog = json.load(stream)
        catalog_weapon_ids = {
            item["id"] for item in catalog.get("items", [])
            if item.get("weapon")
        }
        self.assertEqual(
            catalog_weapon_ids,
            set(EXPECTED),
            "Every catalog item marked as a weapon must have a Better Combat mapping",
        )

    def test_all_parent_presets_are_supported_weapon_families(self):
        supported_presets = {
            "bettercombat:heavy_axe",
            "bettercombat:spear",
            "bettercombat:scythe",
            "bettercombat:staff",
            "bettercombat:claymore",
        }
        self.assertTrue(set(EXPECTED.values()).issubset(supported_presets))

    def test_weapon_attribute_ids_are_valid_resource_locations(self):
        for item_id, preset in EXPECTED.items():
            self.assertRegex(item_id, r"^[a-z0-9_]+$")
            self.assertRegex(preset, r"^bettercombat:[a-z0-9_]+$")

if __name__ == "__main__":
    unittest.main()
