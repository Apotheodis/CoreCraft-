# Core Craft Java Port — Roadmap

## Current baseline

- Forge 1.20.1 (Java 17) and NeoForge 1.21.1 (Java 21) both build.
- CI runs importer tests, loader self-tests, packaged-resource checks, and headless client launches that load a single-player world.
- The original Core Craft 1.2.10 BP/RP archive parts and Ambience 1.0.2 add-on are present in the repository and are reconstructed/validated in CI.
- The port has imported 672 blocks, 664 items, 281 cataloged entities, and the source recipe/texture data.

## Completed implementation waves

### Content and gameplay foundation
- Deterministic Bedrock BP/RP importer with archive validation and regression tests.
- Persistent dimension-scoped portals, cooldowns and safe destination checks.
- Clamped JSON configuration.
- Soldier recruitment, guard/patrol/retaliation, armor pickup and goat-horn rally.
- Data-driven villager trades, quests, Ruby currency, Quest Master, Ruby Market and `/corecraft` commands.
- Secondary attacks for imported melee weapons.
- Bulk block/item registration and converted recipes on both loaders.

### Entity registration and source profiles
- All 281 catalog entity IDs are registered.
- Source-derived dimensions, categories, health and attack attributes are used for transitional generic entities.
- Nine soldier variants and the advanced villager variants use dedicated Java classes; unresolved or unsupported entities retain explicit safe fallbacks.
- Dedicated slingshot projectile registration, renderer, source-mapped launch behavior, impact damage, and bounded block bounce are implemented on both loaders.
- Normal, Ice and Mesa rock projectiles use a shared dedicated runtime with source damage variants, launch/gravity values, and per-entity Bedrock geometry, texture and spin/rotate render mappings.
- Dedicated custom `snowball` projectile preserves 7 impact damage, 0.03 gravity, 1.5 launch power, and 12 snowball-poof particles on both entity and block hits.
- Dedicated `thrown_banana` projectile runtime preserves source dimensions, 3 impact damage, 0.075 gravity, 0.5 launch power and removal after impact; the banana remains edible and can be thrown while sneaking on both loaders.
- Eight material javelin projectile registrations use a shared source-profiled throwable runtime, matching material-item renderers, source impact damage, 0.1 gravity, launch power, liquid inertia, one-target stopping, bounce from invulnerable/shield-blocking targets, and block-only stick-in-ground behavior on both loaders. Material javelin items now launch the corresponding projectile, while sneaking retains the existing charged lunge secondary action.
- Six source-defined spirit variants share a dedicated hover-AI class, with source-profiled attributes, no-gravity flight navigation, panic/look goals, bounded random hovering, per-entity render mappings, and Fire/Lightning immunity preserved on both loaders.

### Source-derived entity assets
- 68 AzureLib geometry resources and 116 default entity PNG textures are exported from the original resource pack.
- 252 entities have default model/texture mappings.
- 71 Bedrock animation files are preserved and indexed; direct aliases and source-gated automatic states are connected to AzureLib.
- Unresolved model, texture and client-definition references remain explicit rather than being replaced with guessed assets.

### Bedrock behavior audit
- The schema-v2 entity index preserves root component values, native component-group payloads, event definitions, spawn rules and client references.
- The verified main-pack audit contains 279 behavior definitions; 237 entities have component groups and 245 have events.
- Event action-node counts and separate root/group component frequencies are generated for source-driven conversion. CI now emits a deterministic per-entity event-action coverage report, identifying which entities use each action and how often; this provides a concrete priority map for implementing component-group transitions and event adapters.

## In progress

- Generic entities now apply source `minecraft:navigation.walk` door capabilities and adapt `minecraft:behavior.open_door` to Java `OpenDoorGoal`. Root navigation settings are overridden by active groups; removing a group rebuilds its AI goals and restores effective navigation flags. The separate Bedrock `restrict_open_door` behavior remains deferred.

