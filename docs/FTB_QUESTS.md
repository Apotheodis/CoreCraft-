# FTB Quests Compatibility

FTB Quests is an **optional** companion mod, not a hard dependency. Core Craft progression remains available through its own vanilla advancement path when FTB Quests is not installed.

## Declared loader ranges

- Forge 1.20.1: optional `ftbquests` mod dependency, version range `[2001.4,)`.
- NeoForge 1.21.1: optional `ftbquests` mod dependency, version range `[2101.1,)`.

Matching FTB Quests JARs may be installed on the relevant game/loader profile. Do not copy a Forge JAR into a NeoForge instance or vice versa.

## Actual bridge behavior

The current `FtbQuestsBridge`:

1. Checks the `enableFtbQuestsBridge` config option.
2. Checks whether the `ftbquests` mod is loaded.
3. Looks for known FTB Quests API class names reflectively, without directly linking FTB classes from Core Craft common code.
4. Logs the detected/absent state.

**Limit:** The current bridge does not register FTB quests or invoke the FTB quest progress API when a Core Craft quest is completed. Its completion callback is currently a no-op apart from debug logging. Core Craft rewards and progression do not depend on FTB Quests.

A real FTB Quests integration needs a version-pinned API contract and a test that completes a Core Craft quest on a dedicated server, observes the corresponding FTB quest progress, and proves that Core Craft rewards are still delivered exactly once when FTB is absent or its API is incompatible.

## Compatibility policy

- Keep FTB Quests optional in both metadata files.
- Do not load FTB classes from common static fields or method signatures.
- Treat missing or changed FTB API classes as an inactive optional integration, not a Core Craft startup failure.
- Test absent, supported, unsupported, and mismatched client/server FTB versions.
