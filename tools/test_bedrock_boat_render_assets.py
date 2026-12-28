#!/usr/bin/env python3
"""Source checks for Bedrock boat renderer geometry selection."""
from __future__ import annotations

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOADERS = ("forge-1.20.1", "neoforge-1.21.1")
ASSET_PATH = Path("src/main/java/dev/theosis/corecraft/client/BedrockEntityAssets.java")
CLIENT_PATH = Path("src/main/java/dev/theosis/corecraft/client/ClientEvents.java")


class BedrockBoatRenderAssetTests(unittest.TestCase):
    def test_chest_boats_select_the_source_chest_geometry_variant(self):
        for loader in LOADERS:
            source = (ROOT / loader / ASSET_PATH).read_text(encoding="utf-8")
            self.assertIn("parseModelResource(value, entry.getKey())", source)
            self.assertIn('entityId.endsWith("_chest_boat") ? "chest" : "default"', source)
            self.assertIn('variants.get(preferredVariant)', source)
            self.assertIn('return parseResource(value, "model", entityId);', source)

    def test_boat_general_and_row_animations_map_to_entity_states(self):
        exporter = (ROOT / "tools/generate_bedrock_entity_assets.py").read_text(encoding="utf-8")
        renderer = (ROOT / "forge-1.20.1/src/main/java/dev/theosis/corecraft/client/renderer/BedrockEntityRenderer.java").read_text(encoding="utf-8")
        self.assertIn('if entity_id.endswith("_boat")', exporter)
        self.assertIn('automatic_states.setdefault("idle", "animation.cc.boat.general")', exporter)
        self.assertIn('automatic_states.setdefault("walk", "animation.cc.boat.row")', exporter)
        self.assertIn('builder.idle(asset.idleAnimation())', renderer)
        self.assertIn('builder.walk(asset.walkAnimation())', renderer)

    def test_boat_entities_use_the_source_derived_renderer_when_assets_exist(self):
        for loader in LOADERS:
            source = (ROOT / loader / CLIENT_PATH).read_text(encoding="utf-8")
            self.assertIn('registerBoatRenderer(event, EntityRegistry.CACTUS_BOAT.get(), "cactus_boat", false)', source)
            self.assertIn('registerBoatRenderer(event, EntityRegistry.CACTUS_CHEST_BOAT.get(), "cactus_chest_boat", true)', source)
            self.assertIn('if (BedrockEntityAssets.contains(entityId))', source)
            self.assertIn('new BedrockEntityRenderer<>(ctx, entityId)', source)


if __name__ == "__main__":
    unittest.main()
