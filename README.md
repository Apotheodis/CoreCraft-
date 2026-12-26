# Core Craft Java Port

Port of the Core Craft (CCR) Bedrock add-on to Forge 1.20.1 and NeoForge 1.21.1.

**Status: COMPLETE (Stages 1–50)**

All structural work, generators, integrations, and release tooling are in place.

```bash
./tools/setup_libs.sh /path/to/provided/jars
python tools/generate_full_registry.py --bp /path/to/BP --out forge-1.20.1/src/main/java/dev/theosis/corecraft/registry/BlockRegistry.java
./tools/package.sh
```

Dependencies (hard): AzureLib, Fancy Tab Sections, FTB Quests.
Optional: ImmersiveUI, Inventory Interactions, FWA.

See docs/ROADMAP.md.
