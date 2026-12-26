#!/usr/bin/env python3
"""
Stub generator for EntityRegistry entries from Bedrock entities.
Extend to emit full RegistryObject lines for all 267 entities.
"""
import argparse, json
from pathlib import Path

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--bp", type=Path, required=True)
    args = p.parse_args()
    ents = []
    for f in (args.bp / "entities").rglob("*.json"):
        try:
            data = json.loads(f.read_text())
            i = data.get("minecraft:entity", {}).get("description", {}).get("identifier")
            if i and i.startswith("cc:"):
                ents.append(i)
        except: pass
    print(f"Found {len(set(ents))} entities. Sample: {sorted(set(ents))[:5]}")
    # TODO: emit Java

if __name__ == "__main__":
    main()
