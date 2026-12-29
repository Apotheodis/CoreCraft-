# Changelog

## [Unreleased]

### Added
- Generic `minecraft:behavior.hurt_by_target` now supports source `entity_types` objects and arrays through a filtered retaliation goal. It checks the last attacker against the shared Bedrock filter evaluator and per-entry distance limits before setting a target; unsupported filters remain fail-closed. Forge and NeoForge GameTests verify a deer rejects a zombie but retaliates against a bear.
- Generic entities now adapt source `minecraft:behavior.avoid_mob_type` components into filter-aware `AvoidEntityGoal`s, respecting per-entity distance limits and walk/sprint speed multipliers. The shared Bedrock filter evaluator determines eligible entities; malformed or unsupported entries fail closed. Forge and NeoForge GameTests cover the source quest NPC avoiding a zombie.
- Generic entities now support source-defined `minecraft:behavior.nearest_attackable_target` using each `entity_types` entry's distance limit and the shared Bedrock filter evaluator. Vanilla target families are mapped conservatively from Java entity types; unsupported filter predicates and malformed entries fail closed. Forge and NeoForge GameTests verify the bear targets a fox while rejecting a nearer zombie.
- Generic `CoreCraftEntity` instances now build a safe, source-driven AI subset from root components and active component groups: float, look-at-player, random-look-around, random-stroll, panic, filtered-safe hurt-by-target, melee attack, and item temptation. Goals rebuild when component groups change and after NBT load; unsupported behavior/filter configurations remain unimplemented rather than being broadened.
- Bedrock timer `time_down_event.filters` now reuses the shared event-filter evaluator on both loaders, including `all_of`, `any_of`, `none_of`, `has_target`, `target_distance`, and typed entity-property predicates. Conditional events remain self-targeted and unsupported predicates still fail closed; Forge and NeoForge GameTests cover false and true filter outcomes.
- Generic CoreCraft entities now execute the audited unfiltered Bedrock `minecraft:timer` subset on both loaders. Root and active component-group timers support numeric and random-range durations, looping, self-targeted events, group-removal cancellation, and NBT persistence; conditional timer filters remain fail-closed pending filter-runtime integration. Forge and NeoForge GameTests cover event dispatch and cancellation.
- Bedrock `queue_command` now supports the source-used `replaceitem entity @s slot.weapon.mainhand 0 <item>` form on both loaders, including vanilla/Core Craft item ID resolution and `air` slot clearing; selectors and other slot mutations remain fail-closed and are covered by GameTests.
- Bedrock `playsound` now resolves every remaining vanilla sound name used by the source pack on both loaders: `random.eat` → `entity.generic.eat`, `mob.cat.eat` → `entity.cat.eat`, `mob.armor_stand.land` → `entity.armor_stand.fall`, `step.dirt_with_roots` → `block.rooted_dirt.step`, and `fall.dirt_with_roots` → `block.rooted_dirt.fall`. Custom `cc:` sounds (for example `cc:backpack.open`) have no Java registration and remain unsupported instead of being guessed; a GameTest asserts every mapping resolves to a registered Java sound event.
- Bedrock `is_tamed` filters now recognize both vanilla tameable entities and source-backed CoreCraft owner UUIDs.
- Bedrock `is_snow_covered` filters now use the subject's biome snow-placement condition on Forge and NeoForge.
- Source-driven Bedrock `minecraft:tameable` support for the owl, including rabbit/cod/salmon inputs, its 33% per-use probability, owner UUID persistence, and the original `cc:tamed` event.
- Bedrock `playsound` now supports source-pack `@a` and `@a[r=15]` recipients, compact `~~~` and standard relative coordinates, and documented volume/pitch/minimum-volume ranges. It sends targeted server sound packets, including cross-dimension `@a` broadcasts and dimension-local radius selection.
- Bedrock `is_skin_id` and `is_mark_variant` filters now read root and active component-group values, including implicit zero defaults, for selected CoreCraft entities.
- Dedicated `AdvancedVillager` entities now expose the same Bedrock variant contract as generic entities, and persist active component groups so `is_skin_id`, `is_mark_variant`, and `is_variant` can inspect actual villager state.
- Bedrock `is_owner` filters compare the selected subject UUID with the calling entity's persisted owner UUID, default to `true`, and fail closed for calling entities without an ownership contract.
- Bedrock `has_target` filters now evaluate the selected Mob's current target, support self/other subjects and the implicit true default, and fail closed for non-Mob subjects.
- Bedrock `in_water` and `in_lava` filters now evaluate the selected entity's live fluid contact on both loaders; omitted `in_lava` values default to true, and `other` subject selection is covered by GameTests.
- Bedrock `is_underwater` filters now distinguish full eye submersion from ordinary water contact on Forge and NeoForge.
- Bedrock `has_tag` filters now read the selected entity's scoreboard tags, enabling all 69 source-pack biome-marker tag checks to detect tags written by `tag @s add` operations.
- Bedrock `has_trade_supply` filters now inspect live Merchant offers and their out-of-stock state; non-merchant entities correctly report no trade supply, covering all 107 source-pack false checks.
- Bedrock `on_ground` filters now evaluate the selected entity's live ground state on both loaders, covering all 126 source-pack checks across villagers, quest NPCs, and other entities.