- Added filtered `minecraft:behavior.hurt_by_target` support for generic entities, including both object and array `entity_types` shapes. Retaliation is gated by the last attacker's source filters and distance limits; unsupported predicates are rejected.


- Added filter-aware `minecraft:behavior.avoid_mob_type` support for generic entities. It reuses the nearest-target entity-type/filter matching, honors each entry's `max_dist`, and applies source walk/sprint speed multipliers; unsupported filter predicates remain rejected.


- Added filter-aware `minecraft:behavior.nearest_attackable_target` for generic entities. Target candidates are evaluated against source `entity_types`, per-entry `max_dist`, and shared Bedrock filters; vanilla entities expose conservative family aliases from their Java types. Unsupported predicates remain rejected.


- Added data-driven vanilla AI goal adapters for generic CoreCraft entities, using root components plus active-group overrides. Current subset covers float, look-at-player, random-look-around, random-stroll, panic, safe unfiltered hurt-by-target, melee attack, and temptation; unsupported target-filter variants and complex movement goals remain deferred.


- Bedrock timer `time_down_event.filters` now reuses the shared event-filter evaluator on generic CoreCraft entities, preserving nested `all_of` / `any_of` / `none_of` semantics and fail-closed handling for unsupported predicates. This closes the remaining conditional timer gap for generic runtime entities; dedicated soldier timer logic remains owned by its specialized classes.

- Generic `CoreCraftEntity` now runs audited unfiltered Bedrock `minecraft:timer` components on Forge and NeoForge, including root/group scopes, numeric and random-range durations, looping, self-targeted events, timer cancellation when a group is removed, and NBT persistence. The 21 source timers with filters remain explicitly deferred until filter execution is integrated; the source audit found 215 unfiltered timers.


- In-game parity validation of soldier ranged combat, shield timing/reflect behavior, Ender Bat orb trajectory/impact, projectile bounce/collision, and representative entity visuals across both loaders.
- Source-mapped swordsman shield cycle: 1–2 second trigger delay, 1–3 second block duration, reduced movement speed, source-listed projectile reflection, and axe-triggered unblock.
- Validate the Ender Bat one-health death transition and charged ranged-attack animation against the source animation-controller sequence.
- Dedicated Ender Bat flight, source-family targeting of players/iron golems/wandering traders, source-mapped 12-damage purple-orb projectile, and entity-only swept hit detection that passes through blocks on both loaders. The direct `animation.cc.ender_bat.shoot` clip is played through AzureLib's registered animation-command API, and the orb is released at the one-second source cue; full Bedrock charge-controller/Molang evaluation remains open. The source `cc:ender_bat_die` transition enforces the one-health minimum, suppresses subsequent damage, stops AI, restores gravity, plays the exact death clip and silently discards the still-living entity after 20 ticks.
- Normal, Fire and Ice web projectiles use a shared dedicated runtime with source launch/gravity/angle settings, entity-hit removal and block-hit embedding with the configured shake interval; original per-variant textures and shared animations are retained.
- Runtime Bedrock event adapters persist component-group membership and typed entity properties, execute ordered sequences, dispatch bounded `trigger` actions, and select exactly one `randomize` branch using source weights (including the documented default weight of 1.0) on both loaders. Self-target `int_property`, `enum_property`, `bool_property`, and `is_difficulty` filters evaluate with nested `all_of`/`any_of`/`none_of` groups. The restricted `queue_command` adapter supports persistent `tag @s add/remove`, source-used `playsound` forms, and self-targeted main-hand `replaceitem` including `air` clearing. Arbitrary selectors, other inventory slots, script events, and unsupported command forms remain fail-closed. The dedicated `soul_spirit` hover-AI slice remains in progress.

- Bedrock `has_target` filters now resolve the selected Mob's live target, including the source default value and explicit `other` subject.

