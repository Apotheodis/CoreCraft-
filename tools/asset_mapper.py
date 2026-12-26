#!/usr/bin/env python3
"""
Basic asset path mapper stub.
Walks RP/textures and emits a remap table (Bedrock path → Java assets/corecraft/textures/...).
"""
import argparse
from pathlib import Path

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--rp", type=Path, required=True)
    args = p.parse_args()
    print("Asset mapper skeleton. Implement texture walk and path rewrite next.")
    # TODO: for f in (args.rp / "textures").rglob("*"): emit mapping

if __name__ == "__main__":
    main()