### Fixed
- Bedrock `is_leashed` filters now evaluate on both loaders. The predicate was readable by the boolean entity-state reader but missing from the boolean-filter classifier, so every `is_leashed` filter failed closed as unsupported; it now tracks the subject Mob's live leash state, with a GameTest covering unleashed and leashed states.
- Bedrock `is_variant` now reads the entity's root `minecraft:variant` component before applying active component-group overrides, preserves implicit variant zero, and rejects malformed values without nullable-Integer unboxing failures.

### Added
- Bedrock `has_equipment` filters now default an omitted domain to `any` and support `any`, `armor`, `feet`, `hand`, `head`, `leg`, `main_hand`, and `torso` on both loaders. Other-subject equipment and biome filters have dedicated GameTests; unsupported domains remain fail-closed.
- Bedrock filters now resolve `subject: target` through the caller Mob's current target. Equipment and biome-tag filters include target-subject GameTests; absent targets and non-Mob callers fail closed.
- Bedrock `minecraft:trigger` actions now dispatch to `self`, the supplied `other` CoreCraft entity, or the caller Mob's current `target` CoreCraft entity. Nested events receive the original caller as their `other` context; vanilla/unmapped recipients and `player`, `baby`, `parent`, `block`, and `damager` targets remain fail-closed.

### Added
- Bedrock event filters now support boolean entity-state predicates for alive, baby, daytime, water/wet, leashed, moving, on-ground, riding, sleeping, sneaking, sprinting, and tamed states. Predicates use the selected self/other entity, enforce compatible entity types, and reject malformed booleans/operators.

### Fixed
- Core Craft chest boats now select the source-exported chest geometry variant instead of rendering with the ordinary boat hull model.
- Bedrock boat `general` and `row` animations are now mapped to AzureLib idle and movement states so the paddles animate while the boat moves.

### Added
- Bedrock `is_family` event filters now read `minecraft:type_family` from entity root components and active component groups, combining declared family identifiers without guessing from Java entity types. Equality and negation are supported; malformed predicates fail closed on both loaders.

### Added
- Bedrock `queue_command` now supports a restricted `playsound` subset for the current entity, including explicit Bedrock-to-vanilla sound aliases, relative coordinates, and bounded volume/pitch. Selectors other than `@s`, absolute coordinates, malformed values, and unknown sound events remain unsupported.

### Added
- Bedrock event filters can now evaluate supported predicates against an explicitly supplied `other` entity. Existing event dispatch remains self-only unless the caller passes the interaction counterpart; unresolved subjects and predicates incompatible with the supplied entity type fail closed on both loaders.

### Added
- Bedrock `has_component` event filters now inspect root components and components contributed by active component groups on Forge 1.20.1 and NeoForge 1.21.1. Malformed inputs and unsupported filter operators fail closed.

### Added
- Bedrock event filters now evaluate `target_distance` against a mob's current target using numeric comparison operators. Entities without a target and malformed predicates fail closed on Forge 1.20.1 and NeoForge 1.21.1.

### Added
- Bedrock event filters now evaluate `is_variant` using active component groups, with deterministic group override order and fail-closed validation on Forge 1.20.1 and NeoForge 1.21.1.

