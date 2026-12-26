# Changelog

## [Unreleased]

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
