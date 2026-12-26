# Architecture

Core Craft Java Port brings the Core Craft Bedrock add-on to Java Edition on two independent loader projects:

| Project | Loader | Minecraft | Java |
| --- | --- | --- | --- |
| `forge-1.20.1/` | Forge 47.4.0 (ForgeGradle 6) | 1.20.1 | 17 |
| `neoforge-1.21.1/` | NeoForge 21.1.268 (ModDevGradle 2) | 1.21.1 | 21 |

The projects are kept separate because they use different Gradle plugins, Java toolchains, event APIs, and data folder names. Gameplay code is mirrored file-for-file under `dev.theosis.corecraft`; only loader/version API calls differ.

## Package layout (both loaders)

| Package | Responsibility |
| --- | --- |
| `CoreCraftMod` | Entrypoint: loads config, registers content, initializes optional bridges. |
| `registry/` | Blocks, items, entities, particles, creative tab. |
| `entity/` | `AbstractSoldier` (guard/patrol/retaliation + configurable combat stats), `AdvancedSoldier`, `AnimatedSoldier` (AzureLib 3.2), `AdvancedVillager`. |
| `systems/PortalSystem` | Tracks end-portal blocks per dimension, emits particles, teleports entities. |
| `systems/PortalSavedData` | World-persistent portal positions and cross-dimension links (`corecraft_portals.dat` in overworld storage). |
| `systems/PortalLogic` | Pure cooldown table and coordinate packing helpers (covered by `selfTest`). |
| `systems/VillagerTradeSystem` | Loads `data/corecraft/trades/corecraft_villager.json` on datapack reload, falls back to built-in defaults. |
| `systems/QuestSystem` | Progression hook; standalone progression uses vanilla advancements. |
| `config/CoreCraftConfig` | JSON config at `config/corecraft.json` with defaults and clamping. |
| `compat/FtbQuestsBridge` | Reflection-only optional FTB Quests detection. |
| `compat/FancyTabIntegration` | Optional Fancy Tab Sections hook, loaded only when present. |
| `data/IdentifiersSchema` | Validates `data/identifiers.json`. |
| `SelfTest` | Deterministic checks run by `./gradlew selfTest`. |

## Persistent portals

- Portal positions are packed `long`s (`BlockPos.asLong()`) stored per dimension id in `PortalSavedData`.
- On level load the in-memory particle/teleport set is restored from SavedData, so portals survive save/reload.
- A newly placed portal with no link is auto-linked to the nearest portal in another dimension (both directions when the other side is unlinked). Links can also be set explicitly through `PortalSavedData.link`.
- Entities intersecting a linked portal are moved to a safe standing spot near the destination (passable feet/head, no fluids, solid non-hazardous floor, within 3 blocks). Each entity gets a cooldown of `portalCooldownTicks`.
- Public Core Craft documentation does not describe custom dimensions or portal mechanics, so the system stays generic and dimension-scoped and does not invent destination dimensions.

## Soldiers

Villager Soldiers in Core Craft are Advanced Villagers assigned by Sneak + Attack (left-click) while holding a weapon (Bedrock uses sneak + interact; the Java port uses sneak + attack so right-click stays available for trading). `SoldierRecruitment.onAttackEntity` listens to `AttackEntityEvent`, cancels the attack when the player sneaks, targets an `AdvancedVillager`, and holds an eligible non-legendary weapon, then calls `recruit`; they guard villages. The Java soldiers implement guard/patrol around a saved home position (`MoveTowardsRestrictionGoal` + stroll within the restriction), retaliation through `HurtByTargetGoal.setAlertOthers()`, and optional targeting of hostile monsters (`soldierGuardHostiles`). Health and damage are scaled from base values by config multipliers, applied idempotently on join and load.

## Configuration (`config/corecraft.json`)

| Key | Default | Range |
| --- | --- | --- |
| `soldierSpawnScaling` | 1.0 | 0.0-4.0 (scales patrol radius) |
| `soldierHealthMultiplier` | 1.0 | 0.1-10.0 |
| `soldierDamageMultiplier` | 1.0 | 0.0-10.0 |
| `soldierPatrolRadius` | 12 | 2-64 |
| `soldierGuardHostiles` | true | boolean |
| `portalCooldownTicks` | 60 | 0-12000 |
| `particleDensity` | 1.0 | 0.0-4.0 |
| `enableFtbQuestsBridge` | true | boolean |
| `enableFancyTabSections` | true | boolean |

## Progression

- Vanilla advancements: `data/corecraft/advancements/` on Forge 1.20.1, `data/corecraft/advancement/` on NeoForge 1.21.1 (1.21 uses singular folder names and `{"id": ...}` icons).
- FTB Quests remains optional. `FtbQuestsBridge` checks `ModList` and looks up the FTB Quests API classes by name; failures are logged, never thrown.

## Content pipeline

See [BEDROCK_IMPORT.md](BEDROCK_IMPORT.md). The official packs are imported into `data/identifiers.json` and, with `--install`, into both loader resource trees. The raw archives are not committed.

## Imported content registration (Wave 5)

- `ContentCatalog` parses the bundled `/data/corecraft/identifiers.json` once (Gson, no registry access) into block and item entries with properties.
- `BlockRegistry` registers, in a static initializer before `DeferredRegister` is attached to the mod bus, every imported block and its `BlockItem`, then every standalone item whose `block_item` flag is false. Hand-registered ids (`acacia_candle_stand`, `acacia_chair`, `ruby`) are skipped to avoid duplicate registration.
- Items with a `weapon` archetype are registered as `CoreCraftWeaponItem`.
- Startup logs `Core Craft content: ...` with the registered counts.

## Weapon secondary attacks (Wave 5)

- `CoreCraftWeaponItem.use()` starts using the item on plain Right-Click; sneak is not required. `getUseDuration` is 72000 ticks.
- `releaseUsing()` fires the secondary attack when the item was held for at least `WeaponRules.CHARGE_THRESHOLD_TICKS` (10) ticks and the item is not on cooldown.
- Archetypes (`WeaponRules.Archetype`): `SWEEP` hits enemies in a frontal arc within 3 blocks, `LUNGE` dashes the player forward and hits targets ahead, `HEAVY` hits all enemies within 4 blocks with stronger knockback.
- A successful secondary attack adds a 40-tick cooldown and costs 2 durability outside creative mode.


## Performance rules

Tick paths use packed longs and reused mutable cursors, portal iteration skips unloaded chunks without removing saved portals, and cooldown tables are purged periodically.

## Quests, Rubies, and the Quest Master (Wave 4)

- `QuestRegistry` reads every JSON file in `data/corecraft/quests/` on datapack reload and validates the 4x5 profession/tier matrix.
- `QuestSavedData` persists per-player active quests, kill progress, and completed quests in the overworld data storage (`corecraft_quests.dat`).
- `QuestSystem` accepts quests, tracks kills through the loader death event, counts collected items from the player inventory at turn-in, consumes them, and pays Rubies.
- `QuestMasterEntity` is a villager-based merchant whose offers come from `data/corecraft/trades/ruby_market.json`, loaded by `RubyMarket`.
- `CoreCraftCommands` registers `/corecraft`.
- Soldier recruitment, armor pickup, and goat horn rallying (Wave 3) live in `SoldierRules`, `SoldierRecruitment`, and `AbstractSoldier`.
