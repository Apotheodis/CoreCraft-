# NeoForge 1.21.1 libs/

The CI setup script downloads the runtime-test dependencies into this directory:

- AzureLib
- FancyTabSections
- Better Combat
- Player Animator
- Cloth Config

Run `bash tools/setup_libs.sh` from the repository root. The Forge and NeoForge jobs copy these JARs into the HeadlessMC test instance so the boot test exercises the Better Combat integration.

Other optional local-only libraries may be placed here when needed. Do not commit JAR binaries to Git.

Additional local compileOnly libraries for optional integrations (provide these locally when working on those integrations):
- ftb-quests-neoforge-2101.1.42.jar
- ImmersiveUI-NEOFORGE-0.3.3+1.21.1.jar
- InventoryInteractions-2.4.0+1.21.1+neoforge.jar
- fwa+1.21.1-neoforge-1.3.19.jar

AzureLib is resolved from Modrinth Maven and does not need to be copied manually.
