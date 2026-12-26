# Core Craft Java Port

Port of the Core Craft (CCR) Bedrock add-on to Forge 1.20.1 and NeoForge 1.21.1.

Repository: https://gitlab.com/leonardo.devrkart/corecraft-java-port

## Status
Phases 1–4 complete. Phase 5 (Polish & Release) underway.

- Full generators for 657 blocks/items and entities
- AzureLib + Fancy Tab Sections + FTB Quests hard dependencies
- Soft compatibility with ImmersiveUI, Inventory Interactions, FWA
- Continuous portal VFX, trading, quest (via FTB Quests), structure stubs
- Data gen, client testing, and packaging docs

## Quick Start
```bash
./tools/setup_libs.sh /path/to/provided/jars
python tools/generate_full_registry.py --bp /path/to/BP --out forge-1.20.1/src/main/java/dev/theosis/corecraft/registry/BlockRegistry.java
cd forge-1.20.1 && ./gradlew build
```

See docs/ROADMAP.md for the full staged plan.
