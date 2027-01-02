#!/usr/bin/env python3
"""Reconstruct uploaded source-pack parts and run the real Bedrock importer.

This is a CI audit harness. It does not modify tracked mod resources: importer output is
created in a temporary directory, while compact source-derived reports are written to
the requested artifact directory.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
import tempfile
import zipfile
from collections import Counter, defaultdict
from pathlib import Path
from typing import Any

from import_bedrock_pack import ImportError_, read_json, run_import

ROOT = Path(__file__).resolve().parents[1]
PART_GLOB = "core-craft_v1.2.10.zip 2.*"
AMBIENCE_NAME = "core-craft-ambience_v1.0.2.mcaddon"
MAX_ARCHIVE_BYTES = 2 * 1024 * 1024 * 1024


def source_parts() -> list[Path]:
    parts = list(ROOT.glob(PART_GLOB))
    def number(path: Path) -> int:
        match = re.search(r"\.(\d+)$", path.name)
        if not match:
            raise ImportError_(f"unrecognized source part name: {path.name}")
        return int(match.group(1))
    parts.sort(key=number)
    numbers = [number(p) for p in parts]
    if not parts:
        raise ImportError_(f"no source pack parts found (expected {PART_GLOB!r})")
    if numbers != list(range(1, len(numbers) + 1)):
        raise ImportError_(f"source pack parts are incomplete or duplicated: {numbers}")
    return parts


def join_parts(parts: list[Path], destination: Path) -> dict[str, Any]:
    digest = hashlib.sha256()
    total_bytes = 0
    with destination.open("wb") as output:
        for part in parts:
            part_hash = hashlib.sha256()
            size = 0
            with part.open("rb") as source:
                while chunk := source.read(1024 * 1024):
                    output.write(chunk)
                    digest.update(chunk)
                    part_hash.update(chunk)
                    size += len(chunk)
            total_bytes += size
            print(f"source part: {part.name} ({size:,} bytes, sha256 {part_hash.hexdigest()})")
    return {
        "parts": [{"name": p.name, "size_bytes": p.stat().st_size} for p in parts],
        "combined_size_bytes": total_bytes,
        "combined_sha256": digest.hexdigest(),
    }


def inspect_zip(path: Path) -> dict[str, Any]:
    try:
        with zipfile.ZipFile(path) as archive:
            infos = archive.infolist()
            uncompressed = sum(info.file_size for info in infos)
            if len(infos) > 200_000:
                raise ImportError_(f"{path.name}: too many ZIP entries ({len(infos)})")
            if uncompressed > MAX_ARCHIVE_BYTES:
                raise ImportError_(f"{path.name}: uncompressed size exceeds {MAX_ARCHIVE_BYTES:,} bytes")
            corrupt = archive.testzip()
            if corrupt:
                raise ImportError_(f"{path.name}: CRC failure in {corrupt}")
            manifests = []
            nested_archives = []
            extensions = Counter()
            top_level_entries = set()
            for info in infos:
                entry_name = info.filename.replace("\\", "/")
                if entry_name:
                    top_level_entries.add(entry_name.split("/", 1)[0])
                suffix = Path(entry_name).suffix.lower() or "<none>"
                extensions[suffix] += 1
                entry = info.filename.replace("\\", "/")
                if Path(entry).name.lower() == "manifest.json":
                    try:
                        manifest = json.loads(archive.read(info).decode("utf-8-sig"))
                        modules = manifest.get("modules", []) if isinstance(manifest, dict) else []
                        kinds = sorted({m.get("type") for m in modules if isinstance(m, dict) and m.get("type")})
                        manifests.append({
                            "path": entry,
                            "name": manifest.get("header", {}).get("name"),
                            "uuid": manifest.get("header", {}).get("uuid"),
                            "module_types": kinds,
                        })
                    except Exception as exc:
                        manifests.append({"path": entry, "error": str(exc)})
                if Path(entry).suffix.lower() in {".mcpack", ".mcaddon", ".zip"}:
                    nested_archives.append(entry)
            return {
                "file": path.name,
                "zip_valid": True,
                "entry_count": len(infos),
                "uncompressed_size_bytes": uncompressed,
                "top_level_entries": sorted(top_level_entries)[:500],
                "entry_extensions": dict(extensions.most_common()),
                "sample_entries": [
                    {"name": info.filename, "size_bytes": info.file_size}
                    for info in infos[:500]
                ],
                "manifest_count": len(manifests),
                "manifests": manifests,
                "nested_archives": nested_archives[:500],
            }
    except zipfile.BadZipFile as exc:
        with path.open("rb") as f:
            signature = f.read(24).hex(" ")
        raise ImportError_(f"{path.name}: joined parts are not a readable ZIP ({exc}); first bytes: {signature}") from exc


def compact(value: Any, limit: int = 600) -> Any:
    try:
        encoded = json.dumps(value, ensure_ascii=False, sort_keys=True)
    except TypeError:
        return str(value)[:limit]
    if len(encoded) <= limit:
        return value
    return {"truncated": True, "preview": encoded[:limit]}


def geometry_catalog(source_root: Path) -> dict[str, Any]:
    catalog: dict[str, Any] = {}
    resource_root = source_root / "bedrock" / "resource_packs"
    if not resource_root.is_dir():
        return catalog
    # Bedrock geometry files are conventionally named *.geo.json, but some
    # packs (including the uploaded Core Craft pack) use plain *.json names.
    for path in sorted(resource_root.rglob("*.json")):
        if "models" not in path.relative_to(resource_root).parts:
            continue
        try:
            data = read_json(path)
        except Exception:
            continue
        geometries = data.get("minecraft:geometry", [])
        if isinstance(geometries, dict):
            geometries = [geometries]
        if not isinstance(geometries, list):
            continue
        for geometry in geometries:
            if not isinstance(geometry, dict):
                continue
            description = geometry.get("description", {}) or {}
            identifier = description.get("identifier")
            if not isinstance(identifier, str):
                continue
            bones = []
            for bone in geometry.get("bones", []) or []:
                if not isinstance(bone, dict):
                    continue
                cubes = []
                for cube in bone.get("cubes", []) or []:
                    if not isinstance(cube, dict):
                        continue
                    cubes.append({
                        key: cube[key] for key in ("origin", "size", "pivot", "rotation", "uv", "inflate", "mirror") if key in cube
                    })
                bones.append({
                    "name": bone.get("name"),
                    "parent": bone.get("parent"),
                    "pivot": bone.get("pivot"),
                    "rotation": bone.get("rotation"),
                    "bind_pose_rotation": bone.get("bind_pose_rotation"),
                    "cube_count": len(cubes),
                    "cubes": cubes,
                })
            catalog[identifier] = {
                "file": path.relative_to(source_root).as_posix(),
                "texture_width": description.get("texture_width"),
                "texture_height": description.get("texture_height"),
                "visible_bounds_width": description.get("visible_bounds_width"),
                "visible_bounds_height": description.get("visible_bounds_height"),
                "visible_bounds_offset": description.get("visible_bounds_offset"),
                "bones": bones,
            }
    return catalog


def json_asset_index(source_root: Path, folder_name: str) -> dict[str, Any]:
    result: dict[str, Any] = {}
    root = source_root / "bedrock" / "resource_packs"
    if not root.is_dir():
        return result
    for path in sorted(root.rglob("*.json")):
        if folder_name not in path.parts:
            continue
        try:
            data = read_json(path)
        except Exception:
            continue
        if folder_name == "animations":
            entries = data.get("animations", {})
        elif folder_name == "render_controllers":
            entries = data.get("render_controllers", {})
        elif folder_name == "animation_controllers":
            entries = data.get("animation_controllers", {})
        else:
            entries = {}
        names = sorted(entries) if isinstance(entries, dict) else []
        result[path.relative_to(source_root).as_posix()] = names
    return result


def spawn_rule_index(source_root: Path) -> dict[str, list[str]]:
    result: dict[str, list[str]] = defaultdict(list)
    root = source_root / "bedrock" / "behavior_packs"
    if not root.is_dir():
        return result
    for path in sorted(root.rglob("spawn_rules/**/*.json")) + sorted(root.glob("spawn_rules/*.json")):
        try:
            data = read_json(path)
            desc = data.get("minecraft:spawn_rules", {}).get("description", {})
            identifier = desc.get("identifier")
            if isinstance(identifier, str):
                result[identifier].append(path.relative_to(source_root).as_posix())
        except Exception:
            continue
    return dict(result)


EVENT_ACTION_KEYS = {
    "add", "remove", "trigger", "sequence", "randomize", "set_property", "set_variant",
    "queue_command", "run_command", "play_sound", "play_particle", "play_effect",
    "set_potion", "set_movement", "set_equipment", "set_name", "set_target",
    "set_block", "replace_block", "spawn_entity", "shoot", "die", "transform_to_item",
}


def count_event_actions(value: Any, counts: Counter[str]) -> None:
    """Count Bedrock event action nodes without interpreting their expressions."""
    if isinstance(value, dict):
        for key, child in value.items():
            if key in EVENT_ACTION_KEYS:
                counts[key] += 1
            count_event_actions(child, counts)
    elif isinstance(value, list):
        for child in value:
            count_event_actions(child, counts)


def behavior_payloads(body: Any) -> dict[str, Any]:
    """Return exact behavior components, component groups and event definitions."""
    if not isinstance(body, dict):
        body = {}
    components = body.get("components", {})
    groups = body.get("component_groups", {})
    events = body.get("events", {})
    description = body.get("description", {})
    components = components if isinstance(components, dict) else {}
    groups = groups if isinstance(groups, dict) else {}
    events = events if isinstance(events, dict) else {}
    description = description if isinstance(description, dict) else {}
    properties = description.get("properties", {})
    properties = properties if isinstance(properties, dict) else {}

    group_keys: dict[str, list[str]] = {}
    group_payloads: dict[str, dict[str, Any]] = {}
    for group_name, group in groups.items():
        if not isinstance(group, dict):
            continue
        # Bedrock's native schema maps component identifiers directly to their
        # payloads. Accept a wrapped form too for hand-authored fixtures/tools,
        # but never discard the native direct-map representation.
        wrapped = group.get("components")
        group_components = wrapped if isinstance(wrapped, dict) and len(group) == 1 else group
        group_keys[str(group_name)] = sorted(
            key for key in group_components if isinstance(key, str)
        )
        # Preserve the entire original component map, including namespaced addon
        # components, rather than only the subset used by Java adapters.
        group_payloads[str(group_name)] = group_components

    action_counts: Counter[str] = Counter()
    count_event_actions(events, action_counts)
    return {
        "root_components": components,
        "entity_property_definitions": properties,
        "component_group_keys": group_keys,
        "component_group_components": group_payloads,
        "events": events,
        "event_action_counts": dict(action_counts.most_common()),
    }


AI_GOAL_AUDIT_COMPONENTS = {
    "minecraft:home",
    "minecraft:dweller",
    "minecraft:behavior.move_indoors",
    "minecraft:behavior.move_outdoors",
    "minecraft:behavior.move_towards_dwelling_restriction",
    "minecraft:behavior.move_towards_home_restriction",
    "minecraft:behavior.restrict_open_door",
}


def collect_ai_goal_definitions(
    root_components: Any,
    component_group_data: Any,
) -> list[dict[str, Any]]:
    """Capture exact source payloads for navigation goals under active development."""
    definitions: list[dict[str, Any]] = []
    scopes = [("root", root_components)]
    if isinstance(component_group_data, dict):
        scopes.extend(
            (f"component_group:{group_name}", components)
            for group_name, components in component_group_data.items()
        )
    for scope, components in scopes:
        if not isinstance(components, dict):
            continue
        for component, options in components.items():
            if component in AI_GOAL_AUDIT_COMPONENTS:
                definitions.append({
                    "component": component,
                    "scope": scope,
                    "options": options,
                })
    return definitions



def build_entity_index(import_root: Path, coverage: dict[str, Any]) -> dict[str, Any]:
    generated = import_root / "generated" / "bedrock-import"
    catalog_file = import_root / "data" / "identifiers.json"
    catalog = json.loads(catalog_file.read_text(encoding="utf-8"))
    geometry = geometry_catalog(generated)
    animation_files = json_asset_index(generated, "animations")
    render_controller_files = json_asset_index(generated, "render_controllers")
    animation_controller_files = json_asset_index(generated, "animation_controllers")
    spawn_rules = spawn_rule_index(generated)
    component_frequency: Counter[str] = Counter()
    root_component_frequency: Counter[str] = Counter()
    group_component_frequency: Counter[str] = Counter()
    event_action_frequency: Counter[str] = Counter()
    ai_goal_frequency: Counter[str] = Counter()
    ai_goal_entity_frequency: Counter[str] = Counter()
    entities_with_component_groups = 0
    entities_with_events = 0
    entities = []
    for entry in catalog.get("entities", []):
        behavior_rel = entry.get("behavior_file")
        behavior_path = generated / behavior_rel if behavior_rel else None
        behavior = {}
        if behavior_path and behavior_path.is_file():
            try:
                behavior = read_json(behavior_path)
            except Exception:
                behavior = {}
        body = behavior.get("minecraft:entity", {}) if isinstance(behavior, dict) else {}
        description = body.get("description", {}) if isinstance(body, dict) else {}
        payloads = behavior_payloads(body)
        components = payloads["root_components"]
        group_components = payloads["component_group_keys"]
        group_payloads = payloads["component_group_components"]
        events = payloads["events"]
        all_component_keys = set(components)
        group_component_keys = set()
        for group_keys in group_components.values():
            all_component_keys.update(group_keys)
            group_component_keys.update(group_keys)
        component_frequency.update(all_component_keys)
        root_component_frequency.update(components.keys())
        group_component_frequency.update(group_component_keys)
        event_action_frequency.update(payloads["event_action_counts"])
        ai_goal_definitions = collect_ai_goal_definitions(components, group_payloads)
        ai_goal_frequency.update(item["component"] for item in ai_goal_definitions)
        ai_goal_entity_frequency.update({item["component"] for item in ai_goal_definitions})
        entities_with_component_groups += bool(group_payloads)
        entities_with_events += bool(events)
        important = {}
        prefixes = (
            "minecraft:behavior.", "minecraft:navigation.", "minecraft:movement",
            "minecraft:health", "minecraft:attack", "minecraft:rideable",
            "minecraft:shooter", "minecraft:projectile", "minecraft:collision_box",
            "minecraft:physics", "minecraft:variant", "minecraft:type_family",
            "minecraft:equipment", "minecraft:interact", "minecraft:trade_table",
            "minecraft:inventory", "minecraft:scale", "minecraft:loot",
        )
        for key, value in components.items():
            if key.startswith(prefixes):
                important[key] = compact(value)
        client_rel = entry.get("client_entity_file")
        client_path = generated / client_rel if client_rel else None
        client = {}
        if client_path and client_path.is_file():
            try:
                client = read_json(client_path)
            except Exception:
                client = {}
        client_description = client.get("minecraft:client_entity", {}).get("description", {}) if isinstance(client, dict) else {}
        client_description = client_description if isinstance(client_description, dict) else {}
        geometry_refs = client_description.get("geometry", {})
        geometry_ids = sorted(set(geometry_refs.values())) if isinstance(geometry_refs, dict) else []
        matched_geometry = {gid: geometry[gid] for gid in geometry_ids if isinstance(gid, str) and gid in geometry}
        client_summary = {
            key: client_description[key]
            for key in ("materials", "textures", "geometry", "animations", "render_controllers", "scripts", "particle_effects", "spawn_egg")
            if key in client_description
        }
        entities.append({
            "bedrock_identifier": entry.get("bedrock_identifier"),
            "java_id": entry.get("java_id"),
            "behavior_file": behavior_rel,
            "is_spawnable": description.get("is_spawnable"),
            "is_summonable": description.get("is_summonable"),
            "is_experimental": description.get("is_experimental"),
            "type_family": components.get("minecraft:type_family"),
            "root_component_keys": sorted(components),
            "ai_and_physics_components": important,
            # Full parsed source payloads let later conversion preserve group transitions
            # and event action values instead of approximating from component names.
            "root_component_data": components,
            "entity_property_definitions": payloads["entity_property_definitions"],
            "component_groups": group_components,
            "component_group_data": group_payloads,
            "event_names": sorted(events),
            "event_data": events,
            "event_action_counts": payloads["event_action_counts"],
            "ai_goal_definitions": ai_goal_definitions,
            "spawn_rule_files": spawn_rules.get(entry.get("bedrock_identifier"), []),
            "client_entity_file": client_rel,
            "client_description": compact(client_summary, 4000),
            "geometry": matched_geometry,
            "unresolved_geometry_ids": [gid for gid in geometry_ids if isinstance(gid, str) and gid not in geometry],
        })
    return {
        "schema_version": 2,
        "source_entity_count": len(entities),
        "entities_with_behavior": sum(bool(e["behavior_file"]) for e in entities),
        "entities_with_client_definition": sum(bool(e["client_entity_file"]) for e in entities),
        "entities_with_geometry": sum(bool(e["geometry"]) for e in entities),
        "entities_with_spawn_rules": sum(bool(e["spawn_rule_files"]) for e in entities),
        "geometry_file_count": len(geometry),
        "animation_file_count": len(animation_files),
        "render_controller_file_count": len(render_controller_files),
        "animation_controller_file_count": len(animation_controller_files),
        "component_frequency": dict(component_frequency.most_common()),
        "root_component_frequency": dict(root_component_frequency.most_common()),
        "component_group_frequency": dict(group_component_frequency.most_common()),
        "event_action_frequency": dict(event_action_frequency.most_common()),
        "ai_goal_definition_frequency": dict(ai_goal_frequency.most_common()),
        "ai_goal_entity_frequency": dict(ai_goal_entity_frequency.most_common()),
        "entities_with_component_groups": entities_with_component_groups,
        "entities_with_events": entities_with_events,
        "animation_files": animation_files,
        "render_controller_files": render_controller_files,
        "animation_controller_files": animation_controller_files,
        "entities": entities,
        "import_coverage": coverage,
    }


def _string_values(value: Any) -> list[str]:
    """Collect string leaves from Bedrock texture/geometry maps."""
    found: list[str] = []
    if isinstance(value, str):
        found.append(value)
    elif isinstance(value, dict):
        for child in value.values():
            found.extend(_string_values(child))
    elif isinstance(value, list):
        for child in value:
            found.extend(_string_values(child))
    return found


def build_wearable_source_audit(import_root: Path, output_dir: Path, coverage: dict[str, Any]) -> dict[str, Any]:
    """Export original wearable definitions and their referenced RP attachable assets.

    This is an audit artifact only; it does not install or modify runtime resources.
    """
    generated = import_root / "generated" / "bedrock-import"
    identifiers_path = import_root / "data" / "identifiers.json"
    if not identifiers_path.is_file():
        return {"wearable_count": 0, "reason": "identifiers.json missing"}

    identifiers = read_json(identifiers_path)
    wearable_items = [
        entry for entry in identifiers.get("items", [])
        if isinstance(entry, dict) and isinstance(entry.get("wearable_slot"), str)
    ]
    if not wearable_items:
        return {"wearable_count": 0, "reason": "no valid wearable item entries"}

    by_identifier = {entry.get("bedrock_identifier"): entry for entry in wearable_items}
    asset_files: set[Path] = set()
    item_sources: dict[str, str | None] = {}
    for item in wearable_items:
        relative = item.get("wearable_source_file")
        source = generated / relative if isinstance(relative, str) else None
        if source is not None and source.is_file():
            asset_files.add(source)
            item_sources[item["bedrock_identifier"]] = relative
        else:
            item_sources[item["bedrock_identifier"]] = None

    attachable_matches: dict[str, list[dict[str, Any]]] = {
        identifier: [] for identifier in by_identifier
    }
    geometry_assets: set[Path] = set()
    texture_assets: set[Path] = set()
    unresolved_textures: set[str] = set()
    resource_root = generated / "bedrock" / "resource_packs"
    render_controller_index: dict[str, tuple[Path, Any]] = {}
    for rp_root in sorted(p for p in resource_root.glob("*") if p.is_dir()):
        controller_root = rp_root / "render_controllers"
        if not controller_root.is_dir():
            continue
        for controller_file in sorted(controller_root.rglob("*.json")):
            try:
                controller_document = read_json(controller_file)
            except Exception:
                continue
            definitions = controller_document.get("render_controllers", {})
            if not isinstance(definitions, dict):
                continue
            for controller_id, definition in definitions.items():
                if isinstance(controller_id, str):
                    render_controller_index[controller_id] = (controller_file, definition)

    unresolved_render_controllers: set[str] = set()
    render_controller_files: set[Path] = set()
    render_controller_matches: dict[str, dict[str, Any]] = {}

    for rp_root in sorted(p for p in resource_root.glob("*") if p.is_dir()):
        attachables_root = rp_root / "attachables"
        if not attachables_root.is_dir():
            continue
        model_files = sorted((rp_root / "models").rglob("*.json")) if (rp_root / "models").is_dir() else []
        for attachable_file in sorted(attachables_root.rglob("*.json")):
            try:
                attachable_data = read_json(attachable_file)
            except Exception:
                continue
            attachable = attachable_data.get("minecraft:attachable") if isinstance(attachable_data, dict) else None
            description = attachable.get("description") if isinstance(attachable, dict) else None
            if not isinstance(description, dict):
                continue
            identifier = description.get("identifier")
            if identifier not in by_identifier:
                continue

            texture_refs = sorted(set(_string_values(description.get("textures", {}))))
            geometry_refs = sorted(set(_string_values(description.get("geometry", {}))))
            controller_refs = sorted({
                value for value in _string_values(description.get("render_controllers", []))
                if value.startswith("controller.")
            })
            controller_data: dict[str, Any] = {}
            for controller_ref in controller_refs:
                match = render_controller_index.get(controller_ref)
                if match is None:
                    unresolved_render_controllers.add(f"{identifier}:{controller_ref}")
                    continue
                controller_file, definition = match
                render_controller_files.add(controller_file)
                asset_files.add(controller_file)
                controller_data[controller_ref] = {
                    "file": controller_file.relative_to(generated).as_posix(),
                    "definition": definition,
                }
                render_controller_matches[controller_ref] = controller_data[controller_ref]
            record = {
                "file": attachable_file.relative_to(generated).as_posix(),
                "identifier": identifier,
                "texture_refs": texture_refs,
                "geometry_refs": geometry_refs,
                "render_controller_refs": controller_refs,
                "render_controller_data": controller_data,
                "scripts": description.get("scripts", {}),
                "materials": description.get("materials", {}),
            }
            attachable_matches[identifier].append(record)
            asset_files.add(attachable_file)

            for texture_ref in texture_refs:
                normalized = texture_ref.replace("\\", "/").lstrip("/")
                candidates = [normalized]
                if not Path(normalized).suffix:
                    candidates.extend(normalized + ext for ext in (".png", ".tga"))
                matches = [
                    candidate for candidate in candidates
                    if (rp_root / candidate).is_file()
                    and (rp_root / candidate).suffix.lower() in {".png", ".tga"}
                ]
                if matches:
                    for match in matches:
                        texture = rp_root / match
                        texture_assets.add(texture)
                        asset_files.add(texture)
                else:
                    unresolved_textures.add(f"{identifier}:{texture_ref}")

            if geometry_refs:
                for model_file in model_files:
                    try:
                        model_data = read_json(model_file)
                    except Exception:
                        continue
                    geometries = model_data.get("minecraft:geometry", [])
                    if not isinstance(geometries, list):
                        continue
                    model_geometry_ids = {
                        geometry.get("description", {}).get("identifier")
                        for geometry in geometries
                        if isinstance(geometry, dict)
                        and isinstance(geometry.get("description"), dict)
                        and isinstance(geometry.get("description", {}).get("identifier"), str)
                    }
                    if model_geometry_ids.intersection(geometry_refs):
                        geometry_assets.add(model_file)
                        asset_files.add(model_file)

    index = {
        "wearable_count": len(wearable_items),
        "items": [
            {
                "id": item["id"],
                "bedrock_identifier": item["bedrock_identifier"],
                "slot": item["wearable_slot"],
                "protection": item.get("wearable_protection", 0),
                "source_file": item_sources[item["bedrock_identifier"]],
                "attachables": attachable_matches[item["bedrock_identifier"]],
            }
            for item in wearable_items
        ],
        "matched_attachable_count": sum(bool(v) for v in attachable_matches.values()),
        "attachable_file_count": sum(len(v) for v in attachable_matches.values()),
        "geometry_file_count": len(geometry_assets),
        "texture_file_count": len(texture_assets),
        "render_controller_file_count": len(render_controller_files),
        "render_controller_count": len(render_controller_matches),
        "render_controller_ids": sorted(render_controller_matches),
        "unresolved_texture_refs": sorted(unresolved_textures),
        "unresolved_render_controller_refs": sorted(unresolved_render_controllers),
        "asset_archive": "wearable-source-assets.zip",
    }
    (output_dir / "wearable-source-index.json").write_text(
        json.dumps(index, indent=2, sort_keys=True, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )

    archive_path = output_dir / "wearable-source-assets.zip"
    with zipfile.ZipFile(archive_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as archive:
        for source in sorted(asset_files):
            archive.write(source, arcname=source.relative_to(generated).as_posix())
    return {
        "wearable_count": len(wearable_items),
        "matched_attachable_count": index["matched_attachable_count"],
        "attachable_file_count": index["attachable_file_count"],
        "geometry_file_count": index["geometry_file_count"],
        "texture_file_count": index["texture_file_count"],
        "render_controller_file_count": index["render_controller_file_count"],
        "render_controller_count": index["render_controller_count"],
        "unresolved_render_controller_refs": index["unresolved_render_controller_refs"],
        "source_files_exported": len(item_sources) - sum(value is None for value in item_sources.values()),
        "asset_archive": archive_path.name,
        "index": "wearable-source-index.json",
    }


def run_one(name: str, source: Path, output_dir: Path) -> dict[str, Any]:
    archive = inspect_zip(source)
    # Persist archive structure before importing, so a failed source detection
    # still leaves actionable diagnostics in the CI artifact.
    (output_dir / f"archive-{name}-inventory.json").write_text(
        json.dumps(archive, indent=2, sort_keys=True, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    with tempfile.TemporaryDirectory(prefix=f"corecraft-{name}-import-") as temp:
        import_root = Path(temp) / "out"
        coverage = run_import([source], [], import_root, install=False)
        if name == "main":
            entity_index = build_entity_index(import_root, coverage)
            (output_dir / "entity-source-index.json").write_text(
                json.dumps(entity_index, indent=2, sort_keys=True, ensure_ascii=False) + "\n",
                encoding="utf-8",
            )
            wearable_assets = build_wearable_source_audit(import_root, output_dir, coverage)
        else:
            wearable_assets = None
        result = {"archive": archive, "coverage": coverage}
        if wearable_assets is not None:
            result["wearable_assets"] = wearable_assets
        (output_dir / f"coverage-{name}.json").write_text(
            json.dumps(result, indent=2, sort_keys=True, ensure_ascii=False) + "\n",
            encoding="utf-8",
        )
        return result


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=ROOT / "artifacts" / "corecraft-source-analysis")
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    parts = source_parts()
    with tempfile.TemporaryDirectory(prefix="corecraft-source-join-") as temp:
        combined = Path(temp) / "core-craft_v1.2.10.zip"
        part_report = join_parts(parts, combined)
        try:
            main_result = run_one("main", combined, args.out)
        except (ImportError_, zipfile.BadZipFile, OSError, ValueError, KeyError) as exc:
            raise ImportError_(f"main Core Craft source import failed: {exc}") from exc
        ambience_path = ROOT / AMBIENCE_NAME
        ambience_result = None
        if ambience_path.is_file():
            ambience_result = run_one("ambience", ambience_path, args.out)
    report = {
        "main_source": {**part_report, **main_result},
        "ambience_source": ambience_result,
        "entity_index": "entity-source-index.json",
    }
    (args.out / "source-import-report.json").write_text(
        json.dumps(report, indent=2, sort_keys=True, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    summary = {
        "main_zip_valid": main_result["archive"]["zip_valid"],
        "main_archive_entries": main_result["archive"]["entry_count"],
        "main_manifests": main_result["archive"]["manifest_count"],
        "main_coverage": main_result["coverage"],
    }
    if ambience_result:
        summary["ambience_zip_valid"] = ambience_result["archive"]["zip_valid"]
        summary["ambience_manifests"] = ambience_result["archive"]["manifest_count"]
        summary["ambience_coverage"] = ambience_result["coverage"]
    index_path = args.out / "entity-source-index.json"
    if index_path.exists():
        index = json.loads(index_path.read_text(encoding="utf-8"))
        summary["entity_source_summary"] = {
            key: index[key] for key in (
                "source_entity_count", "entities_with_behavior", "entities_with_client_definition",
                "entities_with_geometry", "entities_with_spawn_rules", "geometry_file_count",
                "animation_file_count", "render_controller_file_count", "animation_controller_file_count",
            )
        }
        summary["most_common_components"] = list(index["component_frequency"].items())[:25]
        summary["most_common_root_components"] = list(index["root_component_frequency"].items())[:25]
        summary["most_common_component_group_components"] = list(index["component_group_frequency"].items())[:25]
        summary["event_action_frequency"] = index["event_action_frequency"]
        summary["ai_goal_definition_frequency"] = index["ai_goal_definition_frequency"]
        summary["ai_goal_entity_frequency"] = index["ai_goal_entity_frequency"]
        summary["ai_goal_source_definitions"] = [
            {
                "bedrock_identifier": entity["bedrock_identifier"],
                **definition,
            }
            for entity in index["entities"]
            for definition in entity.get("ai_goal_definitions", [])
        ]
    print(json.dumps(summary, indent=2, sort_keys=True, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except ImportError_ as exc:
        print(f"source import error: {exc}", file=sys.stderr)
        sys.exit(2)
