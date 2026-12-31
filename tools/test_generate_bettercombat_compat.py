"""Audit source-backed Better Combat weapon profiles for both Java loaders."""
import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOG = ROOT / "forge-1.20.1/src/main/resources/data/corecraft/identifiers.json"
RESOURCE_DIRS = {
    "Forge 1.20.1": ROOT / "forge-1.20.1/src/main/resources/data/corecraft/weapon_attributes",
    "NeoForge 1.21.1": ROOT / "neoforge-1.21.1/src/main/resources/data/corecraft/weapon_attributes",
}
ARCHETYPES = {"sweep", "lunge", "heavy"}
PATH_MARKERS = (
    "spear", "javelin", "battle_axe", "hammer", "stormbreaker",
    "fire_sword", "ice_sword", "staff", "scythe", "greatsword",
)


def is_weapon(item):
    item_id = str(item.get("id", "")).lower().split(":", 1)[-1]
    if not item_id:
        return False
    archetype = str(item.get("weapon", "") or "").lower()
    if archetype in ARCHETYPES:
        return True
    if (
        item_id.endswith("_unusable")
        or "slingshot" in item_id
        or item_id.endswith("_bow")
        or "watering_can" in item_id
    ):
        return False
    return any(marker in item_id for marker in PATH_MARKERS)


class BetterCombatProfileAuditTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
        cls.weapons = [item for item in catalog.get("items", []) if is_weapon(item)]
        cls.weapon_ids = [str(item["id"]).lower().split(":", 1)[-1] for item in cls.weapons]

    def test_every_source_weapon_has_a_profile_for_both_loaders(self):
        self.assertTrue(self.weapon_ids, "source catalog must contain recognized weapons")
        self.assertEqual(len(self.weapon_ids), len(set(self.weapon_ids)), "source weapon IDs must be unique")

        for loader, directory in RESOURCE_DIRS.items():
            with self.subTest(loader=loader):
                for item_id in self.weapon_ids:
                    self.assertRegex(item_id, r"^[a-z0-9_./-]+$", item_id)
                    self.assertNotIn("..", item_id.split("/"), item_id)
                    path = directory / f"{item_id}.json"
                    self.assertTrue(path.is_file(), f"{loader} missing profile for {item_id}")
                    profile = json.loads(path.read_text(encoding="utf-8"))
                    parent = profile.get("parent")
                    self.assertIsInstance(parent, str, f"{loader}:{item_id} missing parent preset")
                    self.assertRegex(parent, r"^bettercombat:[a-z0-9_]+$", f"{loader}:{item_id} invalid parent")
        
    def test_forge_and_neoforge_profiles_have_identical_parent_assignments(self):
        for item_id in self.weapon_ids:
            forge = json.loads((RESOURCE_DIRS["Forge 1.20.1"] / f"{item_id}.json").read_text(encoding="utf-8"))
            neoforge = json.loads((RESOURCE_DIRS["NeoForge 1.21.1"] / f"{item_id}.json").read_text(encoding="utf-8"))
            self.assertEqual(forge, neoforge, f"loader profile mismatch for {item_id}")


if __name__ == "__main__":
    unittest.main()
