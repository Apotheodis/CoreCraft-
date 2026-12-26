# Changelog

## [Unreleased]

### Added (Wave 4)
- Data-driven quest system: `QuestRegistry` loads `data/corecraft/quests/*.json` (4 professions: farming, fishing, adventure, mining; 5 tiers: common, uncommon, rare, epic, legendary) with collect or kill objectives and tiered Ruby rewards (2/4/7/12/20). Invalid files are skipped and the built-in set is used when no valid definition loads.
- `QuestSavedData` stores per-player active quests, kill progress, and completed quests in `corecraft_quests.dat`. Tiers unlock in order within each profession.
- `corecraft:ruby` currency item with a 16x16 texture, item model, creative tab entry (also the tab icon), and `en_us` name.
- Quest Master entity (`corecraft:quest_master`): interacting turns in every ready quest for Rubies, hands out the next quest tier per profession, notifies the optional FTB Quests bridge, and opens the Ruby Market (`data/corecraft/trades/ruby_market.json`, 7 offers bought with Rubies).
- `/corecraft` command with `status`, `quests [list|accept|complete <id>]`, `portals`, and `reload` for in-game testing. Reload requires permission level 2.
- `selfTest` extended to 98 checks covering the 20-quest matrix, monotonic rewards, quest validation failures, SavedData NBT round-trip, and Ruby Market parsing.

### Added (Wave 3)
- Villager soldier recruitment: sneaking and interacting with an Advanced Villager while holding an eligible non-legendary weapon (bows, crossbows, swords, axes, tridents, spears, slingshots, `#corecraft:soldier_weapons`, or `extraSoldierWeapons`) converts it into an Advanced Soldier at the same position, equipped with that weapon. Survival players spend one weapon. Legendary items (`#corecraft:legendary_weapons`, the `corecraft_legendary` item data flag, or `legendaryWeapons`) are excluded.
- Soldiers pick up nearby dropped armor every second and equip a piece only when its defense plus toughness beats the worn piece, dropping the replaced piece so no item is lost.
- Goat horn rally: using a goat horn rallies friendly Core Craft soldiers within `goatHornRallyRadius` (default 32, clamped 8-96). Rallied soldiers move their guard anchor to the player and follow for 30 seconds.
- `selfTest` extended to 71 checks covering weapon eligibility, legendary exclusion, armor upgrade scoring, and rally radius filtering.

### Added (Wave 2)
- `tools/import_bedrock_pack.py`: ingests Bedrock BP/RP directories, `.zip`, `.mcpack`, and `.mcaddon` archives; writes schema-versioned, sorted `data/identifiers.json`; generates blockstates, block/item models, lang, textures, and loader-specific recipes/loot tables; prints a coverage summary. Covered by `tools/test_import_bedrock_pack.py`.
- Persistent `PortalSystem`: portal positions and cross-dimension links stored in world SavedData, restored on level load, with per-entity teleport cooldowns and safe destination checks.
- `CoreCraftConfig` (`config/corecraft.json`) controlling soldier scaling, patrol radius, hostile guarding, portal cooldown, particle density, and optional integration toggles.
- Soldier guard/patrol AI around a saved home, alert-others retaliation, optional hostile targeting, and configurable health/damage.
- Data-driven `VillagerTradeSystem` reading `data/corecraft/trades/corecraft_villager.json` with built-in fallback trades.
- Vanilla advancements (root, furnish home, light the stand, beyond the portal) and a reflection-safe optional `FtbQuestsBridge`.
- `selfTest` Gradle task on both loaders (40 deterministic checks).
- `docs/BEDROCK_IMPORT.md`, `CONTRIBUTING.md`, `SECURITY.md`, `.editorconfig`, and a merge request template.

### Changed
- `data/identifiers.json` now uses schema version 1 with empty sorted arrays instead of an info-only object.
- `docs/ARCHITECTURE.md` rewritten to describe the implemented systems.

### Fixed
- Forge 1.20.1 did not apply ForgeGradle, had no Gradle wrapper, and shipped a mods.toml with no [[mods]] entry, so the project could not produce a loadable mod.
- NeoForge 1.21.1 compiled an empty registration path and a metadata file that never declared the corecraft mod.
- AzureLib 3.2 removed the GeckoLib-style GeoEntity / GeoModel API used by the skeleton. Animated soldier rendering now uses AzEntityRenderer and AzEntityAnimator.
- AdvancedSoldier extended Mob while using PathfinderMob goals.
- Fancy Tab Sections section class did not implement render.
- The temple structure set referenced structures that are not defined, which can fail datapack loading.
- Particle types had no client providers or particle description files.

### Added
- Loadable sample content on both loaders: two blocks, creative tab, portal particles, arctic soldier, animated soldier, arctic villager, and mesa villager.
- Villager trade tables are applied by AdvancedVillager.
- Soldier retaliation AI and packed, dimension-scoped portal tracking.
- tools/setup_libs.sh downloads the pinned AzureLib and Fancy Tab Sections jars from Modrinth.

### Notes
- The Bedrock behavior pack is not in this repository. data/identifiers.json does not contain the advertised 657 block, 654 item, and 267 entity identifiers, so the full content registry cannot be generated yet.
