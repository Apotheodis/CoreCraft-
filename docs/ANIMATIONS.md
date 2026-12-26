# Animation Library Recommendation

**Use AzureLib.**

AzureLib is a maintained fork of GeckoLib 4.x with:
- Extended Molang runtime closer to Bedrock parity (strings, arrays, for_each, entity queries)
- Own Blockbench plugin with direct .geo.json / .animation.json export
- Better support for Bedrock-style models and animations
- Per-bone hitboxes, procedural animation, multi-controller
- Active development and migration guides from GeckoLib

GeckoLib remains widely used and reads Bedrock .geo/.animation files, but AzureLib is the stronger choice for a Bedrock-to-Java port because of the Molang improvements and dedicated tooling.

Setup (both loaders):
- Add AzureLib as a dependency (CurseForge / Modrinth for 1.20.1 Forge and 1.21.1 NeoForge)
- Convert models in Blockbench with the AzureLib plugin
- Implement GeoEntity / AzEntityRenderer pattern on custom entities

See https://moddedmc.wiki/project/azurelib for docs.
