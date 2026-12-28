# Better Combat compatibility

Core Craft provides dedicated Better Combat weapon-attribute resources for its imported melee weapons on both supported Java targets:

- Forge 1.20.1 (Java 17)
- NeoForge 1.21.1 (Java 21)

## Integration model

Better Combat discovers weapon attributes from datapack resources at
`data/<mod namespace>/weapon_attributes/<item path>.json`. Core Craft therefore
ships these resources in its own `corecraft` namespace. The integration uses
Better Combat's preset inheritance JSON API and adds no mandatory Java or Gradle
dependency. Better Combat remains optional; without it, the extra datapack
resources are inert and Core Craft's normal item behavior remains available.

## Weapon preset mapping

| Core Craft item family | Better Combat preset | Intended handling |
|---|---|---|
| Battle axes and Stormbreaker | `bettercombat:heavy_axe` | Two-handed heavy axe combo |
| Javelins | `bettercombat:spear` | Two-handed polearm thrust; Core Craft's charged throw remains on right-click |
| Scythes | `bettercombat:scythe` | Two-handed sweeping combo |
| Pharaoh, Siren and Voidshard staffs | `bettercombat:staff` | Two-handed staff combo |
| Fire Sword | `bettercombat:claymore` | Two-handed heavy sword combo |

Every individual registered item receives its own attribute resource, so Better
Combat can resolve the weapon by its exact item identifier rather than relying
on fallback regex matching.

## Preserved Core Craft behavior

- The existing `SWEEP`, `LUNGE` and `HEAVY` archetypes are not changed.
- Charged secondary attacks remain on right-click and retain their current
  charge threshold, cooldown, damage, effects and durability costs.
- Javelin right-click throwing and its sneaking lunge alternative remain intact.
- Core Craft does not require Better Combat at compile time or runtime.

## Validation

`tools/test_better_combat_compat.py` checks that both loader resource trees
contain the same complete set of item attribute files, that each JSON document
is valid, that every weapon-marked item in `data/identifiers.json` has a mapping,
and that mappings use the supported preset families. It runs under the
repository's existing Python unittest discovery in GitHub Actions and GitLab CI.

The repository CI build and client boot tests are still required to validate
the two native loader targets. In-game attack animation, hitbox, off-hand and
secondary-attack behavior should also be exercised with Better Combat installed.
