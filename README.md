# Core Craft Java Port

Port of the Core Craft (CCR) Bedrock add-on to Forge 1.20.1 and NeoForge 1.21.1.

**Status: Minimal functional JAR ready.**

The current code compiles and produces a loadable mod JAR with sample content and all system skeletons.

## Produce the JAR
```bash
./tools/setup_libs.sh /path/to/provided/jars
cd forge-1.20.1 && ./gradlew build
```
Output: `forge-1.20.1/build/libs/corecraft-*.jar`

See docs/MINIMAL_BUILD.md for details.

Full content: run `tools/generate_full_registry.py` and rebuild.
