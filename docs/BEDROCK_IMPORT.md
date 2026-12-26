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
| `data/identifiers.json` | Schema version 1, sorted entries: `blocks`, `items`, `entities` (each `{id, bedrock_identifier, java_id, texture?}`), `recipes`, `loot_tables`. |
| `generated/bedrock-import/assets/corecraft/blockstates/` | Blockstate JSON per block. |
| `generated/bedrock-import/assets/corecraft/models/block/` | `cube_all` block models (custom Bedrock geometry needs manual Blockbench conversion). |
| `generated/bedrock-import/assets/corecraft/models/item/` | Block-item models and `item/generated` models. |
| `generated/bedrock-import/assets/corecraft/textures/{block,item}/` | Textures resolved through `terrain_texture.json` / `item_texture.json`. |
| `generated/bedrock-import/assets/corecraft/lang/en_us.json` | `tile.`/`item.`/`entity.` lang keys converted to Java keys; RP overrides BP. |
| `generated/bedrock-import/forge-1.20.1/data/corecraft/{recipes,loot_tables}/` | Converted shaped/shapeless/furnace recipes and copied loot tables. |
| `generated/bedrock-import/neoforge-1.21.1/data/corecraft/{recipe,loot_table}/` | Same for 1.21 (singular folders, `id` result format). |
| `generated/bedrock-import/bedrock/` | Verbatim Bedrock recipes, loot tables, and RP textures for manual conversion. |
| `generated/bedrock-import/coverage.json` | Parity/coverage report, also printed to stdout. |

## Rules

- Bedrock namespace `cc:` maps to Java namespace `corecraft:`. `minecraft:` overrides are counted and skipped.
- Only identifiers present in the source packs are emitted.
- Output is deterministic (sorted keys, stable ordering) and idempotent: unchanged files are not rewritten.
- Generated assets are staged under `generated/` for review before being copied into loader resources.

## Current status

The original Bedrock BP/RP is not in this repository, so the checked-in `data/identifiers.json` is an empty schema-version 1 document. Once the packs are provided, run the command above and review `generated/bedrock-import/coverage.json`.
