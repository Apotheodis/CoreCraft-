# Core Craft Java Port

Port of the Core Craft (CCR) Bedrock add-on to Forge 1.20.1 and NeoForge 1.21.1.

**Status: Bedrock content imported (Wave 5).** Both loaders compile and load the content imported from the official Core Craft Bedrock packs v1.2.10 (`BP_CCR_CCR` + `RP_CCR_CCR`) and the v1.0.2 ambience addon (`BP_CCR_CCA` + `RP_CCR_CCA`):

| Content | Imported |
| --- | --- |
| Blocks (each with a `BlockItem`) | 672 (657 base + 15 addon) |
| Items | 664 (654 base + 10 addon), of which 311 are block items and 353 are standalone items |
| Entities cataloged in `data/identifiers.json` | 281 (279 base + 2 addon); entity registration is a later wave |
| Recipes converted and installed | 734 of 763 (29 skipped: ingredients that do not exist in Java 1.20.1/1.21.1, such as pale oak, poplar, and copper nugget) |
| Referenced PNG textures copied | 1,110 |

Villager Soldier recruitment is **Sneak + Attack (left-click)** on an Advanced Villager while holding an eligible non-legendary weapon. Core Craft weapons with secondary attacks (battle axes, javelins, scythes, staves, Stormbreaker, Fire Sword) fire them by **holding Right-Click** and releasing after 10 ticks; sneak is not required.

Re-run the import with:

```bash
python3 tools/import_bedrock_pack.py --bp <BP zip> --rp <RP zip> --mcaddon <addon.mcaddon> --out . --install
```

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
