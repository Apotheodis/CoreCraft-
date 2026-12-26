# Fancy Tab Sections Integration

Fancy Tab Sections is now a **hard dependency** (`mandatory=true`).

To use the API:
1. Place `fancytabsections-7.0-FORGE-1.20.1.jar` (or NeoForge equivalent) in `forge-1.20.1/libs/` or `neoforge-1.21.1/libs/`.
2. Add to build.gradle:
```
repositories {
    flatDir { dirs 'libs' }
}
dependencies {
    compileOnly fg.deobf("fancytabsections:fancytabsections-7.0-FORGE-1.20.1") // adjust name
}
```
3. Register sections via the FTS API (see `CoreCraftSection.java` example).

This gives proper sectioned creative tabs for the 657 blocks / items.
