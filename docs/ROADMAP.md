# Core Craft Java Port — Professional Staged Roadmap

## Phase 1: Foundation (Stages 1–10) — COMPLETE
- Dual-loader skeletons (Forge 1.20.1 + NeoForge 1.21.1)
- Registration pipelines (blocks, items, entities, particles, creative tabs)
- Data gen, worldgen stubs, converters, script analysis

## Phase 2: Content Generation (Stages 11–20) — COMPLETE
- Full block/item registry generator (657 entries)
- Entity generator stubs
- Creative tab auto-population
- Asset mapping tools

## Phase 3: Integrations (Stages 21–30) — COMPLETE
- Fancy Tab Sections hard dependency
- AzureLib hard dependency + example animated entity (model, renderer, registration)
- Soft compatibility with Inventory Interactions, ImmersiveUI, FWA
- Client particle and attribute registration

## Phase 4: Bulk Content & Systems (Stages 31–40)
- Run generators and commit full registries
- Convert top 20 Bedrock entities to AzureLib models
- Port portal/VFX system fully
- Port trading/quest system with real offers
- Structure template pool conversion for 5 key temples

## Phase 5: Polish & Release (Stages 41–50)
- Full texture/model data gen
- Client-side animation testing
- Balance and survival overhaul tuning
- Documentation and CurseForge/Modrinth packaging
- Dual-loader release builds

## Current Status
Foundation, generators, and library integrations are solid. Ready for bulk generation and system rewrites.

**Immediate next action:** Place the provided AzureLib and Fancy Tab Sections JARs into the `libs/` folders and run `./gradlew build`.
