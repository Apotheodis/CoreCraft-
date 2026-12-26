# Packaging Notes

## Dual-loader release
1. Run generators to emit full registries
2. Place all libs/ JARs
3. `./gradlew build` in both forge-1.20.1 and neoforge-1.21.1
4. Output JARs in build/libs/

## CurseForge / Modrinth
- Include both loader JARs
- List dependencies: AzureLib, Fancy Tab Sections, FTB Quests (required)
- Optional: ImmersiveUI, Inventory Interactions, FWA

## Assets
- Run asset_mapper.py to prepare texture paths
- Convert models with AzureLib Blockbench plugin
