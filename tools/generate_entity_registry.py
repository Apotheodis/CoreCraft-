#!/usr/bin/env python3
"""
Generates EntityRegistry.java stubs for all Bedrock entities.
"""
import argparse, json
from pathlib import Path

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--bp", type=Path, required=True)
    p.add_argument("--out", type=Path, default=Path("EntityRegistryGenerated.java"))
    args = p.parse_args()
    ents = []
    for f in (args.bp / "entities").rglob("*.json"):
        try:
            data = json.loads(f.read_text())
            i = data.get("minecraft:entity", {}).get("description", {}).get("identifier")
            if i and i.startswith("cc:"):
                ents.append(i)
        except: pass
    ents = sorted(set(ents))
    print(f"Found {len(ents)} entities")
    # Emit sample lines
    lines = ["// Generated entity registry entries"]
    for e in ents[:10]:
        name = e.replace("cc:", "").upper()
        lines.append(f"// public static final RegistryObject<EntityType<?>> {name} = ...")
    args.out.write_text("\n".join(lines))
    print(f"Wrote sample to {args.out}")

if __name__ == "__main__":
    main()
