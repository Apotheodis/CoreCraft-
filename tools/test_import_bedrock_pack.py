#!/usr/bin/env python3
"""Unit tests for tools/import_bedrock_pack.py using synthetic mini BP/RP fixtures."""
import json
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import import_bedrock_pack as imp  # noqa: E402

PNG = bytes.fromhex(
    "89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c489"
    "0000000d4944415478da63fcffff3f0300050001a5f645400000000049454e44ae426082"
)


def write(path: Path, content) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if isinstance(content, bytes):
        path.write_bytes(content)
    elif isinstance(content, str):
        path.write_text(content, encoding="utf-8")
    else:
        path.write_text(json.dumps(content), encoding="utf-8")


def make_bp(root: Path) -> Path:
    bp = root / "CoreCraft_BP"
    write(bp / "manifest.json", {"format_version": 2, "header": {"name": "BP", "uuid": "a", "version": [1, 0, 0]},
                                 "modules": [{"type": "data", "uuid": "b", "version": [1, 0, 0]}]})
    write(bp / "blocks" / "furniture" / "acacia_chair.json", {
        "format_version": "1.20.0",
        "minecraft:block": {
            "description": {"identifier": "cc:acacia_chair"},
            "components": {"minecraft:material_instances": {"*": {"texture": "acacia_chair"}}},
        },
    })
    # Block with a comment and trailing content style Bedrock tolerates.
    write(bp / "blocks" / "ruby_block.json", """{
      // ruby block
      "format_version": "1.20.0",
      "minecraft:block": {
        "description": {"identifier": "cc:ruby_block"},
        "components": {"minecraft:material_instances": {"*": {"texture": "ruby_block"}}}
      }
    }""")
    write(bp / "blocks" / "vanilla_override.json", {"minecraft:block": {"description": {"identifier": "minecraft:stone"}}})
    write(bp / "items" / "ruby.json", {
        "format_version": "1.20.0",
        "minecraft:item": {"description": {"identifier": "cc:ruby"}, "components": {"minecraft:icon": "ruby"}},
    })
    write(bp / "items" / "quest_book.json", {
        "format_version": "1.20.0",
        "minecraft:item": {"description": {"identifier": "cc:quest_book"},
                           "components": {"minecraft:icon": {"textures": {"default": "quest_book"}}}},
    })
    write(bp / "entities" / "soldier.json", {
        "format_version": "1.16.0",
        "minecraft:entity": {
            "description": {"identifier": "cc:advanced_arctic_soldier"},
            "components": {"minecraft:health": {"value": 40, "max": 40}},
            "component_groups": {"corecraft:guard": {"minecraft:behavior.look_at_player": {"priority": 1}}},
        },
    })
    write(bp / "spawn_rules" / "soldier.json", {
        "minecraft:spawn_rules": {"description": {"identifier": "cc:advanced_arctic_soldier", "population_control": "monster"}},
    })
    write(bp / "recipes" / "ruby_block.json", {
        "format_version": "1.20.10",
        "minecraft:recipe_shaped": {
            "description": {"identifier": "cc:ruby_block"},
            "tags": ["crafting_table"],
            "pattern": ["RR", "RR"],
            "key": {"R": {"item": "cc:ruby"}},
            "result": {"item": "cc:ruby_block"},
        },
    })
    write(bp / "recipes" / "ruby.json", {
        "format_version": "1.20.10",
        "minecraft:recipe_shapeless": {
            "description": {"identifier": "cc:ruby_from_block"},
            "tags": ["crafting_table"],
            "ingredients": [{"item": "cc:ruby_block"}],
            "result": {"item": "cc:ruby", "count": 4},
        },
    })
    write(bp / "recipes" / "brew.json", {
        "format_version": "1.20.10",
        "minecraft:recipe_brewing_mix": {"description": {"identifier": "cc:brew"}, "input": "minecraft:potion",
                                         "reagent": "cc:ruby", "output": "minecraft:potion"},
    })
    write(bp / "loot_tables" / "entities" / "soldier.json", {"pools": [{"rolls": 1, "entries": []}]})
    write(bp / "texts" / "en_US.lang", "\n".join([
        "## comment",
        "tile.cc:acacia_chair.name=Acacia Chair BP",
        "tile.cc:ruby_block.name=Ruby Block",
        "item.cc:ruby.name=Ruby",
        "entity.cc:advanced_arctic_soldier.name=Advanced Arctic Soldier",
        "item.spawn_egg.entity.cc:advanced_arctic_soldier.name=Spawn Soldier",
        "tile.stone.name=Stone",
        "",
    ]))
    return bp


