# Bedrock Dweller Component Adapter

## Scope

The Forge 1.20.1 and NeoForge 1.21.1 ports now share a small, deterministic resolver for the imported Bedrock `minecraft:dweller` component.

The resolver reads the existing generated `bedrock_entity_event_plans.json` source registry. Root component data is the default; active source-defined component groups override it in activation order. Unknown group IDs cannot invent component data. Malformed active overrides fail closed.

The resolved profile preserves:

- `dwelling_type` and `dweller_role`
- `can_find_poi` and `can_migrate`
- `first_founding_reward`
- `update_interval_base` and `update_interval_variant`
- optional `preferred_profession`

## Source audit

The source-index artifact from CI run `53100310486` records 38 entities with dweller data, including 20 root-component inhabitants and component-group payloads for inhabitants, defenders, and hostile roles. Advanced villager profession groups add `preferred_profession`; the iron-golem `minecraft:village_created` group supplies the defender profile with POI discovery disabled.

## Explicit non-goals of this slice

This is a metadata adapter, not a completed Bedrock dwelling implementation. It does **not** yet:

- discover or register village POIs;
- assign or persist a server-authoritative village anchor;
- infer village membership from an arbitrary distance/radius;
- migrate entities between villages;
- award founding rewards;
- implement `minecraft:behavior.move_towards_dwelling_restriction`.

Those behaviors remain separate follow-up work. The POI anchor layer must use actual village POI state and respect active dweller configuration; it must not substitute the existing `minecraft:home` anchor or a guessed radius.
