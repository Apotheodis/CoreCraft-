# NeoForge 1.21.1 libs/

The CI setup script downloads the runtime-test dependencies into this directory:

- AzureLib
- FancyTabSections
- Better Combat
- Player Animator
- Cloth Config

Run `bash tools/setup_libs.sh` from the repository root. The Forge and NeoForge jobs copy these JARs into the HeadlessMC test instance so the boot test exercises the Better Combat integration.

Other optional local-only libraries may be placed here when needed. Do not commit JAR binaries to Git.
