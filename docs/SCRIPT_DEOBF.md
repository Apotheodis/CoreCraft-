# Script Deobfuscation Progress

main.js structure (minified):
- Top-level classes with hex names (_0x7b2bf2 etc.)
- Utility functions for vectors, spheres, cylinders, distances
- Systems registered in an array and initialized
- Portal system: tracks end portals via dynamic properties, spawns particles on activation
- Form module exported

High-priority systems identified for rewrite:
1. Portal / End portal VFX and interaction
2. Villager / trading / quest economy
3. Custom structure events (temples, castles)
4. Particle and ambient VFX loops
5. Player progression / survival modifiers

Next pass: extract string literals for event names and system titles.
