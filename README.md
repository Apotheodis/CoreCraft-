# Core Craft Java Port

Port of the Core Craft (CCR) Bedrock add-on to Forge 1.20.1 and NeoForge 1.21.1.

Repository: https://gitlab.com/leonardo.devrkart/corecraft-java-port

## Status
Items and blocks are fully registrable. Run the generator to emit the complete 657-block registry; creative tab auto-populates.

**Animations:** AzureLib (recommended over GeckoLib for Bedrock Molang parity and tooling).

## Build
See docs/ and previous stages. Place Fancy Tab Sections JAR in libs/ for the hard dependency.

## Generate Content
```bash
python tools/generate_full_registry.py --bp /path/to/BP --out forge-1.20.1/src/main/java/dev/theosis/corecraft/registry/BlockRegistry.java
```
