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

# Better Combat and its required runtime libraries for compatibility boot tests.
fetch "https://cdn.modrinth.com/data/5sy6g3kz/versions/rnhiaw3t/bettercombat-forge-1.9.0%2B1.20.1.jar" "$ROOT/forge-1.20.1/libs/bettercombat-forge-1.9.0+1.20.1.jar"
fetch "https://cdn.modrinth.com/data/gedNE4y2/versions/xe2EVE6q/player-animation-lib-forge-1.0.2-rc1%2B1.20.jar" "$ROOT/forge-1.20.1/libs/player-animation-lib-forge-1.0.2-rc1+1.20.jar"
fetch "https://cdn.modrinth.com/data/9s6osm5g/versions/XDxq18VI/cloth-config-11.1.165-forge.jar" "$ROOT/forge-1.20.1/libs/cloth-config-11.1.165-forge.jar"
fetch "https://cdn.modrinth.com/data/5sy6g3kz/versions/VhIOvcXP/bettercombat-neoforge-2.4.0%2B1.21.1.jar" "$ROOT/neoforge-1.21.1/libs/bettercombat-neoforge-2.4.0+1.21.1.jar"
fetch "https://cdn.modrinth.com/data/gedNE4y2/versions/HJZB6bmA/player-animation-lib-forge-2.0.4%2B1.21.1.jar" "$ROOT/neoforge-1.21.1/libs/player-animation-lib-forge-2.0.4+1.21.1.jar"
fetch "https://cdn.modrinth.com/data/9s6osm5g/versions/hKRoaPL6/cloth-config-15.0.166-neoforge.jar" "$ROOT/neoforge-1.21.1/libs/cloth-config-15.0.166-neoforge.jar"

echo "Dependency JARs:"
ls -l "$ROOT/forge-1.20.1/libs" "$ROOT/neoforge-1.21.1/libs"
