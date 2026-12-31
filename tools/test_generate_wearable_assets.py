"""Tests for runtime Bedrock wearable geometry and texture export."""
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_bedrock_entity_assets as exporter  # noqa: E402


def write_json(path: Path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value), encoding="utf-8")


def write_png_header(path: Path, width=16, height=16):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(
        b"\x89PNG\r\n\x1a\n"
        + b"\x00\x00\x00\rIHDR"
        + width.to_bytes(4, "big")
        + height.to_bytes(4, "big")
    )


class WearableRuntimeAssetExportTests(unittest.TestCase):
    def test_exports_armor_and_backpack_variants_with_exact_geometry_matching(self):
        with tempfile.TemporaryDirectory(prefix="corecraft-wearable-runtime-") as temp:
            root = Path(temp)
            resources = root / "resource_packs" / "0"
            output = root / "generated"
            models = resources / "models" / "armor"

            model_definitions = {
                "geometry.cc.helmet": [
                    {"name": "waist", "cubes": []},
                    {"name": "body", "parent": "waist", "cubes": []},
                    {"name": "head", "parent": "body", "cubes": [{"origin": [0, 0, 0], "size": [8, 8, 8]}]},
                ],
                "geometry.cc.item": [{"name": "icon", "cubes": [{"origin": [0, 0, 0], "size": [1, 1, 1]}]}],
                "geometry.cc.backpack": [
                    {"name": "waist", "cubes": []},
                    {"name": "body", "parent": "waist", "cubes": [{"origin": [0, 0, 0], "size": [8, 8, 8]}]},
                ],
                "geometry.cc.antler": [
                    {"name": "waist", "cubes": []},
                    {"name": "body", "parent": "waist", "cubes": []},
                    {"name": "head", "parent": "body", "cubes": []},
                    {"name": "antlers", "parent": "head", "cubes": [{"origin": [0, 0, 0], "size": [4, 4, 4]}]},
                ],
                "geometry.cc.helmet_crate": [{"name": "crate", "cubes": [{"origin": [0, 0, 0], "size": [2, 2, 2]}]}],
            }
            for identifier, bones in model_definitions.items():
                write_json(models / (identifier.replace(".", "_") + ".geo.json"), {
                    "format_version": "1.12.0",
                    "minecraft:geometry": [{"description": {"identifier": identifier}, "bones": bones}],
                })

            textures = (
                "textures/armor/helmet",
                "textures/backpack/icon",
                "textures/backpack/worn",
                "textures/armor/antler_base",
                "textures/armor/antler_detail",
            )
            dimensions = {
                "textures/armor/helmet": (128, 128),
                "textures/backpack/icon": (16, 16),
                "textures/backpack/worn": (32, 32),
                "textures/armor/antler_base": (64, 32),
                "textures/armor/antler_detail": (64, 64),
            }
            for reference in textures:
                write_png_header(resources / (reference + ".png"), *dimensions[reference])

            attachables = {
                "cc:sample_helmet": {
                    "geometry": {"default": "geometry.cc.helmet"},
                    "textures": {"default": "textures/armor/helmet", "enchanted": "textures/misc/enchanted_item_glint"},
                },
                "cc:sample_backpack": {
                    "geometry": {"default": "geometry.cc.item", "armor": "geometry.cc.backpack"},
                    "textures": {"default": "textures/backpack/icon", "armor": "textures/backpack/worn", "enchanted": "textures/misc/enchanted_actor_glint"},
                },
                "cc:sample_antler": {
                    "geometry": {"default": "geometry.humanoid.armor.helmet", "detail": "geometry.cc.antler"},
                    "textures": {"default": "textures/armor/antler_base", "detail": "textures/armor/antler_detail"},
                    "render_controllers": ["controller.render.cc.armor", "controller.render.cc.armor.detail"],
                },
            }
            for identifier, description in attachables.items():
                path = resources / "attachables" / (identifier.split(":")[1] + ".json")
                write_json(path, {"minecraft:attachable": {"description": {"identifier": identifier, **description}}})

            catalog = {
                "items": [
                    {"id": "sample_helmet", "bedrock_identifier": "cc:sample_helmet", "wearable_slot": "slot.armor.head", "wearable_protection": 3, "durability": 256, "max_stack_size": 1, "wearable_dispensable": True, "wearable_hides_player_location": False},
                    {"id": "sample_backpack", "bedrock_identifier": "cc:sample_backpack", "wearable_slot": "slot.weapon.offhand", "wearable_protection": 0, "durability": 0, "max_stack_size": 64, "wearable_dispensable": False, "wearable_hides_player_location": True},
                    {"id": "sample_antler", "bedrock_identifier": "cc:sample_antler", "wearable_slot": "slot.armor.head", "wearable_protection": 3, "durability": 364, "max_stack_size": 1},
                ],
            }

            geometry_index = exporter.build_geometry_index(resources)
            report = exporter.export_wearable_assets(catalog, resources, geometry_index, output)
            manifest = json.loads((output / "assets/corecraft/bedrock/wearable-renderers.json").read_text(encoding="utf-8"))
            entries = {item["id"]: item for item in manifest["items"]}

            self.assertEqual(report["wearable_items"], 3)
            self.assertEqual(report["matched_attachables"], 3)
            self.assertEqual(report["exported_geometry_files"], 4)
            self.assertEqual(report["exported_texture_files"], 5)

            self.assertTrue(entries["sample_helmet"]["runtime_model_supported"])
            self.assertEqual(entries["sample_helmet"]["render_model_variant"], "default")
            self.assertTrue(entries["sample_helmet"]["runtime_armor_supported"])
            self.assertEqual(entries["sample_helmet"]["geometry_variants"]["default"]["bone_names"], ["body", "head", "waist"])
            self.assertEqual(entries["sample_helmet"]["parent_bones"], ["body", "waist"])
            self.assertEqual(entries["sample_helmet"]["vanilla_armor_texture"], "corecraft:sample_helmet")
            self.assertEqual(entries["sample_helmet"]["vanilla_armor_texture_source"], "transparent")
            self.assertTrue((output / "assets/corecraft/textures/models/armor/sample_helmet_layer_1.png").is_file())
            self.assertEqual(exporter.png_dimensions(output / "assets/corecraft/textures/models/armor/sample_helmet_layer_1.png"), (64, 32))
            self.assertEqual(entries["sample_helmet"]["durability"], 256)
            self.assertEqual(entries["sample_helmet"]["max_stack_size"], 1)
            self.assertTrue(entries["sample_helmet"]["dispensable"])
            self.assertFalse(entries["sample_helmet"]["hides_player_location"])
            self.assertEqual(entries["sample_backpack"]["max_stack_size"], 64)
            self.assertFalse(entries["sample_backpack"]["dispensable"])
            self.assertTrue(entries["sample_backpack"]["hides_player_location"])

            self.assertTrue(entries["sample_backpack"]["runtime_model_supported"])
            self.assertEqual(entries["sample_backpack"]["render_model_variant"], "armor")
            self.assertEqual(entries["sample_backpack"]["render_texture_variant"], "armor")
            self.assertTrue(entries["sample_backpack"]["runtime_backpack_supported"])
            self.assertEqual(entries["sample_backpack"]["parent_bones"], ["waist"])

            self.assertFalse(entries["sample_antler"]["runtime_model_supported"])
            self.assertFalse(entries["sample_antler"]["runtime_armor_supported"])
            self.assertTrue(entries["sample_antler"]["runtime_armor_overlay_supported"])
            self.assertEqual(entries["sample_antler"]["render_overlay_model_variant"], "detail")
            self.assertEqual(entries["sample_antler"]["render_overlay_texture_variant"], "detail")
            self.assertEqual(entries["sample_antler"]["overlay_parent_bones"], ["body", "head", "waist"])
            self.assertEqual(entries["sample_antler"]["vanilla_armor_texture"], "corecraft:sample_antler")
            self.assertEqual(entries["sample_antler"]["vanilla_armor_texture_source"], "bedrock")
            self.assertIn("detail", entries["sample_antler"]["geometry_variants"])
            self.assertEqual(entries["sample_antler"]["missing_geometry_variants"][0]["reference"], "geometry.humanoid.armor.helmet")

            geometry_files = list((output / "assets/corecraft/geo/wearable").glob("*.geo.json"))
            exported_ids = set()
            for path in geometry_files:
                data = json.loads(path.read_text(encoding="utf-8"))
                exported_ids.update(
                    item["description"]["identifier"]
                    for item in data["minecraft:geometry"]
                )
            self.assertIn("geometry.cc.helmet", exported_ids)
            self.assertIn("geometry.cc.backpack", exported_ids)
            self.assertIn("geometry.cc.antler", exported_ids)
            self.assertNotIn("geometry.cc.helmet_crate", exported_ids)

            self.assertGreaterEqual(len(entries["sample_helmet"]["missing_texture_variants"]), 1)
            self.assertIn("assets/corecraft/textures/wearable", str(output / "assets/corecraft/textures/wearable"))


if __name__ == "__main__":
    unittest.main()
