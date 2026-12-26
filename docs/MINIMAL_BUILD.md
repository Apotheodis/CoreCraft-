# Minimal Functional JAR

The current code is set up to compile and produce a loadable JAR with the partial registry and all system skeletons.

## Steps to produce a .jar

1. Place the required dependency JARs in `forge-1.20.1/libs/`:
   - azurelib-neo-1.20.1-3.2.16.jar
   - fancytabsections-7.0-FORGE-1.20.1.jar
   - ftb-quests-forge-2001.4.22.jar
   (use `./tools/setup_libs.sh`)

2. Ensure `build.gradle` has the compileOnly lines uncommented (already done).

3. From `forge-1.20.1/`:
   ```bash
   ./gradlew build
   ```

4. The mod JAR will be in `forge-1.20.1/build/libs/corecraft-*.jar`.

This JAR will:
- Load on a Forge 1.20.1 server/client
- Register the sample blocks/items, entities, particles, and creative tab
- Run the portal VFX, trading, and quest (FTB Quests) event handlers
- Require AzureLib, Fancy Tab Sections, and FTB Quests to be present

For the full 657 blocks, run the generator and replace `BlockRegistry.java` before building.

Status: minimal functional JAR path ready.
