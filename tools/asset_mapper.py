#!/usr/bin/env python3
"""
Maps Bedrock RP texture paths to Java assets/corecraft/textures/.
"""
import argparse
from pathlib import Path

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--rp", type=Path, required=True)
    p.add_argument("--out", type=Path, default=Path("texture_map.txt"))
    args = p.parse_args()
    mappings = []
    tex = args.rp / "textures"
    if tex.exists():
        for f in tex.rglob("*.png"):
            rel = f.relative_to(tex)
            mappings.append(f"{rel} -> assets/corecraft/textures/{rel}")
    args.out.write_text("\n".join(mappings[:100]))  # sample
    print(f"Mapped {len(mappings)} textures (sample written)")

if __name__ == "__main__":
    main()
