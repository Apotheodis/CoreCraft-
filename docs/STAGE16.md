# Stage 16 — Soft Compatibility

- [x] Optional dependency declarations added to both mods.toml / neoforge.mods.toml
- [x] Compatibility notes written

The mod will now load alongside all eight provided JARs without hard requirement.

Next: if deeper integration is desired (e.g. registering tabs with Fancy Tab Sections API or inventory hooks), add the JARs as localRuntime/compileOnly and implement conditional code.

Status: compatible at load level.
