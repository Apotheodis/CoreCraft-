# Mod Compatibility

**Targets:** Forge 1.20.1 (Java 17) and NeoForge 1.21.1 (Java 21).  
**Policy:** Core Craft should remain useful without optional companion mods. Compatibility is built around vanilla registries, recipe/data-pack formats, entity and item contracts, and narrow optional integrations—not hard dependencies or broad mixins.

This document deliberately separates **implemented**, **automatically checked**, and **not yet runtime-verified** compatibility. A mod listing in the matrix is a test target, not a blanket guarantee.

## Compatibility contract

1. Core Craft's only required runtime library beyond its loader/Minecraft target is AzureLib 3.2+ for the current entity rendering pipeline.
2. Optional integrations must be gated by mod ID/config and isolated from common/server bootstrap. If an optional API is absent, changed, or linkage-incompatible, Core Craft must continue with its vanilla fallback.
3. Prefer vanilla item/entity/block registries, tags, recipes, loot tables, attributes, and saved-data APIs. Avoid rejecting third-party content solely because its item/entity class belongs to another mod.
4. Keep client renderer and UI classes behind client-only event subscribers. A dedicated server must not need JEI, EMI, Jade, Embeddium, Oculus, or any other client-only mod to load Core Craft.
5. Treat client visual optimization/shader mods separately from server gameplay mods. Client-only mods must not become packet or registry requirements for a dedicated server.
6. Use an optional public API only when Core Craft actually consumes it. Do not add metadata dependencies merely to advertise a mod as compatible.
7. Use mixins/access transformers only when a stable public API or event cannot express the required behavior. Any such hook needs isolated compatibility tests for the affected loader and companion mods.

## Current project integration status

| Integration / dependency | Forge 1.20.1 | NeoForge 1.21.1 | Actual status |
|---|---|---|---|
| Minecraft + loader | Required | Required | Build and headless GameTests are part of CI. |
| AzureLib 3.2+ | Required | Required | Runtime dependency for the current animated entity renderer pipeline. |
| Better Combat | Resource-based | Resource-based | Core Craft weapon-attribute JSON is present for both loaders; Python tests validate the full weapon mapping and loader-resource parity. Real attack arcs, hitboxes, offhand handling, and multiplayer combat still need mixed-mod runtime tests. |
| Fancy Tab Sections 7.0+ | Optional, client | Optional, client | Direct creative-tab extension is isolated behind config + mod-ID detection. Registration now catches optional API linkage/runtime failures and falls back to the standard Core Craft tab. |
| FTB Quests | Optional, 2001.4+ | Optional, 2101.1+ | The bridge remains optional and submits the documented FTB progress command only for explicitly configured quest ID mappings when a Core Craft quest is turned in. No mappings are assumed or generated, and Core Craft does not independently verify external command acceptance; Core Craft progression and Ruby rewards remain authoritative when FTB Quests is absent or fails. |
| Curios API | Candidate | Candidate | No direct API integration yet. Inventory/equipment behavior must not assume Curios slots exist. |
| JEI / EMI | Candidate | Candidate | No direct viewer plugin yet. Recipes/items are registered through normal game registries; recipe-display behavior with both viewers remains to be smoke-tested. |
| Jade | Candidate | Candidate | No provider/plugin yet. Standard entity/block data is the expected baseline; custom tooltip integration is not implemented. |
| Create | Candidate | Candidate | No Create API dependency or mixin. Registry, block-state, loot, and recipe compatibility needs contraption/kinetic runtime tests. |
| Farmer's Delight | Candidate | Candidate | No integration dependency. Modded food/ingredient recipes and tags need cross-mod tests. |
| Embeddium | Candidate | Candidate | Client rendering compatibility target; no renderer mixin/API integration. |
| Oculus | Candidate on 1.20.1 | Not currently listed as a 1.21.1 target | Shader/client test target for Forge 1.20.1. Do not infer 1.21.1 NeoForge support from the 1.20.1 project page. |
| ModernFix / FerriteCore | Candidate | Candidate | Performance/server-client stress targets; no direct API coupling. |

