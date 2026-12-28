# Forge 1.20.1 libs/

The CI setup script downloads the runtime-test dependencies into this directory:

- AzureLib
- FancyTabSections
- Better Combat
- Player Animator
- Cloth Config

Run `bash tools/setup_libs.sh` from the repository root. The Forge and NeoForge jobs copy these JARs into the HeadlessMC test instance so the boot test exercises the Better Combat integration.

Other optional local-only libraries may be placed here when needed. Do not commit JAR binaries to Git.

Additional local compileOnly libraries for optional integrations (provide these locally when working on those integrations):
- ftb-quests-forge-2001.4.22.jar
- ImmersiveUI-FORGE-0.3.0.jar
- InventoryInteractions-2.4.0+1.20.1+forge.jar
- fwa+1.20.1-forge-1.3.15-patch.3.jar

AzureLib is resolved from Modrinth Maven and does not need to be copied manually.
