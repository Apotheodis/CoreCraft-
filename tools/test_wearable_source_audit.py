#!/usr/bin/env python3
"""Tests for wearable source asset auditing and export."""
import json
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import import_repository_sources as audit  # noqa: E402


class WearableSourceAuditTests(unittest.TestCase):
    def test_exports_only_matching_wearable_sources_and_referenced_assets(self):
        with tempfile.TemporaryDirectory(prefix="corecraft-wearable-audit-test-") as temp:
            root = Path(temp) / "import"
            output = Path(temp) / "artifacts"
            generated = root / "generated" / "bedrock-import"
            bp_item = generated / "bedrock" / "behavior_packs" / "0" / "items" / "iron_cap.json"
            attachable = generated / "bedrock" / "resource_packs" / "0" / "attachables" / "iron_cap.json"
            unrelated = generated / "bedrock" / "resource_packs" / "0" / "attachables" / "unrelated.json"
            model = generated / "bedrock" / "resource_packs" / "0" / "models" / "armor" / "iron_cap.geo.json"
            prefix_model = generated / "bedrock" / "resource_packs" / "0" / "models" / "armor" / "iron_cap_crate.geo.json"
            texture = generated / "bedrock" / "resource_packs" / "0" / "textures" / "armor" / "iron_cap.png"
            render_controller = generated / "bedrock" / "resource_packs" / "0" / "render_controllers" / "armor.json"

            def write(path: Path, value):
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(json.dumps(value), encoding="utf-8")

            write(bp_item, {
                "minecraft:item": {
                    "description": {"identifier": "cc:iron_cap"},
                    "components": {"minecraft:wearable": {"slot": "slot.armor.head", "protection": 3}},
                },
            })
            write(attachable, {
                "minecraft:attachable": {
                    "description": {
                        "identifier": "cc:iron_cap",
                        "textures": {"default": "textures/armor/iron_cap"},
                        "geometry": {"default": "geometry.iron_cap"},
                        "render_controllers": [
                            "controller.render.armor",
                            "!c.is_first_person || c.item_slot == 'main_hand'",
                        ],
                        "scripts": {"parent_setup": "variable.chest_layer_visible = 0.0;"},
                        "materials": {"default": "armor"},
                    },
                },
            })
            write(unrelated, {
                "minecraft:attachable": {
                    "description": {
                        "identifier": "cc:unrelated",
                        "textures": {"default": "textures/armor/unrelated"},
                        "geometry": {"default": "geometry.unrelated"},
                    },
                },
            })
            write(model, {
                "minecraft:geometry": [
                    {"description": {"identifier": "geometry.iron_cap"}, "bones": []},
                ],
            })
            write(prefix_model, {
                "minecraft:geometry": [
                    {"description": {"identifier": "geometry.iron_cap_crate"}, "bones": []},
                ],
            })
            texture.parent.mkdir(parents=True, exist_ok=True)
            texture.write_bytes(b"test-png")
            write(render_controller, {
                "render_controllers": {
                    "controller.render.armor": {
                        "geometry": "Geometry.default",
                        "materials": [{"*": "Material.default"}],
                        "textures": ["Texture.default"],
                    },
                },
            })
            (root / "data").mkdir(parents=True, exist_ok=True)
            write(root / "data" / "identifiers.json", {
                "items": [{
                    "id": "iron_cap",
                    "bedrock_identifier": "cc:iron_cap",
                    "wearable_slot": "slot.armor.head",
                    "wearable_protection": 3,
                    "wearable_source_file": "bedrock/behavior_packs/0/items/iron_cap.json",
                }],
            })
            output.mkdir(parents=True, exist_ok=True)

            result = audit.build_wearable_source_audit(root, output, {})

            self.assertEqual(result["wearable_count"], 1)
            self.assertEqual(result["matched_attachable_count"], 1)
            self.assertEqual(result["attachable_file_count"], 1)
            self.assertEqual(result["geometry_file_count"], 1)
            self.assertEqual(result["texture_file_count"], 1)
            self.assertEqual(result["render_controller_file_count"], 1)
            self.assertEqual(result["render_controller_count"], 1)
            self.assertEqual(result["source_files_exported"], 1)

            index = json.loads((output / "wearable-source-index.json").read_text(encoding="utf-8"))
            attachable_record = index["items"][0]["attachables"][0]
            self.assertEqual(attachable_record["identifier"], "cc:iron_cap")
            self.assertEqual(attachable_record["render_controller_refs"], ["controller.render.armor"])
            self.assertEqual(index["unresolved_render_controller_refs"], [])
            self.assertIn("controller.render.armor", attachable_record["render_controller_data"])
            self.assertEqual(attachable_record["scripts"]["parent_setup"], "variable.chest_layer_visible = 0.0;")
            self.assertTrue((output / "wearable-source-index.json").read_bytes().endswith(b"\n"))

            with zipfile.ZipFile(output / "wearable-source-assets.zip") as archive:
                names = set(archive.namelist())
            self.assertIn("bedrock/behavior_packs/0/items/iron_cap.json", names)
            self.assertIn("bedrock/resource_packs/0/attachables/iron_cap.json", names)
            self.assertIn("bedrock/resource_packs/0/models/armor/iron_cap.geo.json", names)
            self.assertNotIn("bedrock/resource_packs/0/models/armor/iron_cap_crate.geo.json", names)
            self.assertIn("bedrock/resource_packs/0/textures/armor/iron_cap.png", names)
            self.assertIn("bedrock/resource_packs/0/render_controllers/armor.json", names)
            self.assertNotIn("bedrock/resource_packs/0/attachables/unrelated.json", names)


if __name__ == "__main__":
    unittest.main()
