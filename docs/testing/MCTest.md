# MCTest interactive mod testing

MCTest is a dev-only Minecraft client test harness. It exposes real player input, world state, GameTests, logs, and screenshots to an MCP client. It is not packaged into CoreCraft's release JAR or POM.

## Start a test client

From the repository root, use a connected MCP client that supports the repository's `.mcp.json`:

- NeoForge 1.21.1: `./gradlew :neoforge-1.21.1:runClient` (MCTest `1.21.1.1` is published).
- Forge 1.20.1: `./gradlew :forge-1.20.1:runClient` remains available, but the upstream MCTest release table does not currently list a Forge 1.20.1 artifact. When it is published, enable it with `-PmctestForgeVersion=<published-version>`; until then the Forge build does not resolve an unavailable artifact.

The MCTest MCP server requires Node.js 22 or newer and starts with `npx -y mctest-mcp`. The server connects to the client on loopback port `25599`.

## Suggested CoreCraft checks

1. Wait for the client to become ready, then create a clean creative test world.
2. Run the registered GameTests and inspect individual failures.
3. Equip each armor-slot wearable and inspect front, side, back, crouch, and movement screenshots.
4. Equip each offhand backpack and verify it remains in the offhand while its back attachment renders.
5. Install Better Combat in the test runtime and verify representative CoreCraft weapons load their profiles, attack, and animate without input conflicts.
6. Inspect client logs after each test and retain screenshots for regressions.

Use the MCTest tools `mc_status`, `mc_wait_ready`, `mc_world_create`, `mc_command`, `mc_screenshot`, `mc_gametest_list`, `mc_gametest_run`, and `mc_logs`.

## Dependency boundary

MCTest is declared only in each loader's development runtime. Keep `transitive = false`; do not add it to mod metadata or production dependencies. The ordinary CI build, server smoke tests, and GameTests remain required independently of MCTest.