## Version-aware test targets

The following projects publish builds for the relevant game/loader families according to their current project/version pages. Pin exact files when constructing a test pack; do not resolve a floating "latest" version during a reproducible run.

| Family | Forge 1.20.1 target | NeoForge 1.21.1 target | Primary compatibility surface |
|---|---|---|---|
| Better Combat | 1.9.0+1.20.1-forge | 2.3.0+1.21.1-neoforge (or newer compatible 1.21.1 release) | Weapon attribute loading, entity attack flow, secondary attacks, server/client parity |
| Curios API | 5.11.0+1.20.1 | 9.6.x+1.21.1 | Optional accessory slots, equipment transfer, slot capability presence/absence |
| Create | 6.0.8+mc1.20.1 | 6.0.10+mc1.21.1 | Block/item registration, contraptions, collision, loot and recipes |
| Farmer's Delight | 1.20.1 Forge release | 1.21.1 NeoForge release | Food items, tags, recipes, villager inventory interactions |
| JEI | 1.20.1 Forge release | 1.21.1 NeoForge release | Recipe and item visibility, client-only loading |
| EMI | 1.1.24+1.20.1+forge | 1.1.24+1.21.1+neoforge | Recipe viewer, JEI coexistence, client-only loading |
| Jade | 1.20.1 Forge release | 1.21.1 NeoForge release | Entity/block tooltip integration, client/server data requests |
| Embeddium | 0.3.31+mc1.20.1 | 1.0.15+mc1.21.1 | Entity/block rendering, particles, resource reload and UI |
| Oculus | Current 1.20.1 Forge build | No 1.21.1 target recorded | Shader loading, entity models, particles and world rendering |
| ModernFix / FerriteCore | Current 1.20.1 Forge builds | Current 1.21.1 NeoForge builds | Startup, memory, registries, datapacks, dedicated-server stability |

These are test-pack pins, not declared Core Craft dependencies. Recheck their release pages before each compatibility campaign because mod files and loader support can change independently.

## Automated optional-integration boundary checks

The compatibility-contract Python test suite also guards the optional-integration
boundary in both loader source trees. Fancy Tab Sections API references must remain
confined to its integration bridge and section implementation, and FTB Quests class
names must remain confined to the reflective `FtbQuestsBridge`. The loader entrypoints
must gate Fancy Tab Sections by mod ID and catch linkage/runtime failures so the
vanilla creative tab and standalone progression remain available. These are
source-level regression checks; they do not replace mixed-mod runtime testing.

## Required compatibility test profiles

Run the following in both loader lanes where a compatible release exists. Use a clean world for startup tests and a disposable copy for data/world migration tests.

### Baseline and optional dependency behavior

- Core Craft + AzureLib only.
- Fancy Tab Sections absent, present, disabled by config, and deliberately API-incompatible: Core Craft must start; the standard creative tab remains available.
- FTB Quests absent and present. Verify Core Craft advancement progression either way; with a configured mapping, confirm the mapped FTB quest completes for the correct player and Core Craft rewards are delivered exactly once.
- Dedicated server with no client-only mods installed; client with the same required content set plus client-only UI/rendering mods.

### Content and gameplay

- Better Combat: every custom weapon attribute resolves; attack arcs/hitboxes, cooldowns, offhand/shields, ranged weapons, secondary attacks, and dedicated-server authority.
- Curios: absent/present slot capabilities; no item loss or invalid equipment slot writes.
- Create: Core Craft blocks/items in contraptions where mechanically appropriate; no invalid block entities, collision shapes, or tick crashes.
- Farmer's Delight: recipe viewer visibility, recipe input tags, food properties, villager inventory and pickup behavior.
- JEI + EMI separately and together: all Core Craft items/recipes visible; no server-side class loading.
- Jade: entity tooltip data and server query handling; no client class loading on dedicated server.

