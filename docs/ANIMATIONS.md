# CoreCraft Bedrock Animation Pipeline

CoreCraft uses AzureLib on both supported loaders:

- Forge 1.20.1 / Java 17, using AzureLib's `mod.azure.azurelib.simple` API.
- NeoForge 1.21.1 / Java 21, using AzureLib's `mod.azure.azurelib.common.simple` API.

## Current implementation

`tools/generate_bedrock_entity_assets.py` scans the original Resource Pack's
`animations/**/*.json` tree and indexes each animation identifier to its source
file. For every imported client entity, it resolves direct values from the
`description.animations` map, copies the needed animation JSON, and adds the
resulting AzureLib resource locations to the schema-v2
`assets/corecraft/bedrock/entity-renderers.json` manifest.

Animation files are parsed by the existing Bedrock importer and emitted as strict
JSON. This retains supported bone channels, keyframe times, interpolation data,
loop metadata and other source fields while removing source comments/trailing
commas that would make the generated resource invalid JSON.

The renderer uses AzureLib's Simple entity animator. All resolved direct animation
identifiers are registered as triggerable animation actions. If a direct
`idle` alias is referenced by `scripts.animate`, it is used as the default idle
state. A direct `death` alias is mapped to AzureLib's hold-on-last-frame death
state. A direct `walk` alias referenced by `scripts.animate` is connected to
AzureLib's ordinary entity-movement predicate only when the source expression
contains a recognized movement query such as `query.modified_move_speed`,
`query.is_moving`, `query.ground_speed`, `query.walk_distance`, `query.speed`, or
those same queries with the Bedrock `q.*` shorthand. This mapping is intentionally
restricted to conventional aliases; it does not claim to reproduce arbitrary
Bedrock script conditions.

## Explicit limitations

The original `scripts.animate` expressions and render-controller references are
preserved in the manifest but are not evaluated as Bedrock runtime code.
Arbitrary Molang conditions, animation-controller state machines, render
controller selection, texture/geometry variants, and sound/particle timeline
semantics are not yet converted. References that point to a controller or a
missing animation definition are recorded as unresolved instead of being
misrepresented as animation files.

The JSON conversion stage is a structural pass-through for AzureLib's supported
Bedrock/Gecko-style animation schema. AzureLib's parser supports common rotation,
position and scale channels, Bedrock `pre`/`post` keyframe forms, loop metadata,
and sound/particle/timeline keyframe blocks. However, it does not consume the
Bedrock bone `relative_to` coordinate-space field; six such bone-channel
annotations were found in this source pack, so those transforms are not guaranteed
to match Bedrock. The exporter retains the original fields instead of deleting or
guessing their meaning.

The converter does not rewrite unsupported channel semantics, execute arbitrary
Molang expressions, or guarantee visual parity for every imported entity.
Client boot/world-load tests verify loader startup and resource packaging; visual
animation validation still requires entity scenes and inspection in a running
Minecraft client.

## Validation

Both loader self-tests verify that each manifest model, texture and referenced
animation resource is present in the packaged JAR. The Python tests verify
animation indexing, direct alias resolution, the explicit unresolved-controller
path, and scripts.animate-gated idle/walk detection.

