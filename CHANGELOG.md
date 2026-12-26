# Changelog

## [Unreleased]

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