def make_rp(root: Path) -> Path:
    rp = root / "CoreCraft_RP"
    write(rp / "manifest.json", {"format_version": 2, "header": {"name": "RP", "uuid": "c", "version": [1, 0, 0]},
                                 "modules": [{"type": "resources", "uuid": "d", "version": [1, 0, 0]}]})
    write(rp / "textures" / "terrain_texture.json", {"texture_data": {
        "acacia_chair": {"textures": "textures/blocks/furniture/acacia_chair"},
        "ruby_block": {"textures": ["textures/blocks/ruby_block"]},
    }})
    write(rp / "textures" / "item_texture.json", {"texture_data": {
        "ruby": {"textures": "textures/items/ruby"},
        "quest_book": {"textures": "textures/items/quest_book"},
    }})
    write(rp / "textures" / "blocks" / "furniture" / "acacia_chair.png", PNG)
    write(rp / "textures" / "blocks" / "ruby_block.png", PNG)
    write(rp / "textures" / "items" / "ruby.png", PNG)
    write(rp / "textures" / "items" / "quest_book.png", PNG)
    write(rp / "entity" / "soldier.entity.json", {
        "minecraft:client_entity": {
            "description": {
                "identifier": "cc:advanced_arctic_soldier",
                "materials": {"default": "entity_alphatest"},
                "textures": {"default": "textures/entity/soldier"},
                "geometry": {"default": "geometry.corecraft.soldier"},
                "animations": {"walk": "animation.corecraft.soldier.walk"},
            },
        },
    })
    write(rp / "models" / "entity" / "soldier.json", {
        "format_version": "1.12.0",
        "minecraft:geometry": [{"description": {"identifier": "geometry.corecraft.soldier", "texture_width": 64, "texture_height": 64}}],
    })
    write(rp / "animations" / "soldier.animation.json", {
        "format_version": "1.8.0",
        "animations": {"animation.corecraft.soldier.walk": {"loop": True}},
    })
    write(rp / "render_controllers" / "soldier.render_controllers.json", {
        "render_controllers": ["controller.render.corecraft.soldier"],
    })
    write(rp / "textures" / "entity" / "soldier.png", PNG)
    write(rp / "textures" / "cc" / "enti" / "soldier_custom.png", PNG)
    write(rp / "texts" / "en_US.lang", "tile.cc:acacia_chair.name=Acacia Chair\nitem.cc:quest_book.name=Quest Book\n")
    return rp


def zip_dir(src: Path, dest: Path, prefix: str = "") -> Path:
    with zipfile.ZipFile(dest, "w") as zf:
        for f in sorted(src.rglob("*")):
            if f.is_file():
                zf.write(f, prefix + f.relative_to(src).as_posix())
    return dest


def snapshot(root: Path) -> dict[str, bytes]:
    return {f.relative_to(root).as_posix(): f.read_bytes() for f in sorted(root.rglob("*")) if f.is_file()}


class ImporterTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.tmp = Path(self._tmp.name)
        self.bp = make_bp(self.tmp / "src")
        self.rp = make_rp(self.tmp / "src")
        self.out = self.tmp / "out"

    def tearDown(self):
        self._tmp.cleanup()

    def identifiers(self, out=None):
        return json.loads(((out or self.out) / "data" / "identifiers.json").read_text())

    def test_directory_parsing_and_identifiers(self):
        cov = imp.run_import(self.bp, self.rp, self.out)
        ids = self.identifiers()
        self.assertEqual(ids["schema_version"], 1)
        self.assertEqual(ids["namespace"], "corecraft")
        self.assertEqual([b["id"] for b in ids["blocks"]], ["acacia_chair", "ruby_block"])
        self.assertEqual([b["bedrock_identifier"] for b in ids["blocks"]], ["cc:acacia_chair", "cc:ruby_block"])
        self.assertEqual([i["java_id"] for i in ids["items"]], ["corecraft:quest_book", "corecraft:ruby"])
        self.assertEqual([e["id"] for e in ids["entities"]], ["advanced_arctic_soldier"])
        self.assertEqual(len(ids["recipes"]), 3)
        self.assertEqual(ids["loot_tables"], ["entities/soldier.json"])
        self.assertEqual(cov["skipped_vanilla_overrides"]["blocks"], 1)
        self.assertEqual(cov["blocks"]["with_texture"], 2)
        self.assertEqual(cov["items"]["with_texture"], 2)

    def test_entity_source_assets_are_preserved_for_conversion(self):
        cov = imp.run_import(self.bp, self.rp, self.out)
        entity = self.identifiers()["entities"][0]
        self.assertEqual(entity["behavior_file"], "bedrock/behavior_packs/0/entities/soldier.json")
        self.assertEqual(entity["client_entity_file"], "bedrock/resource_packs/0/entity/soldier.entity.json")

        gen = self.out / "generated" / "bedrock-import" / "bedrock"
        self.assertEqual((gen / entity["behavior_file"].removeprefix("bedrock/")).read_bytes(),
                         (self.bp / "entities" / "soldier.json").read_bytes())
        self.assertEqual((gen / entity["client_entity_file"].removeprefix("bedrock/")).read_bytes(),
                         (self.rp / "entity" / "soldier.entity.json").read_bytes())
        self.assertEqual((gen / "behavior_packs" / "0" / "spawn_rules" / "soldier.json").read_bytes(),
                         (self.bp / "spawn_rules" / "soldier.json").read_bytes())
        self.assertEqual((gen / "resource_packs" / "0" / "models" / "entity" / "soldier.json").read_bytes(),
                         (self.rp / "models" / "entity" / "soldier.json").read_bytes())
        self.assertEqual((gen / "resource_packs" / "0" / "animations" / "soldier.animation.json").read_bytes(),
                         (self.rp / "animations" / "soldier.animation.json").read_bytes())
        self.assertEqual((gen / "resource_packs" / "0" / "render_controllers" / "soldier.render_controllers.json").read_bytes(),
                         (self.rp / "render_controllers" / "soldier.render_controllers.json").read_bytes())
        self.assertEqual((gen / "resource_packs" / "0" / "textures" / "entity" / "soldier.png").read_bytes(), PNG)
        self.assertEqual((gen / "resource_packs" / "0" / "textures" / "cc" / "enti" / "soldier_custom.png").read_bytes(), PNG)
        self.assertEqual(cov["entities"]["behavior_definitions"], 1)
        self.assertEqual(cov["entities"]["client_definitions"], 1)
        self.assertEqual(cov["entities"]["missing_client_definitions"], 0)
        self.assertEqual(cov["entities"]["spawn_rules"], 1)
        self.assertEqual(cov["entities"]["geometry_files"], 1)
        self.assertEqual(cov["entities"]["animation_files"], 1)

    def test_generated_assets(self):
        imp.run_import(self.bp, self.rp, self.out)
        a = self.out / "generated" / "bedrock-import" / "assets" / "corecraft"
        self.assertEqual(json.loads((a / "blockstates" / "acacia_chair.json").read_text()),
                         {"variants": {"": {"model": "corecraft:block/acacia_chair"}}})
        self.assertEqual(json.loads((a / "models" / "block" / "ruby_block.json").read_text())["textures"]["all"],
                         "corecraft:block/ruby_block")
        self.assertEqual(json.loads((a / "models" / "item" / "acacia_chair.json").read_text()),
                         {"parent": "corecraft:block/acacia_chair"})
        self.assertEqual(json.loads((a / "models" / "item" / "ruby.json").read_text())["textures"]["layer0"],
                         "corecraft:item/ruby")
        self.assertEqual((a / "textures" / "block" / "acacia_chair.png").read_bytes(), PNG)
        self.assertEqual((a / "textures" / "item" / "quest_book.png").read_bytes(), PNG)

    def test_lang_merging_rp_overrides_bp(self):
        imp.run_import(self.bp, self.rp, self.out)
        lang = json.loads((self.out / "generated" / "bedrock-import" / "assets" / "corecraft" / "lang" / "en_us.json").read_text())
        self.assertEqual(lang["block.corecraft.acacia_chair"], "Acacia Chair")
        self.assertEqual(lang["block.corecraft.ruby_block"], "Ruby Block")
        self.assertEqual(lang["item.corecraft.ruby"], "Ruby")
        self.assertEqual(lang["item.corecraft.quest_book"], "Quest Book")
        self.assertEqual(lang["entity.corecraft.advanced_arctic_soldier"], "Advanced Arctic Soldier")
        self.assertEqual(lang["item.corecraft.advanced_arctic_soldier_spawn_egg"], "Spawn Soldier")
        self.assertNotIn("block.minecraft.stone", lang)

    def test_recipe_conversion_both_loaders(self):
        cov = imp.run_import(self.bp, self.rp, self.out)
        gen = self.out / "generated" / "bedrock-import"
        forge = json.loads((gen / "forge-1.20.1" / "data" / "corecraft" / "recipes" / "ruby_block.json").read_text())
        self.assertEqual(forge["type"], "minecraft:crafting_shaped")
        self.assertEqual(forge["key"]["R"], {"item": "corecraft:ruby"})
        self.assertEqual(forge["result"], {"item": "corecraft:ruby_block", "count": 1})
        neo = json.loads((gen / "neoforge-1.21.1" / "data" / "corecraft" / "recipe" / "ruby_block.json").read_text())
        self.assertEqual(neo["result"], {"id": "corecraft:ruby_block", "count": 1})
        shapeless = json.loads((gen / "forge-1.20.1" / "data" / "corecraft" / "recipes" / "ruby_from_block.json").read_text())
        self.assertEqual(shapeless["result"]["count"], 4)
        self.assertEqual(cov["recipes"], {"found": 3, "converted": 2, "unconverted": 1})
        self.assertTrue((gen / "bedrock" / "recipes" / "brew.json").is_file())
        self.assertTrue((gen / "forge-1.20.1" / "data" / "corecraft" / "loot_tables" / "entities" / "soldier.json").is_file())
        self.assertTrue((gen / "neoforge-1.21.1" / "data" / "corecraft" / "loot_table" / "entities" / "soldier.json").is_file())

    def test_zip_and_mcpack_inputs(self):
        bp_zip = zip_dir(self.bp, self.tmp / "bp.mcpack")
        rp_zip = zip_dir(self.rp, self.tmp / "rp.zip", prefix="CoreCraft_RP/")
        out = self.tmp / "out_zip"
        imp.run_import(bp_zip, rp_zip, out)
        self.assertEqual(snapshot(out), snapshot_after(self.bp, self.rp, self.tmp / "out_dir"))

    def test_mcaddon_autodetects_both_packs(self):
        addon = self.tmp / "core.mcaddon"
        bp_pack = zip_dir(self.bp, self.tmp / "inner_bp.mcpack")
        rp_pack = zip_dir(self.rp, self.tmp / "inner_rp.mcpack")
        with zipfile.ZipFile(addon, "w") as zf:
            zf.write(bp_pack, "inner_bp.mcpack")
            zf.write(rp_pack, "inner_rp.mcpack")
        out = self.tmp / "out_addon"
        cov = imp.run_import(addon, None, out)
        self.assertEqual(cov["behavior_packs"], 1)
        self.assertEqual(cov["resource_packs"], 1)
        self.assertEqual(cov["blocks"]["with_texture"], 2)
        self.assertEqual(snapshot(out), snapshot_after(self.bp, self.rp, self.tmp / "out_dir2"))

    def test_nested_mcaddon_inside_archive_is_recursively_extracted(self):
        bp_pack = zip_dir(self.bp, self.tmp / "nested_bp.mcpack")
        rp_pack = zip_dir(self.rp, self.tmp / "nested_rp.mcpack")
        nested_addon = self.tmp / "nested_addon.mcaddon"
        with zipfile.ZipFile(nested_addon, "w") as addon:
            addon.write(bp_pack, "nested_bp.mcpack")
            addon.write(rp_pack, "nested_rp.mcpack")
        outer_archive = self.tmp / "outer_source.zip"
        with zipfile.ZipFile(outer_archive, "w") as outer:
            outer.write(nested_addon, "packs/corecraft.mcaddon")

        out = self.tmp / "out_nested"
        coverage = imp.run_import(outer_archive, None, out)
        self.assertEqual(coverage["behavior_packs"], 1)
        self.assertEqual(coverage["resource_packs"], 1)
        self.assertEqual(coverage["entities"]["behavior_definitions"], 1)
        self.assertEqual(coverage["entities"]["client_definitions"], 1)

    def test_idempotent_and_deterministic(self):
        imp.run_import(self.bp, self.rp, self.out)
        first = snapshot(self.out)
        mtimes = {f: f.stat().st_mtime_ns for f in self.out.rglob("*") if f.is_file()}
        cov = imp.run_import(self.bp, self.rp, self.out)
        self.assertEqual(cov["_files_changed"], 0)
        self.assertEqual(snapshot(self.out), first)
        self.assertEqual({f: f.stat().st_mtime_ns for f in self.out.rglob("*") if f.is_file()}, mtimes)
        other = self.tmp / "other"
        imp.run_import(self.bp, self.rp, other)
        self.assertEqual(snapshot(other), first)

    def test_sorted_output_keys(self):
        imp.run_import(self.bp, self.rp, self.out)
        text = (self.out / "data" / "identifiers.json").read_text()
        parsed = json.loads(text)
        self.assertEqual(text, json.dumps(parsed, indent=2, sort_keys=True) + "\n")
        ids = [b["id"] for b in parsed["blocks"]]
        self.assertEqual(ids, sorted(ids))

    def test_zip_slip_rejected(self):
        bad = self.tmp / "bad.mcpack"
        with zipfile.ZipFile(bad, "w") as zf:
            zf.writestr("../escape.json", "{}")
        with self.assertRaises(imp.ImportError_):
            imp.run_import(bad, None, self.out)

    def test_missing_input_fails(self):
        self.assertEqual(imp.main(["--bp", str(self.tmp / "nope"), "--out", str(self.out)]), 2)

    def test_cli_runs(self):
        self.assertEqual(imp.main(["--bp", str(self.bp), "--rp", str(self.rp), "--out", str(self.out), "--json"]), 0)
        self.assertTrue((self.out / "generated" / "bedrock-import" / "coverage.json").is_file())

    def test_bp_without_rp(self):
        cov = imp.run_import(self.bp, None, self.out)
        self.assertEqual(cov["blocks"]["found"], 2)
        self.assertEqual(cov["blocks"]["with_texture"], 0)
        self.assertTrue((self.out / "generated" / "bedrock-import" / "assets" / "corecraft" / "blockstates" / "ruby_block.json").is_file())


