#!/usr/bin/env python3
"""
v0 converter: extract all cc: identifiers from Bedrock BP into data/identifiers.json
"""
import argparse
import json
from pathlib import Path

def extract_id(path: Path):
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        for key in ("minecraft:block", "minecraft:item", "minecraft:entity"):
            if key in data:
                return data[key]["description"]["identifier"]
    except Exception:
        return None
    return None

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--bp", type=Path, required=True, help="Extracted behavior pack root")
    parser.add_argument("--out", type=Path, default=Path("data/identifiers.json"))
    args = parser.parse_args()

    result = {"blocks": [], "items": [], "entities": []}
    for folder, key in [("blocks", "blocks"), ("items", "items"), ("entities", "entities")]:
        d = args.bp / folder
        if not d.exists():
            continue
        for f in d.rglob("*.json"):
            ident = extract_id(f)
            if ident and ident.startswith("cc:"):
                result[key].append(ident)

    for k in result:
        result[k] = sorted(set(result[k]))

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(result, indent=2))
    print(f"Wrote {len(result['blocks'])} blocks, {len(result['items'])} items, {len(result['entities'])} entities to {args.out}")

if __name__ == "__main__":
    main()
