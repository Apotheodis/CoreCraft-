# Compatibility Notes

Optional soft dependencies declared for:

- fancytabsections (Fancy Tab Sections 7.0) — creative tab sections
- inventory_interactions (Inventory Interactions 2.4) — inventory UX
- immersiveui (ImmersiveUI 0.3.x) — UI enhancements
- fwa (Fancy World Animations 1.3.x) — world animations

Both Forge 1.20.1 and NeoForge 1.21.1 variants.

These are `mandatory=false` so the mod loads with or without them. No hard API coupling yet; if specific integration (e.g. custom tab sections or inventory hooks) is needed later, add compileOnly dependencies and conditional code.

Mod IDs extracted from the provided JARs.