def snapshot_after(bp, rp, out):
    imp.run_import(bp, rp, out)
    return snapshot(out)


if __name__ == "__main__":
    unittest.main()


class Wave5ImporterTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.tmp = Path(self._tmp.name)

    def tearDown(self):
        self._tmp.cleanup()

    def test_trailing_commas_and_block_comments(self):
        f = self.tmp / "trailing.json"
        f.write_text('{\n  /* block */\n  "a": [1, 2,],\n  "b": {"c": "x,}",},\n}\n', encoding="utf-8")
        self.assertEqual(imp.read_json(f), {"a": [1, 2], "b": {"c": "x,}" }})

    def test_namespace_sanitization(self):
        self.assertEqual(imp.java_id("cc:Ruby"), "corecraft:ruby")
        self.assertEqual(imp.java_id("cc_am:grass_overlay"), "corecraft:grass_overlay")
        self.assertEqual(imp.java_id("cca:thing"), "corecraft:thing")
        self.assertEqual(imp.java_id("stone"), "minecraft:stone")
        self.assertEqual(imp.java_id("minecraft:oak_planks"), "minecraft:oak_planks")
        self.assertRegex(imp.java_id("cc:Bad Name!"), r"^corecraft:[a-z0-9/._-]+$")

    def test_multi_pack_merge_without_duplicates(self):
        bp1 = make_bp(self.tmp / "a")
        rp1 = make_rp(self.tmp / "a")
        bp2 = make_bp(self.tmp / "b")
        rp2 = make_rp(self.tmp / "b")
        write(bp2 / "items" / "extra.json", {"minecraft:item": {"description": {"identifier": "cc_am:extra"},
                                                            "components": {"minecraft:icon": "ruby"}}})
        out = self.tmp / "out_multi"
        cov = imp.run_import([bp1, bp2], [rp1, rp2], out)
        ids = json.loads((out / "data" / "identifiers.json").read_text())
        self.assertEqual(cov["behavior_packs"], 2)
        self.assertEqual([b["id"] for b in ids["blocks"]], ["acacia_chair", "ruby_block"])
        self.assertIn("extra", [i["id"] for i in ids["items"]])
        extra = next(i for i in ids["items"] if i["id"] == "extra")
        self.assertEqual(extra["bedrock_identifier"], "cc_am:extra")
        self.assertEqual(cov["duplicates_skipped"]["blocks"], 2)

    def test_atlas_variations_and_blocks_json_mapping(self):
        bp = make_bp(self.tmp / "src")
        rp = make_rp(self.tmp / "src")
        write(rp / "textures" / "terrain_texture.json", {"texture_data": {
            "acacia_chair": {"textures": "textures/blocks/furniture/acacia_chair"},
            "ruby_block": {"textures": {"variations": [{"path": "textures/blocks/ruby_block", "weight": 1}]}},
        }})
        write(bp / "blocks" / "legacy.json", {"minecraft:block": {"description": {"identifier": "cc:legacy_block"},
                                                              "components": {}}})
        write(rp / "blocks.json", {"cc:legacy_block": {"textures": {"up": "ruby_block", "side": "ruby_block"}}})
        out = self.tmp / "out_atlas"
        cov = imp.run_import(bp, rp, out)
        self.assertEqual(cov["blocks"]["with_texture"], 3)
        a = out / "generated" / "bedrock-import" / "assets" / "corecraft"
        self.assertEqual((a / "textures" / "block" / "legacy_block.png").read_bytes(), PNG)
        self.assertEqual((a / "textures" / "block" / "ruby_block.png").read_bytes(), PNG)

    def test_recipe_validation_drops_unknown_ids_and_maps_aliases(self):
        bp = make_bp(self.tmp / "src")
        rp = make_rp(self.tmp / "src")
        write(bp / "recipes" / "alias.json", {"minecraft:recipe_shaped": {
            "description": {"identifier": "cc:alias_recipe"}, "pattern": ["P"],
            "key": {"P": {"item": "minecraft:planks"}}, "result": "cc:ruby"}})
        write(bp / "recipes" / "future.json", {"minecraft:recipe_shapeless": {
            "description": {"identifier": "cc:future_recipe"},
            "ingredients": [{"item": "minecraft:pale_oak_planks"}], "result": "cc:ruby"}})
        out = self.tmp / "out_recipes"
        cov = imp.run_import(bp, rp, out)
        gen = out / "generated" / "bedrock-import" / "forge-1.20.1" / "data" / "corecraft" / "recipes"
        alias = json.loads((gen / "alias_recipe.json").read_text())
        self.assertEqual(alias["key"]["P"], {"item": "minecraft:oak_planks"})
        self.assertFalse((gen / "future_recipe.json").exists())
        self.assertEqual([s["id"] for s in cov["skipped_recipes"]], ["cc:brew", "cc:future_recipe"])

    def test_wearable_profiles_preserve_source_slots_and_stack_defaults(self):
        bp = make_bp(self.tmp / "src")
        rp = make_rp(self.tmp / "src")
        out = self.tmp / "out_wearables"
        write(bp / "items" / "iron_cap.json", {
            "minecraft:item": {
                "description": {"identifier": "cc:iron_cap"},
                "components": {
                    "minecraft:wearable": {
                        "slot": "slot.armor.head",
                        "protection": 3,
                        "hides_player_location": True,
                        "dispensable": False,
                    },
                },
            },
        })
        write(bp / "items" / "cloth_mask.json", {
            "minecraft:item": {
                "description": {"identifier": "cc:cloth_mask"},
                "components": {
                    "minecraft:wearable": {"slot": "slot.armor.body", "protection": 1},
                    "minecraft:max_stack_size": {"value": 8},
                },
            },
        })
        write(bp / "items" / "offhand_charm.json", {
            "minecraft:item": {
                "description": {"identifier": "cc:offhand_charm"},
                "components": {
                    "minecraft:wearable": {"slot": "slot.weapon.offhand"},
                    "minecraft:max_stack_size": {"value": 16},
                },
            },
        })
        write(bp / "items" / "invalid_wearable.json", {
            "minecraft:item": {
                "description": {"identifier": "cc:invalid_wearable"},
                "components": {
                    "minecraft:wearable": {"slot": "slot.armor.invalid", "protection": 5},
                },
            },
        })

        cov = imp.run_import(bp, rp, out)
        identifiers = json.loads((out / "data" / "identifiers.json").read_text())
        items = {entry["id"]: entry for entry in identifiers["items"]}

        self.assertEqual(items["iron_cap"]["wearable_slot"], "slot.armor.head")
        self.assertEqual(items["iron_cap"]["wearable_protection"], 3)
        self.assertEqual(items["iron_cap"]["max_stack_size"], 1)
        self.assertEqual(
            items["iron_cap"]["wearable_source_file"],
            "bedrock/behavior_packs/0/items/iron_cap.json",
        )
        preserved_source = (
            out / "generated" / "bedrock-import" / "bedrock" / "behavior_packs"
            / "0" / "items" / "iron_cap.json"
        )
        self.assertTrue(preserved_source.is_file())
        self.assertEqual(
            json.loads(preserved_source.read_text())["minecraft:item"]["description"]["identifier"],
            "cc:iron_cap",
        )
        self.assertTrue(items["iron_cap"]["wearable_hides_player_location"])
        self.assertFalse(items["iron_cap"]["wearable_dispensable"])

        self.assertEqual(items["cloth_mask"]["wearable_slot"], "slot.armor.body")
        self.assertEqual(items["cloth_mask"]["wearable_protection"], 1)
        self.assertEqual(items["cloth_mask"]["max_stack_size"], 8)

        self.assertEqual(items["offhand_charm"]["wearable_slot"], "slot.weapon.offhand")
        self.assertEqual(items["offhand_charm"]["max_stack_size"], 16)
        self.assertNotIn("wearable_slot", items["invalid_wearable"])
        self.assertEqual(cov["wearables"]["component_count"], 4)
        self.assertEqual(cov["wearables"]["mapped_count"], 3)
        self.assertEqual(
            {entry["id"] for entry in cov["wearables"]["items"]},
            {"iron_cap", "cloth_mask", "offhand_charm"},
        )

    def test_weapon_archetypes(self):
        self.assertEqual(imp.weapon_archetype("iron_javelin", {}), "lunge")
        self.assertEqual(imp.weapon_archetype("iron_battle_axe", {}), "heavy")
        self.assertEqual(imp.weapon_archetype("iron_scythe", {}), "sweep")
        self.assertIsNone(imp.weapon_archetype("slingshot", {}))
        self.assertIsNone(imp.weapon_archetype("iron_sword", {}))
