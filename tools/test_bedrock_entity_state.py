#!/usr/bin/env python3
"""Source-level parity checks for persisted Bedrock entity state on both loaders."""
from __future__ import annotations

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ENTITY_PATH = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
LOADERS = ("forge-1.20.1", "neoforge-1.21.1")


class BedrockEntityStateTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.sources = [
            (ROOT / loader / ENTITY_PATH).read_text(encoding="utf-8")
            for loader in LOADERS
        ]

    def test_loader_runtime_implementations_are_identical(self):
        self.assertEqual(self.sources[0], self.sources[1])

    def test_component_group_state_supports_add_remove_and_query(self):
        source = self.sources[0]
        self.assertIn("addBedrockComponentGroup(String groupId)", source)
        self.assertIn("removeBedrockComponentGroup(String groupId)", source)
        self.assertIn("hasBedrockComponentGroup(String groupId)", source)
        self.assertIn("Collections.unmodifiableSet(this.bedrockComponentGroups)", source)

    def test_properties_are_typed_and_defensively_copied(self):
        source = self.sources[0]
        self.assertIn("setBedrockProperty(String propertyId, Tag value)", source)
        self.assertIn("this.bedrockProperties.put(requireBedrockKey(propertyId), value.copy())", source)
        self.assertIn("return value == null ? null : value.copy()", source)
        self.assertIn("removeBedrockProperty(String propertyId)", source)

    def test_groups_and_properties_round_trip_through_entity_nbt(self):
        source = self.sources[0]
        self.assertIn("addAdditionalSaveData(CompoundTag tag)", source)
        self.assertIn("readAdditionalSaveData(CompoundTag tag)", source)
        self.assertIn('tag.put(BEDROCK_GROUPS_TAG, groups)', source)
        self.assertIn('tag.put(BEDROCK_PROPERTIES_TAG, this.bedrockProperties.copy())', source)
        self.assertIn('tag.getList(BEDROCK_GROUPS_TAG, Tag.TAG_STRING)', source)
        self.assertIn('tag.getCompound(BEDROCK_PROPERTIES_TAG).copy()', source)

    def test_blank_identifiers_are_rejected(self):
        self.assertIn('value == null || value.isBlank()', self.sources[0])


    def test_event_runtime_is_identical_across_loaders(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        runtimes = [
            (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            for loader in LOADERS
        ]
        self.assertEqual(runtimes[0], runtimes[1])

    def test_event_runtime_executes_only_explicitly_supported_actions(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        source = (ROOT / LOADERS[0] / runtime_path).read_text(encoding="utf-8")
        for token in (
            'case "sequence"',
            'case "add"',
            'case "remove"',
            'case "set_property"',
            'default -> counter.unsupported++',
            "BigDecimal number = primitive.getAsBigDecimal()",
            "StringTag.valueOf(primitive.getAsString())",
            "ByteTag.valueOf(primitive.getAsBoolean())",
        ):
            self.assertIn(token, source)
        self.assertIn("Molang expressions, randomize, trigger dispatch", source)


if __name__ == "__main__":
    unittest.main()
