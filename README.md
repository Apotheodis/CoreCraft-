# Core Craft Java Port

Port of the Core Craft (CCR) Bedrock add-on to Forge 1.20.1 and NeoForge 1.21.1.

**Status: Ready for release builds.**

Phases 1–5 structurally complete. Run the generators, place the provided dependency JARs, and build.

```bash
./tools/setup_libs.sh /path/to/jars
python tools/generate_full_registry.py --bp /path/to/BP --out forge-1.20.1/src/main/java/dev/theosis/corecraft/registry/BlockRegistry.java
./tools/package.sh
```

See docs/ROADMAP.md and docs/RELEASE_CHECKLIST.md.