- Bedrock fluid-state filters `in_water` and `in_lava` now map to the selected entity's live fluid contact; omitted `in_lava` values default to true.
- Bedrock `has_tag` now evaluates source `tag @s add/remove` state against the selected entity's scoreboard tags, covering all 69 source-pack biome-marker tag filters.
- Bedrock `has_trade_supply` now reads the selected Merchant's available offers and defaults its expected value to true; non-merchants and exhausted merchants report false, covering 107 source-pack NPC checks.
- Bedrock `on_ground` now maps to the same live ground-state query as the existing `is_on_ground` alias, covering 126 source-pack filters including explicit `other` subject selection.

- Bedrock `is_skin_id` and `is_mark_variant` filters now resolve integer values from root components and active component groups, preserving the implicit zero default.
- Advanced villagers now share the Bedrock variant-subject contract and persist component-group membership, enabling source-backed skin and biome variant filters on their real entity classes.

- Bedrock `is_owner` now compares the selected subject UUID with the calling entity's owner UUID. Generic CoreCraft mobs and dedicated spirit mobs persist owner UUIDs; automatic source `minecraft:tameable` owner assignment remains open.

- Bedrock `playsound` now resolves every vanilla sound name used by the source pack (`random.eat`, `mob.cat.eat`, `mob.armor_stand.land`, `step.dirt_with_roots`, `fall.dirt_with_roots` added to the existing mappings) on both loaders; unregistered custom `cc:` sounds remain fail-closed. The `is_leashed` boolean filter now evaluates live Mob leash state instead of failing closed as unsupported.

## Remaining work

1. **Entity AI and state transitions**
   - Expand the Bedrock event runtime with remaining predicate types and equipment domains, contextual subjects, additional narrowly scoped `queue_command` adapters, and unsupported trigger recipients. The 11 source-used `has_biome_tag` values (cold, desert, jungle, savanna, frozen, swamp, mangrove_swamp, taiga, mesa, ocean, and extreme_hills) and `has_equipment` filters now resolve `self`, `other`, and `target` subjects. The target subject resolves only from the caller Mob's current target. `has_equipment` defaults an omitted domain to `any` and supports `any`, `armor`, `feet`, `hand`, `head`, `leg`, `main_hand`, and `torso`, translating Bedrock `cc:` item IDs to Java `corecraft:` IDs. Unsupported subjects/domains/operators, absent targets, unknown biome tags, and unmapped item identifiers fail closed. Integer/enum/boolean property filters, difficulty checks, nested filter groups, weighted randomization, component-group transitions, typed properties, ordered sequences, bounded `minecraft:trigger` dispatch to `self`, the supplied `other` CoreCraft entity, or the caller Mob's current `target` CoreCraft entity, plus persistent `tag @s add/remove` operations. Nested triggered events receive the original caller as their `other` context. `player`, `baby`, `parent`, `block`, `damager`, vanilla entity recipients, unresolved targets, and recipients without a source event remain unsupported and fail closed.
   - Implement filter semantics only where the Java runtime adapter supports the source tests; preserve diagnostics for unsupported filters/actions.
   - Add dedicated AI for the remaining hostile, passive, utility and boss entities instead of relying on generic `PathfinderMob` fallback classes.
2. **Projectile and vehicle parity**
   - Replace generic registrations for the remaining projectile, boat, seat, marker and utility entities with correct Java entity/vehicle types.
   - Map source damage, gravity, bounce, collision, knockback and owner behavior.
3. **Rendering parity**
   - Execute render-controller conditions, Molang expressions, geometry/texture variants and animation-controller transitions.
   - Inspect representative entity models and animations in a real Minecraft client; headless boot tests do not prove visual correctness.
4. **World and block parity**
   - Convert custom Bedrock block geometry, block interactions, loot tables (510 source tables are preserved), structures and world generation.
5. **Gameplay systems**
   - Finish source-backed villager trade tables, scripted survival systems, sound/particle timelines and optional FTB Quests chapter content.

## Validation policy

A feature is considered ready to merge only after both loader builds and self-tests pass. Client boot/world-load checks are required for changes that affect registration, rendering or runtime startup. These checks are not substitutes for in-game visual and gameplay inspection.
