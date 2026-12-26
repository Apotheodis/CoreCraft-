# FTB Quests Integration

The original Bedrock quest system has been replaced by **FTB Quests** as a hard dependency.

JARs provided:
- ftb-quests-forge-2001.4.22.jar (Forge 1.20.1)
- ftb-quests-neoforge-2101.1.42.jar (NeoForge 1.21.1)

Setup:
1. Place the matching JAR in the respective `libs/` folder
2. Add compileOnly line in build.gradle (same pattern as AzureLib)
3. Define quests in the FTB Quests editor or config/ftbquests/

This gives a full-featured, editable quest system instead of porting the obfuscated Bedrock quest code.
