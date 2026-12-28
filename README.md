# Core Craft Java Port

Port of the Core Craft (CCR) Bedrock add-on to Forge 1.20.1 and NeoForge 1.21.1.

**Status: Source packs imported; both loaders build and pass headless client/world-load validation.** The repository contains the original Core Craft 1.2.10 behavior/resource packs and the v1.0.2 ambience add-on.

| Content | Current baseline |
| --- | ---: |
| Blocks registered | 672 (657 base + 15 addon) |
| Items registered | 664 (654 base + 10 addon), including 311 block items and 353 standalone items |
| Entities cataloged and registered | 281 (279 main pack + 2 addon); most still use profile-backed transitional classes |
| Main-pack behavior definitions preserved | 279 |
| Main-pack entity client definitions | 271 |
| Default entity model/texture mappings exported | 252 |
| AzureLib geometry resources exported | 68 |
| Referenced PNG textures exported for entity renderers | 116 |
| Bedrock animation files preserved and indexed | 71 |
| Render-controller files preserved and indexed | 54 |
| Recipes converted and installed | 734 of 763 |
| Referenced content textures copied by the importer | 1,110 |

The entity rendering pipeline uses source-derived geometry and texture assets through AzureLib. Direct animation aliases and source-gated idle/walk/death states are wired; the full Bedrock Molang and render-controller condition systems are not yet implemented.

Villager Soldier recruitment is **Sneak + Attack (left-click)** on an Advanced Villager while holding an eligible non-legendary weapon. Recruited soldiers with vanilla bows or Core Craft slingshots use ranged combat; other supported weapons use melee combat. Crossbows remain eligible for recruitment but are not yet mapped to the Bedrock archer groups. Swordsmen with an offhand shield use the source-based timed block cycle, including projectile reflection and axe countering. Core Craft melee weapons with secondary attacks fire them by **holding Right-Click** and releasing after 10 ticks. The Ender Bat now uses a dedicated flying ranged-combat runtime and launches its source-mapped purple-orb projectile at players, iron golems, and wandering traders.

## Build

```bash
./tools/setup_libs.sh
cd forge-1.20.1 && ./gradlew clean build --no-configuration-cache
cd ../neoforge-1.21.1 && ./gradlew clean build
```

Outputs:

- `forge-1.20.1/build/libs/corecraft-forge-1.20.1-0.1.0.jar`
- `neoforge-1.21.1/build/libs/corecraft-0.1.0.jar`

AzureLib 3.2 is required at runtime. Fancy Tab Sections and FTB Quests are optional.

See `CHANGELOG.md`, `docs/ROADMAP.md`, `docs/BEDROCK_IMPORT.md`, and `docs/ENTITY_PROFILES.md`.
