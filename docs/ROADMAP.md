# Core Craft Java Port — Roadmap

The earlier stage notes marked phases 1-50 complete. That status was not accurate: the repository was a skeleton, Forge could not build, and NeoForge did not register content.

## Done in the buildable vertical slice
- Forge 1.20.1 and NeoForge 1.21.1 produce loadable jars.
- Sample blocks, creative tab, portal particles, soldiers, and custom villagers register and load.
- AzureLib 3.2 renderer path is wired for animated_soldier.
- Fancy Tab Sections is optional and isolated.
- FTB Quests is optional because no quest API is called yet.

## Still missing
- Original Bedrock BP/RP and main.js are not in the repository, so the full 657 / 654 / 267 content set cannot be generated from source.
- Converted Bedrock models, textures, sounds, structures, and trade tables.
- FTB Quests chapter content.
- Gameplay parity for scripted survival systems.
