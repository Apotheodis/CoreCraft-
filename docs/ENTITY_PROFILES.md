# Source-driven entity profiles

Core Craft 1.2.10's original Behavior Pack and Resource Pack are now imported by
`tools/import_repository_sources.py`. The resulting entity-source index is used
to generate the runtime profile manifest shipped by both loaders:

- Forge: `forge-1.20.1/src/main/resources/data/corecraft/entity_profiles.json`
- NeoForge: `neoforge-1.21.1/src/main/resources/data/corecraft/entity_profiles.json`

The manifest contains 279 source entity profiles plus two explicit legacy fallbacks
(`tumbleweed` and `place_particles`) whose behavior definitions are absent from the
uploaded 1.2.10 pack but whose IDs remain in the pre-existing Java registration list.
The legacy fallbacks use the former generic dimensions/attributes and `MobCategory.MISC`
so they do not spawn naturally; their role is `UNRESOLVED`, not an inferred source class.
A missing source entity profile discovered during import is kept distinct from these
fallbacks. Each compact profile tuple is:

```text
[role_index, mob_category_index, width, height, max_health, attack_damage]
```

The role index maps through `role_names` (including the reserved `UNRESOLVED` role for
legacy fallbacks) and the category index maps through `category_names`. Width and height come from the Bedrock collision-box component;
health comes from the Bedrock health component; attack damage comes from the
Bedrock attack component. When an attack component provides a numeric range, the
current import profile uses its midpoint as the Java base attack attribute.

## Runtime use

All 236 remaining generic bulk registrations now obtain their `MobCategory`, width and
height from `CoreCraftEntityProfiles`. The bulk attribute registration also
obtains max health and attack damage from that profile instead of applying the
same 20 health / 1 attack values to every entity.

Runtime safety bounds are applied without rewriting the source manifest:

