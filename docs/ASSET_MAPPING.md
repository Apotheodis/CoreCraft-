# Asset Mapping Notes

Bedrock RP textures (≈8000 files under textures/) map to:
`assets/corecraft/textures/block/`, `textures/item/`, `textures/entity/`

- Block models: most can use cube_all or stairs/slab parents; custom models need Blockbench export to Java JSON.
- Entity models: Bedrock .geo.json → Blockbench → Java model + renderer.
- Sounds: sounds.json + sound files copy with namespace change (cc: → corecraft:).
- Particles: Bedrock particle JSON → Forge/NeoForge particle system (client-side).

Conversion script extension planned: walk RP/textures and emit path remap table.
