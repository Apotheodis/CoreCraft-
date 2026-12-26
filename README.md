# Core Craft Java Port

Port of the Core Craft (CCR) Bedrock add-on to Forge 1.20.1 and NeoForge 1.21.1.

Repository: https://gitlab.com/leonardo.devrkart/corecraft-java-port

## Scope [VERIFIED]
- 657 custom blocks, 279 entities, 654 items
- Extensive worldgen, structures, trading, animations
- 1.4 MB obfuscated Bedrock Script API driving survival overhaul + VFX
- ~8000 textures + models, particles, fogs, sounds
- Separate ambience pack (CCA) for additional client VFX

1:1 mechanical conversion is impossible for the scripted systems. Data content is semi-automatable; mechanics are a rewrite.

## Targets
- `forge-1.20.1/` — Forge 1.20.1 (Java 17, ForgeGradle 7)
- `neoforge-1.21.1/` — NeoForge 1.21.1 (Java 21, ModDevGradle)

Two sibling projects sharing a conversion pipeline. APIs diverged enough that pure multi-loader adds friction at this scale.

## Port Strategy
1. Data content (blocks/items/basic entities) first via conversion helper
2. Assets (textures, models, sounds)
3. Worldgen / structures
4. Scripted systems (rewrite from deobfuscated or traced logic)
5. VFX / client rendering (performance-critical paths)

## Stage 1 Status
Architecture and plan committed. Next: loader skeletons + Python conversion pipeline for Bedrock JSON → registry stubs.

See `docs/ARCHITECTURE.md` for details.
