#!/bin/bash
# Package both loader builds after generation and libs setup
set -e

echo "Building Forge 1.20.1..."
(cd forge-1.20.1 && ./gradlew build)

echo "Building NeoForge 1.21.1..."
(cd neoforge-1.21.1 && ./gradlew build)

echo "Done. JARs are in */build/libs/"