### Added (Wave 5)
- Imported the official Bedrock Core Craft packs v1.2.10 and the v1.0.2 ambience addon: 672 blocks, 664 items, and 281 entities cataloged in `data/identifiers.json` (original Bedrock identifiers such as `cc:` and `cc_am:` preserved), 1,110 referenced PNG textures, merged `en_us.json` translations, and 734 of 763 recipes converted for Forge 1.20.1 (`data/corecraft/recipes/`) and NeoForge 1.21.1 (`data/corecraft/recipe/`).
- `tools/import_bedrock_pack.py` now accepts repeated `--bp`, `--rp`, and `--mcaddon` inputs, merges multiple packs without duplicate ids, tolerates JSON comments and trailing commas, maps `cc:`/`ccr:`/`cca:`/`cc_am:` to `corecraft:`, resolves textures through `terrain_texture.json` (including variations), `item_texture.json`, and RP `blocks.json`, maps vanilla Bedrock texture names to Java vanilla textures, copies only referenced textures, validates every recipe ingredient and result against vanilla plus registered `corecraft:*` ids, and installs the output with `--install`.
- Data-driven bulk registration on both loaders: `ContentCatalog` reads the bundled `data/corecraft/identifiers.json` and `BlockRegistry` registers every imported block with its `BlockItem` plus every standalone item, skipping the hand-registered `acacia_candle_stand`, `acacia_chair`, and `ruby`. Light emission, destroy time, non-occluding/no-collision flags, max stack size, durability, and food nutrition are applied. All registered items appear in the Core Craft creative tab.
- `CoreCraftWeaponItem`: 29 imported weapons (battle axes, javelins, scythes, staves, Stormbreaker, Fire Sword) start charging on plain Right-Click (no sneak), and releasing after at least 10 ticks fires the archetype secondary attack: sweep (scythes), lunge (javelins), or heavy strike (battle axes, staves, Stormbreaker, Fire Sword). Each secondary attack applies a 40-tick cooldown, 2 durability in survival, and sound/particle feedback.
- `selfTest` extended to 130 checks on each loader: populated catalog, duplicate ids, id characters, blockstates/item models present, broken model texture references, installed recipe count and recipe ids, weapon archetype classification, charge threshold, cooldown, and the Sneak + Attack recruitment rule.

### Changed (Wave 5)
- Villager Soldier recruitment moved from Sneak + Right-Click to **Sneak + Attack (left-click)**. `AttackEntityEvent` is canceled so the villager takes no damage, then the Advanced Villager is converted into an Advanced Soldier with the weapon equipped (one weapon consumed in survival) with sound and particles. Right-clicking an Advanced Villager now always opens trading.

### Added (Wave 4)
- Data-driven quest system: `QuestRegistry` loads `data/corecraft/quests/*.json` (4 professions: farming, fishing, adventure, mining; 5 tiers: common, uncommon, rare, epic, legendary) with collect or kill objectives and tiered Ruby rewards (2/4/7/12/20). Invalid files are skipped and the built-in set is used when no valid definition loads.
- `QuestSavedData` stores per-player active quests, kill progress, and completed quests in `corecraft_quests.dat`. Tiers unlock in order within each profession.
- `corecraft:ruby` currency item with a 16x16 texture, item model, creative tab entry (also the tab icon), and `en_us` name.
- Quest Master entity (`corecraft:quest_master`): interacting turns in every ready quest for Rubies, hands out the next quest tier per profession, notifies the optional FTB Quests bridge, and opens the Ruby Market (`data/corecraft/trades/ruby_market.json`, 7 offers bought with Rubies).
- `/corecraft` command with `status`, `quests [list|accept|complete <id>]`, `portals`, and `reload` for in-game testing. Reload requires permission level 2.
- `selfTest` extended to 98 checks covering the 20-quest matrix, monotonic rewards, quest validation failures, SavedData NBT round-trip, and Ruby Market parsing.

### Added (Wave 3)
- Villager soldier recruitment (Wave 3 behavior, superseded in Wave 5 by Sneak + Attack): sneaking and interacting with an Advanced Villager while holding an eligible non-legendary weapon (bows, crossbows, swords, axes, tridents, spears, slingshots, `#corecraft:soldier_weapons`, or `extraSoldierWeapons`) converts it into an Advanced Soldier at the same position, equipped with that weapon. Survival players spend one weapon. Legendary items (`#corecraft:legendary_weapons`, the `corecraft_legendary` item data flag, or `legendaryWeapons`) are excluded.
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
