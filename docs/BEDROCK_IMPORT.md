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

## Uploaded source packs and audit

The repository now contains the original source archives:

- `core-craft_v1.2.10.zip 2.001`, `2.002`, and `2.003`: split archive parts for the main Core Craft add-on. `tools/import_repository_sources.py` concatenates them in numeric order and validates the ZIP CRCs before invoking the importer.
- `core-craft-ambience_v1.0.2.mcaddon`: the Ambience add-on. It is imported separately so its content is not silently merged into the main pack.

Run the repository-source audit with:

```bash
python3 tools/import_repository_sources.py --out artifacts/corecraft-source-analysis
```

The audit imports both source archives into temporary directories, leaving tracked loader resources untouched. It writes `source-import-report.json`, per-pack coverage reports, and `entity-source-index.json`. GitHub Actions publishes these as the `corecraft-source-import-audit` workflow artifact. The version-2 entity index preserves exact root component values, component-group component payloads, event definitions, and per-entity event action counts alongside the source behavior component keys, spawn rules, client render references, geometry bones/cubes, animation definitions, and render-controller file references.

The index exposes separate root-component and component-group component frequencies (entity counts) plus event action frequencies (action-node counts). This is important for behavior conversion: component groups often represent stateful roles or equipment variants, and events add/remove groups or trigger other transitions. Implementations should consume the group/event payloads, not infer these transitions from entity names or from component presence alone.

### Main-pack import baseline

The 1.2.10 main pack currently imports as one behavior pack and one resource pack:

| Content | Imported / preserved |
| --- | ---: |
| Blocks | 657 |
| Items | 654 |
| Entity behavior definitions | 279 |
| Resource-pack client entity definitions | 271 |
| Spawn-rule files | 38 |
| Geometry-bearing model JSON files | 262 |
| Geometry identifiers | 282 |
| Animation JSON files | 71 |
| Render-controller JSON files | 54 |
| Recipes found / converted | 762 / 733 |
| Loot tables preserved verbatim | 510 |
| English localization entries | 4,089 |
| Referenced PNG textures copied | 1,086 |

Of the 279 behavior entities, 266 have a matching client-entity definition and 255 resolve to at least one preserved geometry identifier. Thirteen behavior entities have no matching client definition; eleven geometry references remain unresolved. Five client definitions are not linked to a behavior entity identifier. These gaps are retained in the audit instead of being filled with guessed assets.

Twenty-nine recipes are retained in the Bedrock source but are not converted because their referenced item identifiers are not present in the target vanilla reference list. The 510 Bedrock loot tables are also preserved verbatim for manual schema conversion; they are not valid Java loot tables merely because they are JSON files.

### Ambience add-on baseline

The Ambience 1.0.2 archive imports independently as one behavior pack and one resource pack: 15 blocks, 10 items, 2 entity definitions, 2 animation files, 3 geometry-bearing model files, and 1 converted recipe. Its assets remain a separate source set pending an explicit integration design.

### Conversion status

Importing and preserving source files is not the same as implementing Java parity. Bedrock AI components, component-group/event transitions, Molang scripts, render controllers, geometry and animations still need explicit Java-side conversion and runtime validation. Use the audit index as the source of truth when selecting the next entity implementation slice; do not replace missing source data with name-based assumptions.
