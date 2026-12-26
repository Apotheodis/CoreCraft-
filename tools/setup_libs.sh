#!/bin/bash
# Helper to place provided dependency JARs into the correct libs/ folders.
# Usage: ./tools/setup_libs.sh /path/to/folder/containing/the/jars

SRC="${1:-/workspace/attachments}"

mkdir -p forge-1.20.1/libs neoforge-1.21.1/libs

# Forge 1.20.1
cp "$SRC"/azurelib-neo-1.20.1-3.2.16.jar forge-1.20.1/libs/ 2>/dev/null || true
cp "$SRC"/fancytabsections-7.0-FORGE-1.20.1.jar forge-1.20.1/libs/ 2>/dev/null || true
cp "$SRC"/ftb-quests-forge-2001.4.22*.jar forge-1.20.1/libs/ 2>/dev/null || true
cp "$SRC"/ImmersiveUI-FORGE*.jar forge-1.20.1/libs/ 2>/dev/null || true
cp "$SRC"/InventoryInteractions-2.4.0+1.20.1+forge.jar forge-1.20.1/libs/ 2>/dev/null || true
cp "$SRC"/fwa+1.20.1-forge*.jar forge-1.20.1/libs/ 2>/dev/null || true

# NeoForge 1.21.1
cp "$SRC"/azurelib-neo-1.21.1-3.2.15.jar neoforge-1.21.1/libs/ 2>/dev/null || true
cp "$SRC"/fancytabsections-7.0-NEOFORGE-1.21.1.jar neoforge-1.21.1/libs/ 2>/dev/null || true
cp "$SRC"/ftb-quests-neoforge-2101.1.42.jar neoforge-1.21.1/libs/ 2>/dev/null || true
cp "$SRC"/ImmersiveUI-NEOFORGE*.jar neoforge-1.21.1/libs/ 2>/dev/null || true
cp "$SRC"/InventoryInteractions-2.4.0+1.21.1+neoforge.jar neoforge-1.21.1/libs/ 2>/dev/null || true
cp "$SRC"/fwa+1.21.1-neoforge*.jar neoforge-1.21.1/libs/ 2>/dev/null || true

echo "Libs folders populated (JARs are local-only, not committed)."
ls -l forge-1.20.1/libs/ neoforge-1.21.1/libs/
