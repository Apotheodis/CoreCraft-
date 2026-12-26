# Core Craft Java Port

Port of the Core Craft (CCR) Bedrock add-on to Forge 1.20.1 and NeoForge 1.21.1.

**Status: buildable sample slice.** Both loaders compile and load a small registered content set. The full Bedrock content volume is not in this repository yet.

## Build

~~~bash
./tools/setup_libs.sh
cd forge-1.20.1 && ./gradlew clean build --no-configuration-cache
cd ../neoforge-1.21.1 && ./gradlew clean build
~~~

Outputs:

- forge-1.20.1/build/libs/corecraft-forge-1.20.1-0.1.0.jar
- neoforge-1.21.1/build/libs/corecraft-0.1.0.jar

AzureLib 3.2 is required at runtime. Fancy Tab Sections and FTB Quests are optional.

See CHANGELOG.md and docs/ROADMAP.md.
