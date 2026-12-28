#!/usr/bin/env python3
"""Unit tests for the Bedrock-to-AzureLib entity resource exporter."""
from __future__ import annotations

import json
import struct
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_bedrock_entity_assets as exporter  # noqa: E402


class BedrockEntityAssetExportTests(unittest.TestCase):
    def test_resource_slug_is_deterministic_and_distinguishes_ids(self):
        first = exporter.resource_slug("geometry.cc.villager_baby")
        self.assertEqual(first, exporter.resource_slug("geometry.cc.villager_baby"))
        self.assertNotEqual(first, exporter.resource_slug("geometry.cc.custom_villager"))
        self.assertRegex(first, r"^[a-z0-9_]+$")

    def test_select_variant_prefers_default_and_has_stable_fallback(self):
        key, value = exporter.select_variant({
            "baby": "geometry.cc.baby",
            "default": "geometry.cc.adult",
        })
        self.assertEqual((key, value), ("default", "geometry.cc.adult"))
        key, value = exporter.select_variant({"z": "last", "a": "first"})
        self.assertEqual((key, value), ("a", "first"))
        self.assertEqual(exporter.select_variant({}), (None, None))

    def test_resource_reference_accepts_string_and_common_object_forms(self):
        self.assertEqual(exporter.resource_reference("textures/entity/test"), "textures/entity/test")
        self.assertEqual(exporter.resource_reference({"default": "textures/entity/test"}), "textures/entity/test")
        self.assertIsNone(exporter.resource_reference(None))

    def test_variant_entries_and_geometry_variant_resolution_are_deterministic(self):
        self.assertEqual(
            list(exporter.variant_entries({"z": "geometry.cc.z", "default": "geometry.cc.base", "a": "geometry.cc.a"})),
            ["a", "default", "z"],
        )
        geometry_index = {
            "geometry.cc.base": ({"description": {"identifier": "geometry.cc.base"}}, "1.12.0"),
            "geometry.cc.adult": ({"description": {"identifier": "geometry.cc.adult"}}, "1.12.0"),
        }
        resolved, missing = exporter.resolve_geometry_variants(
            {"default": "geometry.cc.base", "adult": "geometry.cc.adult", "baby": "geometry.cc.missing"},
            geometry_index,
        )
        self.assertEqual(set(resolved), {"default", "adult"})
        self.assertEqual(resolved["adult"]["reference"], "geometry.cc.adult")
        self.assertEqual(len(missing), 1)
        self.assertEqual(missing[0]["variant"], "baby")
        self.assertEqual(missing[0]["reason"], "model JSON not found")

    def test_texture_variant_resolution_validates_each_png_independently(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            textures = root / "textures" / "entity"
            textures.mkdir(parents=True)
            valid = textures / "adult.png"
            valid.write_bytes(
                b"\\x89PNG\\r\\n\\x1a\\n" + struct.pack(">I", 13) + b"IHDR" + struct.pack(">II", 64, 64)
            )
            invalid = textures / "baby.png"
            invalid.write_bytes(b"not a png file")
            resolved, missing = exporter.resolve_texture_variants(
                {"adult": "textures/entity/adult", "baby": "textures/entity/baby", "missing": "textures/entity/nope"},
                root,
            )
            self.assertEqual(set(resolved), {"adult"})
            self.assertEqual(resolved["adult"]["reference"], "textures/entity/adult")
            self.assertEqual(len(missing), 2)
            self.assertEqual({entry["variant"] for entry in missing}, {"baby", "missing"})

    def test_geometry_index_reads_multiple_models_and_keeps_geometry_payload(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp) / "resource_pack"
            model = root / "models" / "entity" / "obfuscated.json"
            model.parent.mkdir(parents=True)
            model.write_text(json.dumps({
                "format_version": "1.12.0",
                "minecraft:geometry": [
                    {"description": {"identifier": "geometry.cc.first", "texture_width": 64, "texture_height": 64},
                     "bones": [{"name": "root", "pivot": [0, 0, 0], "cubes": []}]},
                    {"description": {"identifier": "geometry.cc.second", "texture_width": 96, "texture_height": 96},
                     "bones": [{"name": "body", "pivot": [0, 12, 0], "cubes": [{"origin": [-4, 0, -2], "size": [8, 12, 4], "uv": [0, 0]}]}]},
                ],
            }), encoding="utf-8")

            index = exporter.build_geometry_index(root)
            self.assertEqual(set(index), {"geometry.cc.first", "geometry.cc.second"})
            second, version = index["geometry.cc.second"]
            self.assertEqual(version, "1.12.0")
            self.assertEqual(second["bones"][0]["cubes"][0]["size"], [8, 12, 4])

    def test_animation_index_resolves_direct_aliases_and_preserves_animation_files(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp) / "resource_pack"
            animation_file = root / "animations" / "entities" / "guard.animation.json"
            animation_file.parent.mkdir(parents=True)
            animation_file.write_text(json.dumps({
                "format_version": "1.8.0",
                "animations": {
                    "animation.cc.guard_idle": {
                        "loop": True,
                        "animation_length": 1.0,
                        "bones": {"body": {"rotation": {"0.0": [0, 0, 0]}}},
                    },
                    "animation.cc.guard_walk": {
                        "loop": True,
                        "animation_length": 0.8,
                        "bones": {"body": {"position": {"0.0": [0, 0, 0]}}},
                    },
                    "animation.cc.guard_death": {
                        "loop": "hold_on_last_frame",
                        "animation_length": 1.2,
                        "bones": {"body": {"rotation": {"0.0": [0, 0, 0]}}},
                    },
                },
            }), encoding="utf-8")

            index = exporter.build_animation_index(root)
            self.assertEqual(set(index), {
                "animation.cc.guard_idle",
                "animation.cc.guard_walk",
                "animation.cc.guard_death",
            })

            references = {
                "idle": "animation.cc.guard_idle",
                "walk": "animation.cc.guard_walk",
                "death": "animation.cc.guard_death",
                "attack": "controller.animation.guard.attack",
            }
            aliases, files, missing, states = exporter.resolve_animation_references(
                references,
                index,
                ["idle", {"walk": "q.modified_move_speed > 0.0"}, "death"],
            )

            self.assertEqual(aliases, {
                "idle": "animation.cc.guard_idle",
                "walk": "animation.cc.guard_walk",
                "death": "animation.cc.guard_death",
            })
            self.assertEqual(files, [animation_file])
            self.assertEqual(len(missing), 1)
            self.assertEqual(missing[0]["alias"], "attack")
            self.assertEqual(states, {
                "idle": "animation.cc.guard_idle",
                "walk": "animation.cc.guard_walk",
                "death": "animation.cc.guard_death",
            })
            _, _, _, no_script_states = exporter.resolve_animation_references(references, index, [])
            self.assertEqual(no_script_states, {})

    def test_animation_controller_index_and_reference_resolution_preserve_source_files(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp) / "resource_pack"
            controller_file = root / "animation_controllers" / "entities" / "guard.controller.json"
            controller_file.parent.mkdir(parents=True)
            payload = {
                "format_version": "1.10.0",
                "animation_controllers": {
                    "controller.animation.guard.attack": {
                        "initial_state": "charging",
                        "states": {
                            "charging": {
                                "animations": ["charge"],
                                "transitions": [{"shooting": "q.property('cc:is_alive')"}],
                            },
                            "shooting": {
                                "animations": ["shoot"],
                                "transitions": [{"charging": "q.all_animations_finished"}],
                            },
                        },
                    },
                },
            }
            controller_file.write_text(json.dumps(payload), encoding="utf-8")

            index = exporter.build_animation_controller_index(root)
            self.assertEqual(index, {"controller.animation.guard.attack": controller_file})

            aliases, files, missing = exporter.resolve_animation_controller_references(
                {
                    "attack": "controller.animation.guard.attack",
                    "missing": "controller.animation.guard.missing",
                    "lookat": "animation.common.look_at_target",
                    "conditional": "q.property('cc:is_alive')",
                },
                index,
            )
            self.assertEqual(aliases, {"attack": "controller.animation.guard.attack"})
            self.assertEqual(files, [controller_file])
            self.assertEqual(missing, [{
                "alias": "missing",
                "reference": "controller.animation.guard.missing",
                "reason": "animation controller definition not found",
            }])

            output = Path(temp) / "output"
            exported = exporter.export_animation_controller_files(
                output,
                root,
                {controller_file},
            )
            self.assertEqual(set(exported), {controller_file})
            self.assertTrue(exported[controller_file].startswith(
                "corecraft:animation_controllers/bedrock/"
            ))
            exported_path = (
                output / "assets" / "corecraft"
                / exported[controller_file].split(":", 1)[1]
            )
            self.assertEqual(json.loads(exported_path.read_text(encoding="utf-8")), payload)

    def test_source_index_records_animation_controller_identifiers(self):
        with tempfile.TemporaryDirectory() as temp:
            generated = Path(temp) / "generated"
            controller_file = (
                generated / "bedrock" / "resource_packs" / "0"
                / "animation_controllers" / "entities" / "guard.json"
            )
            controller_file.parent.mkdir(parents=True)
            controller_file.write_text(json.dumps({
                "format_version": "1.10.0",
                "animation_controllers": {
                    "controller.animation.guard.attack": {"initial_state": "charging"},
                    "controller.animation.guard.idle": {"initial_state": "default"},
                },
            }), encoding="utf-8")

            index = exporter.import_repository_sources.json_asset_index(
                generated,
                "animation_controllers",
            )
            self.assertEqual(index, {
                "bedrock/resource_packs/0/animation_controllers/entities/guard.json": [
                    "controller.animation.guard.attack",
                    "controller.animation.guard.idle",
                ],
            })

    def test_animation_reference_reader_does_not_execute_molang(self):
        self.assertEqual(
            exporter.animation_reference({"default": "animation.cc.idle"}),
            "animation.cc.idle",
        )
        self.assertIsNone(exporter.animation_reference("query.is_moving > 0.1"))
        self.assertIsNone(exporter.animation_reference("q.modified_move_speed"))
        self.assertIsNone(exporter.animation_reference({"default": "q.is_moving"}))
        self.assertEqual(exporter.animation_reference({"default": "animation.cc.idle"}), "animation.cc.idle")
        self.assertIsNone(exporter.animation_reference(None))

    def test_fancy_tab_sections_defer_registry_holder_resolution(self):
        for loader in ("forge-1.20.1", "neoforge-1.21.1"):
            path = Path(__file__).resolve().parents[1] / loader / "src/main/java/dev/theosis/corecraft/tabs/CoreCraftSection.java"
            source = path.read_text(encoding="utf-8")
            self.assertIn(
                "items.add(() -> item.get().getDefaultInstance())",
                source,
                f"{loader} must defer holder access until Fancy Tab Sections resolves entries",
            )
            self.assertNotIn("items.add(item.get())", source)
            self.assertNotIn("items.add(item);", source)

    def test_png_signature_and_ihdr_dimensions_are_validated(self):
        with tempfile.TemporaryDirectory() as temp:
            valid = Path(temp) / "valid.png"
            valid.write_bytes(
                b"\x89PNG\r\n\x1a\n" + struct.pack(">I", 13) + b"IHDR" + struct.pack(">II", 64, 32)
            )
            invalid = Path(temp) / "invalid.png"
            invalid.write_bytes(b"not a png file at all")
            self.assertEqual(exporter.png_dimensions(valid), (64, 32))
            self.assertIsNone(exporter.png_dimensions(invalid))

    def test_texture_resolution_rejects_parent_traversal(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            textures = root / "textures" / "entity"
            textures.mkdir(parents=True)
            (textures / "test.png").write_bytes(b"not-a-real-png")
            self.assertEqual(
                exporter.find_texture(root, "textures/entity/test.png"),
                textures / "test.png",
            )
            self.assertIsNone(exporter.find_texture(root, "../outside.png"))


if __name__ == "__main__":
    unittest.main()
