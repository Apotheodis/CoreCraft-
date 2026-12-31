# Dedicated Server Compatibility Testing

Core Craft targets Forge 1.20.1 and NeoForge 1.21.1. A client boot or integrated single-player world is not a substitute for a dedicated-server launch: the classloading, environment annotations, mod metadata side filters, and optional integration paths differ.

## CI dedicated-server profile

The `forge-build` and `neoforge-build` jobs run `tools/ci_dedicated_server_smoke.py` after compilation and before the headless client test.

The script invokes each loader's Gradle development `runServer` task and stages this runtime profile. It disables Gradle's `configure-on-demand` optimization for the launch because ForgeGradle 6 registers run tasks during project evaluation; with configure-on-demand enabled, the run task may not be present in the requested task graph. The ForgeGradle client/server runs also set AzureLib's documented `mixin.env.remapRefMap=true` and `mixin.env.refMapRemappingFile` to `build/createSrgToMcp/output.srg`, so AzureLib's published SRG refmap resolves against named development mappings. NeoForge ModDevGradle defaults its run game directory to the project's `run` folder, so the NeoForge smoke stages its profile there as well.

- Core Craft from the loader's Gradle development source set.
- AzureLib (required for Core Craft entity rendering/runtime classes).
- Better Combat.
- Player Animator.
- Cloth Config.
- **Not installed:** Fancy Tab Sections (client-only optional API) and FTB Quests (optional progression integration).

It accepts the EULA in the isolated CI run directory, disables online authentication for the local smoke process, waits for the native loader server to reach the normal `Done (...)` state, verifies Core Craft initialization, confirms Better Combat was discovered, confirms FTB Quests is absent, and sends the normal `stop` command. It captures the Gradle/server output at `build/ci-dedicated-server-smoke.log`.

This profile is deliberately small and deterministic. It validates loader-side dedicated-server classloading and the Better Combat server-side co-load path while exercising optional integrations being absent. It does not prove full in-game multiplayer behavior, remote client/server synchronization, or compatibility with every content mod.

## Client-side profile

The existing `headlesshq/mc-runtime-test` action launches the Minecraft **client**, joins a single-player world, and runs the registered GameTests. The CI stages AzureLib, Fancy Tab Sections, Better Combat, Player Animator, and Cloth Config for that profile. This is the positive co-load path for the optional creative-tab API and the Better Combat client resource/animation stack.

The action is not a dedicated-server test. Keep the client and server validations as separate required gates.

## Extending the matrix

Add extra mods only through version-pinned profiles for the exact game + loader target. Keep client-only dependencies out of the server profile. Recommended next content profiles are Curios, Create, and Farmer's Delight; recommended client profiles are JEI, EMI, Jade, Embeddium, and (where a supported matching build exists) Oculus. ModernFix and FerriteCore should be added to separate stress/performance profiles so startup or memory regressions can be isolated from gameplay/integration failures.

Record exact mod file names, version IDs, loader version, Java version, server/client role, logs, and tested scenarios. A startup pass is a co-load smoke test, not proof of every feature interaction.
