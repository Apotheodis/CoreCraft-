# Bedrock Import Pipeline

`tools/import_bedrock_pack.py` ingests Core Craft Bedrock behavior and resource packs and generates normalized identifiers plus Java-ready assets.

## Usage

```bash
python3 tools/import_bedrock_pack.py --bp <BP dir | .zip | .mcpack | .mcaddon> [--rp <RP dir | .zip | .mcpack>] --out .
python3 tools/import_bedrock_pack.py --bp core-craft.mcaddon --out . --json   # machine-readable coverage
python3 -m unittest discover -s tools -p 'test_*.py'                          # importer tests
```

`.mcaddon` archives that contain nested `.mcpack` files are unpacked automatically, and behavior/resource packs are detected from `manifest.json` module types. Archive entries with absolute or `..` paths are rejected.

## Outputs

| Path | Content |
| --- | --- |
| `data/identifiers.json` | Schema version 1, sorted entries: `blocks`, `items`, `entities`, `recipes`, `loot_tables`. Entity entries include `behavior_file` and, when present, `client_entity_file` paths into the preserved source tree. |
| `generated/bedrock-import/assets/corecraft/blockstates/` | Blockstate JSON per block. |
| `generated/bedrock-import/assets/corecraft/models/block/` | `cube_all` block models (custom Bedrock geometry needs manual Blockbench conversion). |
| `generated/bedrock-import/assets/corecraft/models/item/` | Block-item models and `item/generated` models. |
| `generated/bedrock-import/assets/corecraft/textures/{block,item}/` | Textures resolved through `terrain_texture.json` / `item_texture.json`. |
| `generated/bedrock-import/assets/corecraft/lang/en_us.json` | `tile.`/`item.`/`entity.` lang keys converted to Java keys; RP overrides BP. |
| `generated/bedrock-import/forge-1.20.1/data/corecraft/{recipes,loot_tables}/` | Converted shaped/shapeless/furnace recipes and copied loot tables. |
| `generated/bedrock-import/neoforge-1.21.1/data/corecraft/{recipe,loot_table}/` | Same for 1.21 (singular folders, `id` result format). |
| `generated/bedrock-import/bedrock/behavior_packs/{n}/` | Verbatim behavior-pack entity definitions and spawn rules, grouped by source pack. |
| `generated/bedrock-import/bedrock/resource_packs/{n}/` | Verbatim resource-pack client entity definitions, geometry, animations, render controllers, attachables and entity textures. |
| `generated/bedrock-import/bedrock/` | Verbatim Bedrock recipes and loot tables for manual conversion. |
| `generated/bedrock-import/coverage.json` | Parity/coverage report, also printed to stdout. |

## Rules

- Bedrock namespace `cc:` maps to Java namespace `corecraft:`. `minecraft:` overrides are counted and skipped.
- Only identifiers present in the source packs are emitted.
- Output is deterministic (sorted keys, stable ordering) and idempotent: unchanged files are not rewritten.
- Generated assets are staged under `generated/` for review before being copied into loader resources.

## Current status

The original Bedrock BP/RP is not in this repository. The checked-in `data/identifiers.json` contains previously imported identifiers, but it does not contain the original entity behavior, client definitions, geometry or animations. Supply the original packs to preserve those source files with the importer, then review the entity coverage counts and `generated/bedrock-import/coverage.json` before implementing Java entity behavior and renderers.
