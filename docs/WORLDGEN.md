# Worldgen Port Notes

Bedrock has extensive template pools under worldgen/template_pools/cc/ (villages, temples, castles, mineshafts, etc.) and structures.

Java side:
- Structure / StructureSet / Processor / TemplatePool via data gen or JSON in data/corecraft/worldgen/
- Jigsaw-based for villages and large structures
- Bedrock structure files (.mcstructure or JSON) need conversion or re-export

Stub: create data/corecraft/worldgen/structure_set/ for first pass of key structures (arctic_temple, desert_temple, etc.).