- Width: 0.05–16 blocks.
- Height: 0.05–32 blocks.
- Max health: 1–1024 (Minecraft's max-health attribute ceiling).
- Attack damage: 0–2048.

This stage changes registration metadata and base attributes only. It does **not**
convert the full Bedrock behavior system into Java AI, and the generic
`PathfinderMob` implementation is still a transitional fallback for many entities.
Entities classified as projectile, vehicle or utility receive `MobCategory.MISC`
to prevent accidental natural spawning, but still need dedicated Java classes and
source-mapped runtime behavior. The source-defined `cc:slingshot_projectile` is a dedicated bouncing projectile. The normal, Fire and Ice web projectile entities now share a dedicated throwable runtime with source gravity, launch power and angle offset, zero impact damage, entity-hit removal and block-hit embedding for a 0.35-second shake interval. Each variant retains its own Bedrock texture mapping and the shared web-projectile geometry/spin animation. The Ender Bat (`ender_bat`) and its projectile are removed from the generic fallback and registered through dedicated runtime classes. The Ender Bat preserves the source 10 health, 0.02 movement speed, 0.35 flying speed, 0.4 × 0.8 active collision box, fire immunity, no-gravity flight, and player/iron-golem/wandering-trader target filter with a 30-block attack radius. Its dedicated purple-orb projectile preserves 12 impact damage, 0.03 projectile gravity, 0.75 launch power, knockback, and remove-on-hit behavior. The source projectile has `physics.has_collision=false`; the Java orb bypasses vanilla block raycasts and performs a swept entity-only hit scan, preserving block traversal while retaining entity impact damage. It also rejects incoming damage and remains pushable, matching the source damage-sensor and pushable components. The Java adapter approximates Bedrock charge timing with a 40-tick ranged attack interval; live trajectory and impact parity still require further in-game validation. The Ender Bat's source `cc:ender_bat_die` event is mapped as a non-lethal component-group transition: the alive group suppresses fall damage; at one health it stays alive, clamps incoming damage before vanilla can kill it, rejects all further damage, stops AI, restores normal gravity, clears pending shots and plays the exact one-second `animation.cc.ender_bat.death` clip. A 20-tick timer then silently discards the still-living entity, matching the source timer without invoking vanilla death or producing death loot. A dedicated GameTest verifies the health floor, damage suppression and timed removal on both loaders. The Ender Bat's direct `charged_ranged_attack` animation alias resolves to `animation.cc.ender_bat.shoot`. AzureLib's Simple API plays that exact source clip when the ranged attack starts; the Java orb is released 20 ticks later, matching the source animation's one-second particle/spawn cue. This maps the visual clip and shot timing, not the full `controller.animation.cc.charged_ranged_attack` transition logic or Molang conditions. The normal, Ice and Mesa rock projectile entities now share a dedicated source-profiled runtime. They use 0.03 gravity and 1.5 launch power, but retain per-variant impact damage (7, 12 and 7); their original Bedrock model/texture and spin/rotate animation mappings are preserved by the dedicated renderer. The custom `snowball` entity now has a dedicated source-profiled throwable runtime with 7 impact damage, 0.03 gravity, 1.5 launch power, 12 snowball-poof impact particles, and the existing vanilla snowball visual item. The `thrown_banana` entity now has a dedicated source-profiled throwable runtime with the matching banana item model, 3 impact damage, 0.075 gravity, 0.5 launch power, 0.1-block eye offset, knockback and remove-on-hit behavior. The catalog banana remains edible on ordinary use; sneaking while using it throws the projectile and consumes one banana. The eight material javelin projectile IDs now use a shared dedicated throwable-item runtime with source impact-damage values, matching item render models, launch parameters, liquid inertia, one-target stopping, conditional bounce from invulnerable or shield-blocking targets, and block-only stick-in-ground behavior. Material javelin items launch their matching projectile on a charged normal release; a charged sneaking release retains the existing lunge secondary attack.
The six spirit entities (`end_spirit`, `fire_spirit`, `ice_spirit`, `lightning_spirit`, `poison_spirit`, and `soul_spirit`) now share a dedicated no-gravity hover AI rather than the generic mob fallback. Their Java adapter covers source-profile attributes, hover navigation bounds, panic/look goals, and each entity's exported model/animation mapping; Fire and Lightning Spirit entity types also preserve the source `fire_immune` component. Balloon attachment, the owner-filtered damage sensor, `hurt_on_condition` lava damage, exact breathable/suffocation semantics, and Bedrock's detailed hover path scoring remain unported; these are not silently approximated.
The soldier runtime also maps the `cc:timer`/`cc:blocking` shield groups for melee swordsmen with an offhand shield: timed blocking, reduced movement, the source projectile-reflection allowlist, and axe-triggered unblock. All projectile damage is suppressed while blocking; only source-allowlisted projectiles are reflected. Shield timing and movement restoration survive entity saves.

The AzureLib geometry/texture export and animation bridge are documented below.

The 13 behavior entities without client definitions and 11 unresolved geometry
references remain explicit source gaps. They are not assigned fabricated models.
The source profile manifest deliberately includes the original source values;
the Java loader performs runtime clamping (for example, Bedrock marker health
values of 9999 become a safe Java attribute value of 1024).

## Bedrock navigation goal adapters

The imported Core Craft 1.2.10 source pack contains 131
`minecraft:behavior.move_indoors` definitions. Their source payloads specify
`speed_multiplier: 0.8`; priorities vary by entity (1, 4 or 6), and the
20 advanced soldier/villager definitions also specify
`timeout_cooldown: 8`. The remaining definitions rely on the documented
8-second default. No search radius or target-block filter is supplied by the
source component.

The generic `CoreCraftEntity` adapter finds a nearby loaded, covered, collision-free
stand position with solid floor support, verifies a complete navigation path, and
uses the source speed and failure cooldown. Its 8-block horizontal and 3-block
vertical search bounds, plus the cap of 12 path attempts, are Java-side safety
limits; they are not inferred Bedrock settings. The Java goal claims movement
control while navigating so its path is not overwritten by another movement goal.

Dedicated `AdvancedVillager` and `AbstractSoldier` runtimes also use a shared
`BedrockDedicatedMoveIndoorsGoal` adapter. It resolves the behavior from root
components and active component groups, applies source speed and timeout values,
and uses a root-defined source priority when available (falling back to priority
2 when the behavior is activated only through a later component group). Its
bounded search validates loaded covered stand positions and the actual reachable
path endpoint. Forge and NeoForge GameTests cover both dedicated entity families
and assert that each selected path endpoint is covered. This remains a Java
adaptation rather than proof of full Bedrock path-selection parity.

Forge 1.20.1 and NeoForge 1.21.1 GameTests construct a roofed room and verify that
a generic quest NPC moves indoors. This is a pragmatic behavior adapter, not proof
of byte-for-byte Bedrock AI parity. Dedicated classes such as advanced villagers
and soldiers still require their own integration where the same source behavior
is defined on them.

## Bedrock move_outdoors adapter

The source pack defines `minecraft:behavior.move_outdoors` in the
`minecraft:celebrate` component group for 20 advanced soldier/villager entities.
The audited source options use priority 2, speed multiplier 0.8, and an
8-second timeout cooldown. The behavior becomes eligible only while the relevant
component group is active.

The Java adapter is shared by generic mobs and the dedicated AdvancedVillager /
AbstractSoldier runtimes. Because the source component omits its search fields, the
adapter follows the documented Bedrock defaults: goal radius 2, search count 10,
search height 5, and search range 15. It searches only loaded chunks for a dry,
collision-free stand position with solid floor support and sky visibility, and
requires a complete reachable path. Candidate positions are inspected in expanding
horizontal rings, with the current level before alternating vertical offsets. Each
activation is capped at 8,192 world-position checks and 64 safe candidates; the
source `search_count` then caps actual pathfinding attempts. This avoids scanning
and sorting the entire configured volume on every goal evaluation. The ring order
is deterministic and near-first, but is a Java adaptation rather than Bedrock's
random-position selection. Unsupported or unsafe values fail closed. Removing the
celebrate group disables an active goal on the next goal-selector check.

Forge 1.20.1 and NeoForge 1.21.1 GameTests activate the real Bedrock component
group through the event executor and verify both a dedicated advanced villager
and soldier leave a roofed test room. This is an explicit, bounded adapter rather
than a claim of exact Bedrock-native path-search parity.

The dedicated villager and soldier adapters also validate the actual navigation
path endpoint, not only the requested outdoor candidate. Per-attempt endpoint
diagnostics are reset before each new search, preventing a failed retry from
reporting an endpoint selected by an earlier successful attempt. A candidate is accepted
only when the path endpoint is within two blocks of it and independently passes
the loaded-chunk, sky-visibility, collision, fluid, and solid-floor checks. The
selected endpoint and rejected-endpoint diagnostics are exposed to GameTests.
This prevents a reachable path that terminates at a different, covered node from
being reported as a successful outdoor destination.

## Validation

The Python CI test suite verifies that both loader manifests are byte-identical,
that every generic registration has either a source profile or an explicitly
unresolved legacy fallback, that the source tuple schema is valid, and that no
generic entry still uses the old uniform dimensions/category.
Both loader self-tests load the packaged resource through the runtime classloader
and check representative hostile, vehicle, and high-health marker profiles.


## AzureLib geometry and texture export

`tools/generate_bedrock_entity_assets.py` reconstructs the three uploaded main-pack
archive parts, imports the original BP/RP, and exports the Bedrock geometry objects
referenced by entity client definitions as AzureLib `geo.json` resources. It copies
each referenced default PNG texture and writes the client-side lookup manifest at
`assets/corecraft/bedrock/entity-renderers.json`.

Both loader builds run this exporter during `processResources`; generated assets
are placed under the module's Gradle build directory and packaged into the mod JAR.
The CI source-import job also publishes the geometry export report and asset tree in
the `corecraft-source-import-audit` artifact.

The client-only `BedrockEntityRenderer` uses AzureLib's entity renderer/config
pipeline with per-entity model and texture providers. Client registration selects
this renderer only when the generated manifest contains a matching entity ID.
Unmapped entities retain their existing fallback renderers. Renderer asset lookup
uses the registered Java entity ID, and the manifest plus all referenced model and
texture resources are checked by the loader self-tests.

This first rendering pass selects the Bedrock client definition's `default`
geometry and texture mapping (or a deterministic first mapping if no default
exists). It preserves the geometry JSON, bone transforms, cube geometry and UV
data, and copies valid PNG texture assets. It records alternate geometry/texture
variants, animation references and render-controller references in the manifest.
It does not execute the Bedrock Molang/render-controller condition system; direct
animation-file integration and its current limits are described below. Entities
without a matching model or PNG continue to use the explicit safe fallback.


## Bedrock animation export and runtime bridge

The entity asset exporter now indexes the original Resource Pack's
`animations/**/*.json` files and resolves direct identifiers referenced by each
client entity. Referenced files are normalized to strict JSON and packaged under
`assets/corecraft/animations/bedrock/**`. The schema-v2 entity manifest records:

- Original animation alias-to-identifier mappings.
- The AzureLib animation resource files required by each entity.
- Direct references that could not be resolved (including animation-controller
  references, which are not animation files).
- The original `scripts.animate` content and any conventional automatic state
  mappings detected from its aliases.
- Original render-controller references.

Both loader renderers now use AzureLib's Simple entity animator. Direct animation
definitions are available as triggerable AzureLib animation names. A directly
referenced `idle` animation is used as the idle state; a direct `death` animation
is held on its last frame when the entity dies. A directly referenced `walk`
animation is mapped to AzureLib's movement predicate only when the alias appears
in `scripts.animate` with a recognized movement query. This is a deliberately
narrow compatibility bridge, not a general Bedrock script interpreter.

The original keyframe data is retained in normalized animation JSON. Original
Bedrock animation-controller JSON files referenced by client definitions are also
indexed and exported under `assets/corecraft/animation_controllers/bedrock/**`;
the renderer manifest records resolved controller aliases, files and unresolved
references. These exported state machines retain their original transition and
Molang payloads, but the current Java renderer does not execute them yet.

The runtime
does **not** yet evaluate arbitrary Bedrock Molang expressions, state-machine
controllers, render-controller conditions, texture/geometry variants, or
particle/sound timeline semantics. Those remain explicit follow-up work. The
manifest does not silently invent an animation when a reference is missing.
