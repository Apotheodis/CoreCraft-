# Core Craft Java Port

Port of the Core Craft (CCR) Bedrock add-on to Forge 1.20.1 and NeoForge 1.21.1.

Repository: https://gitlab.com/leonardo.devrkart/corecraft-java-port

## Build Instructions

### Forge 1.20.1
```bash
cd forge-1.20.1
# Place fancytabsections-7.0-FORGE-1.20.1.jar in libs/
./gradlew genIntellijRuns
./gradlew build
```

### NeoForge 1.21.1
```bash
cd neoforge-1.21.1
# Place matching NeoForge JARs in libs/
./gradlew runClient
```

## Generate Full Content
```bash
python tools/generate_full_registry.py --bp /path/to/extracted/BP --out forge-1.20.1/src/main/java/dev/theosis/corecraft/registry/BlockRegistry.java
```

Fancy Tab Sections is a hard dependency. Other mods (Inventory Interactions, ImmersiveUI, FWA) are optional.

See docs/ for stages, architecture, and integration notes.
