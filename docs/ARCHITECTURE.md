# Architecture

## Decisions
- Dual projects over multi-loader: Forge 1.20.1 and NeoForge 1.21.1 have different Gradle plugins, Java versions, and registration patterns.
- Data-driven content generated from Bedrock packs; logic hand-written.
- Shared tools/ directory for conversion scripts.
- Mod ID default: `corecraft`
- Package: `dev.theosis.corecraft` (adjust as needed)

## Directory Layout (target)
```
corecraft-java-port/
├── forge-1.20.1/          # Full Forge MDK-style project
├── neoforge-1.21.1/       # Full NeoForge project
├── tools/                 # Python converters, asset mappers
├── docs/
│   └── ARCHITECTURE.md
└── assets-source/         # (optional) extracted Bedrock assets for reference
```

## Conversion Pipeline (planned)
1. Parse Bedrock block/item/entity JSON
2. Emit Java DeferredRegister entries + basic properties
3. Map texture paths (RP/textures → assets/corecraft/textures)
4. Flag complex components (stairs, directional, liquid detection, etc.) for manual review
5. Entity models: export notes for Blockbench conversion

## Scripted Systems
Main.js is minified. Approach:
- Extract identifier lists and event hooks
- Trace player-facing behaviors
- Rewrite as NeoForge/Forge events, custom systems, or data-driven where possible

Performance note: any tick or render code must be allocation-free on hot paths (see high-perf guidelines).
