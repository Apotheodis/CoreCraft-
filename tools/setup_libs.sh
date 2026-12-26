#!/bin/bash
# Download the compile/runtime dependency JARs used by Core Craft.
# Usage: ./tools/setup_libs.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$ROOT/forge-1.20.1/libs" "$ROOT/neoforge-1.21.1/libs"

fetch() {
  local url="$1"
  local dest="$2"
  if [ ! -f "$dest" ]; then
    echo "Downloading $(basename "$dest")"
    curl -fsSL "$url" -o "$dest"
  fi
}

fetch "https://cdn.modrinth.com/data/7zlUOZvb/versions/e4ZiVdR5/azurelib-neo-1.20.1-3.2.16.jar" "$ROOT/forge-1.20.1/libs/azurelib-neo-1.20.1-3.2.16.jar"
fetch "https://cdn.modrinth.com/data/K0NYarUG/versions/DWjIwSi8/fancytabsections-7.0-FORGE-1.20.1.jar" "$ROOT/forge-1.20.1/libs/fancytabsections-7.0-FORGE-1.20.1.jar"
fetch "https://cdn.modrinth.com/data/7zlUOZvb/versions/2XdshL4n/azurelib-neo-1.21.1-3.2.15.jar" "$ROOT/neoforge-1.21.1/libs/azurelib-neo-1.21.1-3.2.15.jar"
fetch "https://cdn.modrinth.com/data/K0NYarUG/versions/eYkZTDV9/fancytabsections-7.0-NEOFORGE-1.21.1.jar" "$ROOT/neoforge-1.21.1/libs/fancytabsections-7.0-NEOFORGE-1.21.1.jar"

echo "Dependency JARs:"
ls -l "$ROOT/forge-1.20.1/libs" "$ROOT/neoforge-1.21.1/libs"
