# AzureLib Integration

AzureLib is now a **hard dependency** (`mandatory=true`, version [3.2,)).

JARs provided:
- azurelib-neo-1.20.1-3.2.16.jar (Forge 1.20.1)
- azurelib-neo-1.21.1-3.2.15.jar (NeoForge 1.21.1)

Setup:
1. Place the matching JAR in `forge-1.20.1/libs/` or `neoforge-1.21.1/libs/`
2. Uncomment the compileOnly line in the respective build.gradle
3. Convert Bedrock models/animations in Blockbench with the AzureLib plugin
4. Implement GeoEntity + renderer (see AnimatedSoldier.java example)

This enables full Bedrock-style animation porting with better Molang support.
