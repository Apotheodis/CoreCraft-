# Script Analysis — Bedrock main.js

The 1.4 MB main.js is heavily minified/obfuscated (hex class names, single-line).

Initial extraction:
- References ~1762 unique cc: identifiers
- Contains systems for: portals, particles (portal_fire_fly, portal_x/z), form/UI, dynamic properties, timeouts, sphere/cylinder math utilities
- Likely drives: custom survival loops, VFX, quests, trading, structure interactions, entity behaviors

Approach:
1. Beautify + partial deobfuscate key classes
2. Trace event subscriptions (player interact, tick, entity spawn)
3. Map to Forge/NeoForge events or custom systems
4. Prioritize player-facing: survival mechanics, VFX, quests

Next: extract top-level class list and event hooks.
