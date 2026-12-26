# Contributing

## Setup

```bash
bash tools/setup_libs.sh          # fetches pinned AzureLib and Fancy Tab Sections jars into */libs
cd forge-1.20.1 && JAVA_HOME=/opt/jdks/jdk-17 ./gradlew clean selfTest build
cd ../neoforge-1.21.1 && JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew clean selfTest build
python3 -m unittest discover -s tools -p 'test_*.py'
```

## Guidelines

- Keep Forge 1.20.1 and NeoForge 1.21.1 in parity: mirror gameplay changes in both projects.
- Keep optional integrations (FTB Quests, Fancy Tab Sections) behind isolated classes and optional dependency declarations.
- Do not invent block, item, or entity identifiers; content ids must come from the Bedrock source packs.
- Keep tick paths allocation-light (packed positions, reused cursors).
- Run `selfTest` and a headless Minecraft launch for both loaders before requesting review.
- Update `CHANGELOG.md` under `[Unreleased]` and `docs/ROADMAP.md` when scope changes.

## Branches and merge requests

Branch from the current integration branch, keep each MR scoped to non-overlapping files where possible, and fill in the merge request template.
