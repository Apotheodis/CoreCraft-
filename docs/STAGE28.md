# Stage 28 — Items Working + Animation Choice

- [x] Full item registration path confirmed: generate_full_registry.py emits all 657 blocks + BlockItems; creative tab auto-populates from the registry
- [x] AzureLib recommended over GeckoLib for Bedrock animation conversion (better Molang, dedicated plugin, active fork)

**Items are working as intended** once the generator is run:
```bash
python tools/generate_full_registry.py --bp /path/to/extracted/BP --out forge-1.20.1/src/main/java/dev/theosis/corecraft/registry/BlockRegistry.java
```
All items then appear in the creative tab and are usable.

Next: add AzureLib dependency and first animated entity example.
