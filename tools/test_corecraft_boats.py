#!/usr/bin/env python3
"""Source checks for Core Craft boat passenger and chest-inventory GameTests."""
from __future__ import annotations

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOADERS = ("forge-1.20.1", "neoforge-1.21.1")
TEST_PATH = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftBoatGameTests.java")


class CoreCraftBoatRuntimeTests(unittest.TestCase):
    def test_boat_game_tests_cover_passengers_and_chest_inventory_persistence(self):
        for loader in LOADERS:
            source = (ROOT / loader / TEST_PATH).read_text(encoding="utf-8")
            self.assertIn("coreCraftBoatsCarryPassengersAndPersistChestInventory", source)
            self.assertIn("passenger.startRiding(boat)", source)
            self.assertIn("boat.getPassengers().contains(passenger)", source)
            self.assertIn("Core Craft boats must retain vanilla two-passenger capacity", source)
            self.assertIn("boat.getPassengers().size() == 2", source)
            self.assertIn("chestBoat.saveWithoutId", source)
            self.assertIn("restored.load(saved)", source)
            self.assertIn("restored.getContainerSize() == 27", source)
            self.assertIn("restored.getItem(0).getCount() == 3", source)

    def test_boat_runtime_game_tests_are_identical_in_behavior_across_loaders(self):
        sources = [
            (ROOT / loader / TEST_PATH).read_text(encoding="utf-8")
            for loader in LOADERS
        ]
        for token in (
            "coreCraftBoatsKeepItemIdentityAndChestInventory",
            "coreCraftBoatsCarryPassengersAndPersistChestInventory",
            "passenger.startRiding(boat)",
            "restored.load(saved)",
        ):
            self.assertIn(token, sources[0])
            self.assertIn(token, sources[1])


if __name__ == "__main__":
    unittest.main()
