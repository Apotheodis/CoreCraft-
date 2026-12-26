# Core Craft Java Port — Roadmap

The earlier stage notes marked phases 1-50 complete. That status was not accurate: the repository was a skeleton, Forge could not build, and NeoForge did not register content.

## Done in the buildable vertical slice
- Forge 1.20.1 and NeoForge 1.21.1 produce loadable jars.
- Sample blocks, creative tab, portal particles, soldiers, and custom villagers register and load.
- AzureLib 3.2 renderer path is wired for animated_soldier.
- Fancy Tab Sections is optional and isolated.
- FTB Quests is optional because no quest API is called yet.

## Still missing
- Original Bedrock BP/RP and main.js are not in the repository, so the full 657 / 654 / 267 content set cannot be generated from source.
- Converted Bedrock models, textures, sounds, structures, and trade tables.
- FTB Quests chapter content.
- Gameplay parity for scripted survival systems.

## Wave 2 (systems, importer, tests)
- Bedrock BP/RP ingestion and generator pipeline: `tools/import_bedrock_pack.py` with unittest suite.
- Persistent dimension-scoped portals (SavedData), per-entity cooldowns, safe destination checks.
- `CoreCraftConfig` JSON config with clamping.
- Soldier guard/patrol/retaliation AI with configurable combat stats.
- Data-driven villager trades with fallback defaults.
- Vanilla advancements on both loaders and reflection-safe optional FTB Quests bridge.
- Deterministic `selfTest` Gradle task on both loaders.
- Repository docs: architecture, Bedrock import, contributing, security, editorconfig, MR template.

## Wave 5 (Bedrock content ingestion, bulk registration, controls)
- Imported v1.2.10 + v1.0.2 addon: 672 blocks, 664 items, 281 entities cataloged, 1,110 textures, 734/763 recipes.
- Bulk block/item registration from bundled `data/corecraft/identifiers.json` on both loaders.
- Recruitment changed to Sneak + Attack (left-click); right-click stays for trading.
- Hold Right-Click secondary attacks for 29 imported weapons.

## Next
- Entity registration and AzureLib models for the 281 cataloged Bedrock entities.
- Bedrock geometry to Java block models for custom-geometry furniture (currently rendered as cubes, crosses for plants).
- Loot table conversion (Bedrock loot tables are kept verbatim only), structures/worldgen, and script-driven block interactions.

## Wave 3 (soldier recruitment, armor pickup, goat horn rally)
- Sneak + eligible non-legendary weapon converts an Advanced Villager into an Advanced Soldier.
- Soldiers equip better dropped armor and drop the replaced piece.
- Goat horn rallies nearby soldiers within `goatHornRallyRadius`.

## Wave 4 (quests, Quest Master, Rubies, Ruby Market, /corecraft)
- 4x5 data-driven quests with world-saved per-player progress.
- Ruby currency, Quest Master turn-in and Ruby Market.
- /corecraft status, quests, portals, reload commands.