### Client rendering and performance

- Embeddium alone; Embeddium + Oculus on the Forge 1.20.1 profile; shader-off and shader-on.
- ModernFix and FerriteCore together; test cold/warm startup, resource reload, entity rendering, particles, and world exit/re-entry.
- Validate AzureLib animated entities, projectile renderers, custom boats, translucent textures, and particle registration.
- Capture logs, shader/compiler details, screenshots, frame-time data, and memory measurements. A successful boot alone is not a visual/performance pass.

### Dedicated server and modpack behavior

- Create/Farmer's Delight/Curios/FTB Quests installed server-side with a vanilla client that has the required gameplay content.
- Client-only mods installed only on the client. Join, disconnect, death/respawn, dimension change, chunk unload/reload, and restart.
- Datapack reload with additional items, recipes, tags, and entity definitions. Test recipe/tag collisions and registry reload ordering.
- KubeJS/CraftTweaker are future integration targets for pack authors; Core Craft must not require them, and scripts must not be able to bypass server-authoritative inventory or reward logic.

## Evidence labels

- **CI verified:** current automated importer, loader build, packaged GameTest, and headless runtime checks.
- **Source checked:** resource layout, metadata, or API usage statically inspected.
- **Runtime verified:** exact companion-mod files were installed together and the scenario was exercised in the native loader.
- **Not verified:** planned test target or architecture-only expectation.

Never upgrade a row to runtime verified from a standalone Core Craft run. Store exact mod versions, loader version, Java version, test profile, logs, and failure/known-issue links with each mixed-mod run.

## Current CI baseline (2026-12-31)

Main includes PR #96 (follow-owner), PR #103 (random-fly), and PR #106 (share-items).

- **Feature-branch validation:** PR #106 workflow [#52941868763](https://github.com/Apotheodis/CoreCraft-/actions/runs/52941868763), exact head `21a5a3c3428599b1ded524d71280a2a7ecf80f58`, passed 123 importer tests, source-pack reconstruction, and 63/63 registered GameTests on both Forge 1.20.1 and NeoForge 1.21.1. All three share_items GameTests passed on both loaders.
- **Post-merge main validation:** workflow [#52947370714](https://github.com/Apotheodis/CoreCraft-/actions/runs/52947370714), exact main head `d9f8982374fddc1cf536035291a0c1286ee91006`, passed importer tests, source-pack reconstruction, Forge 1.20.1 build/runtime/GameTests, and NeoForge 1.21.1 build/package. The NeoForge verifier reported 63 registered, 62 passed, zero explicit failed tests, and one missing completion: `groundedfollowownerusessourcetamingeventanddistances`. The NeoForge log recorded the server running 106 ticks behind while its 50-test batch was starting. This is consistent with a runner/tick-budget timing issue, but the root cause is not yet proven; do not describe the post-merge main run as all-green until a full rerun passes.
- The compatibility PR's own exact-head CI will validate these docs/contracts and rerun both loader suites.

These CI results validate Core Craft with the repository's pinned build/runtime dependencies only. They do **not** establish runtime compatibility with the external mod combinations listed above; those require separate mixed-mod profiles with exact companion-mod files installed.

## External project references

- Better Combat: https://modrinth.com/mod/better-combat
- Curios API: https://modrinth.com/mod/curios
- Create: https://modrinth.com/mod/create
- Farmer's Delight: https://modrinth.com/project/farmers-delight
- JEI: https://modrinth.com/mod/jei
- EMI: https://modrinth.com/mod/emi
- Jade: https://modrinth.com/mod/jade
- Embeddium: https://modrinth.com/mod/embeddium
- Oculus: https://modrinth.com/mod/oculus
- ModernFix: https://modrinth.com/mod/modernfix
- FerriteCore: https://modrinth.com/mod/ferrite-core
