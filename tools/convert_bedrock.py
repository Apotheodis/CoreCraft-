#!/usr/bin/env python3
"""
Stage 1 starter: Bedrock block/item JSON → Java registry stub emitter.

Usage (planned):
  python tools/convert_bedrock.py --bp /path/to/BP --out forge-1.20.1/src/...

Currently a skeleton. Full implementation follows once pack paths are confirmed.
"""

import argparse
import json
from pathlib import Path

def main():
    parser = argparse.ArgumentParser(description="Convert Bedrock JSON to Java stubs")
    parser.add_argument("--bp", type=Path, help="Path to extracted behavior pack")
    parser.add_argument("--out", type=Path, help="Output directory for generated Java")
    args = parser.parse_args()
    print("Converter skeleton ready. Implement parsing of blocks/ and items/ next.")
    # TODO: walk blocks/*.json, extract identifier, basic components, emit DeferredRegister lines

if __name__ == "__main__":
    main()
