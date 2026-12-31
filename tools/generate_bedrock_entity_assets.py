#!/usr/bin/env python3
"""Export original Bedrock entity geometry and default PNG textures for AzureLib."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import shutil
import struct
import sys
import zlib
import tempfile
from pathlib import Path
from typing import Any

sys.path.insert(0, str(Path(__file__).resolve().parent))
import import_bedrock_pack  # noqa: E402
import import_repository_sources  # noqa: E402

SOURCE = "Core Craft v1.2.10 Behavior Pack / Resource Pack"
ROOT = import_repository_sources.ROOT


def resource_slug(value: str) -> str:
    slug = re.sub(r"[^a-zA-Z0-9_/-]+", "_", value.replace(".", "_").replace(":", "_"))
    slug = re.sub(r"/+", "/", slug).strip("/_").lower().replace("/", "_")
    return f"{(slug or 'unnamed')[:72]}_{hashlib.sha1(value.encode()).hexdigest()[:8]}"


def select_variant(mapping: Any) -> tuple[str | None, Any]:
    if not isinstance(mapping, dict) or not mapping:
        return None, None
    key = "default" if "default" in mapping else sorted(mapping, key=str)[0]
    return str(key), mapping[key]


def resource_reference(value: Any) -> str | None:
    if isinstance(value, str):
        return value.replace("\\", "/")
    if isinstance(value, dict):
        for key in ("default", "texture", "path"):
            if isinstance(value.get(key), str):
                return value[key].replace("\\", "/")
    return None


def variant_entries(mapping: Any) -> dict[str, Any]:
    """Return a deterministic key/value view of Bedrock variant maps."""
    if isinstance(mapping, dict):
        return {str(key): mapping[key] for key in sorted(mapping, key=str)}
    if mapping is None:
        return {}
    return {"default": mapping}


def resolve_geometry_variants(
    mapping: Any,
    geometry_index: dict[str, tuple[dict[str, Any], str]],
) -> tuple[dict[str, dict[str, str]], list[dict[str, str]]]:
    """Resolve every declared geometry variant without guessing missing models."""
    resolved: dict[str, dict[str, str]] = {}
    missing: list[dict[str, str]] = []
    for key, raw_value in variant_entries(mapping).items():
        reference = resource_reference(raw_value)
        if reference is None:
            missing.append({"variant": key, "reference": "", "reason": "no direct geometry identifier"})
        elif reference not in geometry_index:
            missing.append({"variant": key, "reference": reference, "reason": "model JSON not found"})
        else:
            resolved[key] = {"reference": reference, "slug": resource_slug(reference)}
    return resolved, missing


def resolve_texture_variants(
    mapping: Any,
    resource_root: Path,
) -> tuple[dict[str, dict[str, Any]], list[dict[str, str]]]:
    """Resolve every declared PNG texture variant and validate its image header."""
    resolved: dict[str, dict[str, Any]] = {}
    missing: list[dict[str, str]] = []
    for key, raw_value in variant_entries(mapping).items():
        reference = resource_reference(raw_value)
        texture_file = find_texture(resource_root, reference)
        dimensions = (
            png_dimensions(texture_file)
            if texture_file is not None and texture_file.suffix.lower() == ".png"
            else None
        )
        if dimensions is None or texture_file is None:
            missing.append({
                "variant": key,
                "reference": reference or "",
                "reason": "valid PNG texture with IHDR dimensions not found",
            })
            continue
        resolved[key] = {
            "reference": reference or "",
            "slug": resource_slug(reference or texture_file.stem),
            "source": texture_file,
        }
    return resolved, missing


def write_json(path: Path, data: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, sort_keys=True, ensure_ascii=False) + "\n", encoding="utf-8")


def find_texture(resource_root: Path, reference: str | None) -> Path | None:
    if not reference:
        return None
    normalized = reference.replace("\\", "/").lstrip("/")
    if ".." in Path(normalized).parts:
        return None
    candidates = [resource_root / normalized]
    if not Path(normalized).suffix:
        candidates.extend(resource_root / (normalized + ext) for ext in (".png", ".tga"))
    return next((path for path in candidates if path.is_file()), None)


def png_dimensions(path: Path) -> tuple[int, int] | None:
    """Return IHDR dimensions only for files with a valid PNG signature/IHDR."""
    try:
        with path.open("rb") as stream:
            header = stream.read(24)
    except OSError:
        return None
    if len(header) != 24 or header[:8] != b"\x89PNG\r\n\x1a\n" or header[12:16] != b"IHDR":
        return None
    width = int.from_bytes(header[16:20], "big")
    height = int.from_bytes(header[20:24], "big")
    return (width, height) if width > 0 and height > 0 else None


def write_transparent_png(path: Path, width: int = 64, height: int = 32) -> None:
    """Write a valid transparent RGBA PNG for vanilla armor layers replaced by geo overlays."""
    def chunk(kind: bytes, data: bytes) -> bytes:
        return (
            len(data).to_bytes(4, "big") + kind + data
            + (zlib.crc32(kind + data) & 0xFFFFFFFF).to_bytes(4, "big")
        )

    path.parent.mkdir(parents=True, exist_ok=True)
    pixels = b"".join(b"\x00" + b"\x00\x00\x00\x00" * width for _ in range(height))
    png = (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(pixels))
        + chunk(b"IEND", b"")
    )
    path.write_bytes(png)


def build_geometry_index(resource_root: Path) -> dict[str, tuple[dict[str, Any], str]]:
    index: dict[str, tuple[dict[str, Any], str]] = {}
    models = resource_root / "models"
    if not models.is_dir():
        return index
    for path in sorted(models.rglob("*.json")):
        try:
            data = import_bedrock_pack.read_json(path)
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
            description = geometry.get("description", {})
            identifier = description.get("identifier") if isinstance(description, dict) else None
            if isinstance(identifier, str):
                index.setdefault(identifier, (geometry, str(data.get("format_version", "1.12.0"))))
    return index


def animation_reference(value: Any) -> str | None:
    """Read a direct Bedrock animation identifier without evaluating Molang/controller references."""
    if isinstance(value, str):
        reference = value.strip()
        if reference.lstrip("!").startswith(("query.", "q.", "variable.", "v.", "math.", "temp.", "context.")):
            return None
        if any(operator in reference for operator in (" ", ">", "<", "==", "!=", "&&", "||")):
            return None
        return reference
    if isinstance(value, dict):
        for key in ("default", "animation", "value"):
            if isinstance(value.get(key), str):
                return animation_reference(value[key])
    return None


def build_animation_index(resource_root: Path) -> dict[str, Path]:
    """Map Bedrock animation identifiers to their original JSON files."""
    animation_root = resource_root / "animations"
    index: dict[str, Path] = {}
    if not animation_root.is_dir():
        return index
    for path in sorted(animation_root.rglob("*.json")):
        try:
            data = import_bedrock_pack.read_json(path)
        except Exception:
            continue
        definitions = data.get("animations", {})
        if not isinstance(definitions, dict):
            continue
        for identifier in definitions:
            if isinstance(identifier, str):
                # Keep the first deterministic source if a malformed pack duplicates an identifier.
                index.setdefault(identifier, path)
    return index


def build_animation_controller_index(resource_root: Path) -> dict[str, Path]:
    """Map Bedrock animation-controller identifiers to their original JSON files."""
    controller_root = resource_root / "animation_controllers"
    index: dict[str, Path] = {}
    if not controller_root.is_dir():
        return index
    for path in sorted(controller_root.rglob("*.json")):
        try:
            data = import_bedrock_pack.read_json(path)
        except Exception:
            continue
        definitions = data.get("animation_controllers", {})
        if not isinstance(definitions, dict):
            continue
        for identifier in definitions:
            if isinstance(identifier, str):
                # Keep the first deterministic source if a malformed pack duplicates an identifier.
                index.setdefault(identifier, path)
    return index


def resolve_animation_controller_references(
    references: Any,
    controller_index: dict[str, Path],
) -> tuple[dict[str, str], list[Path], list[dict[str, str]]]:
    """Resolve controller identifiers only; never evaluate transition Molang expressions."""
    if not isinstance(references, dict):
        references = {}
    aliases: dict[str, str] = {}
    source_files: set[Path] = set()
    missing: list[dict[str, str]] = []
    for alias, raw_value in sorted(references.items(), key=lambda item: str(item[0])):
        target = animation_reference(raw_value)
        if target is None or not target.startswith("controller.animation."):
            continue
        if not isinstance(alias, str):
            missing.append({
                "alias": str(alias),
                "reference": target,
                "reason": "animation controller alias is not a string",
            })
            continue
        source = controller_index.get(target)
        if source is None:
            missing.append({
                "alias": alias,
                "reference": target,
                "reason": "animation controller definition not found",
            })
            continue
        aliases[alias] = target
        source_files.add(source)
    return aliases, sorted(source_files), missing


def export_animation_controller_files(
    output: Path,
    resource_root: Path,
    source_files: set[Path],
) -> dict[Path, str]:
    """Normalize and export each referenced Bedrock controller file exactly once."""
    controller_root = resource_root / "animation_controllers"
    exported: dict[Path, str] = {}
    for source_file in sorted(source_files):
        relative = source_file.relative_to(controller_root)
        resource_path = resource_slug(relative.as_posix()) + ".json"
        destination = (
            output / "assets" / "corecraft" / "animation_controllers"
            / "bedrock" / resource_path
        )
        # Preserve all states and transition/Molang expressions as data only.
        write_json(destination, import_bedrock_pack.read_json(source_file))
        exported[source_file] = "corecraft:animation_controllers/bedrock/" + resource_path
    return exported


def script_animation_conditions(script_animate: Any) -> dict[str, str | None]:
    """Extract script aliases and their source expressions without evaluating Molang."""
    conditions: dict[str, str | None] = {}
    entries = script_animate if isinstance(script_animate, list) else [script_animate]
    for entry in entries:
        if isinstance(entry, str):
            conditions[entry] = None
        elif isinstance(entry, dict):
            for key, expression in entry.items():
                conditions[str(key)] = expression if isinstance(expression, str) else None
    return conditions


def normalize_animation_alias(alias: str) -> str:
    normalized = alias.lower().replace("-", "_")
    if normalized.startswith("animation."):
        normalized = normalized[len("animation."):]
    return normalized


def resolve_animation_references(
    references: Any,
    animation_index: dict[str, Path],
    script_animate: Any = None,
) -> tuple[dict[str, str], list[Path], list[dict[str, str]], dict[str, str]]:
    """Resolve direct animation aliases; controller/Molang expressions remain explicit diagnostics."""
    if not isinstance(references, dict):
        references = {}
    aliases: dict[str, str] = {}
    source_files: set[Path] = set()
    missing: list[dict[str, str]] = []
    for alias, raw_value in sorted(references.items(), key=lambda item: str(item[0])):
        target = animation_reference(raw_value)
        if not isinstance(alias, str) or target is None:
            missing.append({"alias": str(alias), "reference": str(raw_value), "reason": "not a direct animation identifier"})
            continue
        source = animation_index.get(target)
        if source is None:
            reason = "controller reference or missing animation definition"
            missing.append({"alias": alias, "reference": target, "reason": reason})
            continue
        aliases[alias] = target
        source_files.add(source)

    scripted_conditions = {
        normalize_animation_alias(alias): expression
        for alias, expression in script_animation_conditions(script_animate).items()
    }

    def conventional_state(suffix: str) -> str | None:
        candidates = []
        for alias, target in aliases.items():
            normalized = normalize_animation_alias(alias)
            if normalized not in scripted_conditions:
                continue
            if normalized != suffix and not normalized.endswith("." + suffix) and not normalized.endswith("_" + suffix):
                continue
            expression = scripted_conditions[normalized]
            if suffix == "walk":
                # AzureLib's walk state uses entity movement, so only auto-map a Bedrock
                # script that explicitly tests a common movement query.
                lowered = (expression or "").lower()
                movement_queries = (
                    "query.modified_move_speed",
                    "query.is_moving",
                    "query.ground_speed",
                    "query.walk_distance",
                    "query.speed",
                    "q.modified_move_speed",
                    "q.is_moving",
                    "q.ground_speed",
                    "q.walk_distance",
                    "q.speed",
                )
                if not any(query in lowered for query in movement_queries):
                    continue
            candidates.append((alias, target))
        return sorted(candidates, key=lambda pair: pair[0])[0][1] if candidates else None

    automatic_states = {}
    idle = conventional_state("idle")
    walk = conventional_state("walk")
    death = conventional_state("death")
    if idle is not None:
        automatic_states["idle"] = idle
    if walk is not None:
        automatic_states["walk"] = walk
    if death is not None:
        automatic_states["death"] = death
    return aliases, sorted(source_files), missing, automatic_states


def export_wearable_assets(
    catalog: dict[str, Any],
    resource_root: Path,
    geometry_index: dict[str, tuple[dict[str, Any], str]],
    output: Path,
) -> dict[str, Any]:
    """Export source-derived wearable geometry and PNG textures as runtime resources."""
    attachable_index: dict[str, tuple[dict[str, Any], Path]] = {}
    duplicate_attachables: dict[str, list[str]] = {}
    attachables_root = resource_root / "attachables"
    if attachables_root.is_dir():
        for path in sorted(attachables_root.rglob("*.json")):
            try:
                data = import_bedrock_pack.read_json(path)
            except Exception:
                continue
            attachable = data.get("minecraft:attachable") if isinstance(data, dict) else None
            description = attachable.get("description") if isinstance(attachable, dict) else None
            if not isinstance(description, dict):
                continue
            identifier = description.get("identifier")
            if not isinstance(identifier, str):
                continue
            if identifier in attachable_index:
                duplicate_attachables.setdefault(identifier, []).append(
                    path.relative_to(resource_root).as_posix()
                )
                continue
            attachable_index[identifier] = (description, path)

    exported_geometries: set[str] = set()
    exported_textures: set[str] = set()
    records: list[dict[str, Any]] = []
    missing_attachables: list[str] = []
    missing_geometry: list[dict[str, str]] = []
    missing_textures: list[dict[str, str]] = []

    wearable_items = [
        item for item in catalog.get("items", [])
        if isinstance(item, dict)
        and isinstance(item.get("wearable_slot"), str)
        and item.get("wearable_slot") in import_bedrock_pack.WEARABLE_SLOTS
    ]

    for item in sorted(wearable_items, key=lambda entry: entry.get("id", "")):
        identifier = item.get("bedrock_identifier", "")
        matched = attachable_index.get(identifier)
        record: dict[str, Any] = {
            "id": item["id"],
            "bedrock_identifier": identifier,
            "slot": item["wearable_slot"],
            "protection": item.get("wearable_protection", 0),
            "durability": item.get("durability", 0),
            "max_stack_size": item.get("max_stack_size", 1 if item["wearable_slot"].startswith("slot.armor.") else 64),
            "dispensable": item.get("wearable_dispensable", False),
            "hides_player_location": item.get("wearable_hides_player_location", False),
            "attachable_file": None,
            "geometry_variants": {},
            "texture_variants": {},
            "missing_geometry_variants": [],
            "missing_texture_variants": [],
            "render_model_variant": None,
            "render_texture_variant": None,
            "runtime_model_supported": False,
            "render_controllers": [],
            "render_controller_refs": [],
            "scripts": {},
            "materials": {},
            "render_overlay_model_variant": None,
            "runtime_armor_supported": False,
            "runtime_armor_overlay_supported": False,
            "required_armor_bones": [],
            "missing_armor_bones": [],
            "vanilla_armor_texture": None,
        }
        if matched is None:
            missing_attachables.append(identifier)
            records.append(record)
            continue

        description, attachable_file = matched
        record["attachable_file"] = attachable_file.relative_to(resource_root).as_posix()
        record["render_controllers"] = description.get("render_controllers", [])
        record["render_controller_refs"] = sorted(set(
            value for value in import_repository_sources._string_values(description.get("render_controllers", []))
            if value.startswith("controller.")
        ))
        record["scripts"] = description.get("scripts", {})
        record["materials"] = description.get("materials", {})
        geometry_variants, missing_geometry_variants = resolve_geometry_variants(
            description.get("geometry"), geometry_index
        )
        texture_variants, missing_texture_variants = resolve_texture_variants(
            description.get("textures"), resource_root
        )

        for key, variant in sorted(geometry_variants.items()):
            reference = variant["reference"]
            slug = variant["slug"]
            geometry, format_version = geometry_index[reference]
            resource_path = f"assets/corecraft/geo/wearable/{slug}.geo.json"
            if reference not in exported_geometries:
                write_json(output / resource_path, {
                    "format_version": format_version,
                    "minecraft:geometry": [geometry],
                })
                exported_geometries.add(reference)
            bone_names = sorted({
                bone.get("name") for bone in geometry.get("bones", [])
                if isinstance(bone, dict) and isinstance(bone.get("name"), str)
            })
            record["geometry_variants"][key] = {
                "reference": reference,
                "resource": f"corecraft:geo/wearable/{slug}.geo.json",
                "bone_names": bone_names,
            }

        for key, variant in sorted(texture_variants.items()):
            reference = variant["reference"]
            slug = variant["slug"]
            relative_path = f"assets/corecraft/textures/wearable/{slug}.png"
            if slug not in exported_textures:
                destination = output / relative_path
                destination.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(variant["source"], destination)
                exported_textures.add(slug)
            record["texture_variants"][key] = {
                "reference": reference,
                "resource": f"corecraft:textures/wearable/{slug}.png",
            }

        # Bedrock backpack attachables use the armor variant for worn geometry and
        # texture; their default variant is the inventory icon and is not wearable.
        preferred_variant = "armor" if item["wearable_slot"] == "slot.weapon.offhand" else "default"
        if preferred_variant in record["geometry_variants"]:
            record["render_model_variant"] = preferred_variant
        elif "default" in record["geometry_variants"]:
            record["render_model_variant"] = "default"
        if preferred_variant in record["texture_variants"]:
            record["render_texture_variant"] = preferred_variant
        elif "default" in record["texture_variants"]:
            record["render_texture_variant"] = "default"

        record["runtime_model_supported"] = (
            record["render_model_variant"] is not None
            and record["render_texture_variant"] is not None
        )

        if item["wearable_slot"] == "slot.armor.head":
            required_bones = ["head"]
        elif item["wearable_slot"] == "slot.armor.chest":
            required_bones = ["body"]
        elif item["wearable_slot"] == "slot.armor.legs":
            required_bones = ["leftLeg", "rightLeg"]
        elif item["wearable_slot"] == "slot.armor.feet":
            required_bones = ["leftLeg", "rightLeg"]
        elif item["wearable_slot"] == "slot.weapon.offhand":
            required_bones = ["body"]
        else:
            required_bones = []
        record["required_armor_bones"] = required_bones
        selected_geometry = record["geometry_variants"].get(record["render_model_variant"], {})
        selected_bones = set(selected_geometry.get("bone_names", []))
        record["missing_armor_bones"] = [bone for bone in required_bones if bone not in selected_bones]
        selected_geometry_data = geometry_index.get(selected_geometry.get("reference"), ({}, ""))[0]
        parent_map = {
            bone.get("name"): bone.get("parent")
            for bone in selected_geometry_data.get("bones", [])
            if isinstance(bone, dict) and isinstance(bone.get("name"), str)
        }
        parent_bones: set[str] = set()
        for bone_name in required_bones:
            parent = parent_map.get(bone_name)
            while isinstance(parent, str) and parent not in parent_bones:
                parent_bones.add(parent)
                parent = parent_map.get(parent)
        record["parent_bones"] = sorted(parent_bones)
        record["runtime_armor_supported"] = (
            item["wearable_slot"].startswith("slot.armor.")
            and record["runtime_model_supported"]
            and bool(required_bones)
            and not record["missing_armor_bones"]
        )
        record["runtime_backpack_supported"] = (
            item["wearable_slot"] == "slot.weapon.offhand"
            and record["runtime_model_supported"]
            and not record["missing_armor_bones"]
        )

        if (
            item["wearable_slot"] == "slot.armor.head"
            and "controller.render.cc.armor.detail" in record["render_controller_refs"]
            and "detail" in record["geometry_variants"]
            and "detail" in record["texture_variants"]
        ):
            detail_bones = set(record["geometry_variants"]["detail"].get("bone_names", []))
            record["render_overlay_model_variant"] = "detail"
            record["render_overlay_texture_variant"] = "detail"
            record["runtime_armor_overlay_supported"] = {"head", "antlers"}.issubset(detail_bones)
            detail_geometry = geometry_index[record["geometry_variants"]["detail"]["reference"]][0]
            parent_map = {
                bone.get("name"): bone.get("parent")
                for bone in detail_geometry.get("bones", [])
                if isinstance(bone, dict) and isinstance(bone.get("name"), str)
            }
            overlay_parents: set[str] = set()
            for bone_name in ("head", "antlers"):
                parent = parent_map.get(bone_name)
                while isinstance(parent, str) and parent not in overlay_parents:
                    overlay_parents.add(parent)
                    parent = parent_map.get(parent)
            record["overlay_parent_bones"] = sorted(overlay_parents)

        # Vanilla humanoid armor uses a 64x32 atlas. Custom geo armor gets a
        # transparent vanilla layer; detail-only items keep their 64x32 base atlas.
        if item["wearable_slot"].startswith("slot.armor."):
            selected_texture = texture_variants.get(record["render_texture_variant"])
            material_name = item["id"]
            layer_paths = [
                output / f"assets/corecraft/textures/models/armor/{material_name}_layer_{layer}.png"
                for layer in (1, 2)
            ]
            source_atlas = (
                selected_texture is not None
                and png_dimensions(selected_texture["source"]) == (64, 32)
            )
            if record["runtime_armor_supported"]:
                for layer_path in layer_paths:
                    write_transparent_png(layer_path)
                record["vanilla_armor_texture_source"] = "transparent"
            elif (record["runtime_armor_overlay_supported"] or not record["runtime_model_supported"]) and source_atlas:
                for layer_path in layer_paths:
                    layer_path.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copyfile(selected_texture["source"], layer_path)
                record["vanilla_armor_texture_source"] = "bedrock"
            else:
                for layer_path in layer_paths:
                    write_transparent_png(layer_path)
                record["vanilla_armor_texture_source"] = "transparent"
            record["vanilla_armor_texture"] = f"corecraft:{material_name}"


        record["missing_geometry_variants"] = missing_geometry_variants
        record["missing_texture_variants"] = missing_texture_variants
        missing_geometry.extend(
            {"item": item["id"], **entry} for entry in missing_geometry_variants
        )
        missing_textures.extend(
            {"item": item["id"], **entry} for entry in missing_texture_variants
        )
        records.append(record)

    manifest = {
        "schema_version": 1,
        "source": SOURCE,
        "items": records,
        "missing_attachables": sorted(missing_attachables),
        "duplicate_attachables": {
            identifier: sorted(paths)
            for identifier, paths in sorted(duplicate_attachables.items())
        },
    }
    write_json(output / "assets/corecraft/bedrock/wearable-renderers.json", manifest)
    return {
        "wearable_items": len(wearable_items),
        "matched_attachables": len(wearable_items) - len(missing_attachables),
        "exported_geometry_files": len(exported_geometries),
        "exported_texture_files": len(exported_textures),
        "runtime_model_entries": sum(bool(item["runtime_model_supported"]) for item in records),
        "runtime_armor_entries": sum(bool(item["runtime_armor_supported"]) for item in records),
        "runtime_armor_overlay_entries": sum(bool(item["runtime_armor_overlay_supported"]) for item in records),
        "runtime_backpack_entries": sum(bool(item["runtime_backpack_supported"]) for item in records),
        "vanilla_armor_texture_entries": sum(bool(item["vanilla_armor_texture"]) for item in records),
        "missing_attachables": missing_attachables,
        "missing_geometry_variants": missing_geometry,
        "missing_texture_variants": missing_textures,
        "duplicate_attachables": duplicate_attachables,
        "manifest_resource": "assets/corecraft/bedrock/wearable-renderers.json",
    }



BETTER_COMBAT_WEAPON_ARCHETYPES = {"sweep", "lunge", "heavy"}
BETTER_COMBAT_WEAPON_PATH_MARKERS = (
    "spear", "javelin", "battle_axe", "hammer", "stormbreaker",
    "fire_sword", "ice_sword", "staff", "scythe", "greatsword",
)
BETTER_COMBAT_PRESETS = {
    "sword", "axe", "dagger", "spear", "hammer", "heavy_axe",
    "battlestaff", "scythe", "claymore", "mace", "sickle",
}


def classify_better_combat_weapon(item: dict[str, Any]) -> str | None:
    """Mirror WeaponRules.isWeapon and map the source item to a Better Combat preset."""
    item_id = str(item.get("id", "")).lower().split(":", 1)[-1]
    archetype = str(item.get("weapon", "") or "").lower()
    if not item_id:
        return None
    is_weapon = (
        archetype in BETTER_COMBAT_WEAPON_ARCHETYPES
        or any(marker in item_id for marker in BETTER_COMBAT_WEAPON_PATH_MARKERS)
    )
    if not is_weapon:
        return None

    if "spear" in item_id or "javelin" in item_id:
        return "spear"
    if "battle_axe" in item_id or "stormbreaker" in item_id:
        return "heavy_axe"
    if "hammer" in item_id:
        return "hammer"
    if "fire_sword" in item_id or "ice_sword" in item_id:
        return "sword"
    if "staff" in item_id:
        return "battlestaff"
    if "scythe" in item_id:
        return "scythe"
    if "greatsword" in item_id:
        return "claymore"
    if "dagger" in item_id or "knife" in item_id:
        return "dagger"
    if "sickle" in item_id:
        return "sickle"
    if "mace" in item_id or "club" in item_id:
        return "mace"
    if "axe" in item_id:
        return "axe"
    return "sword"


def export_better_combat_weapon_attributes(
    catalog: dict[str, Any],
    output: Path,
) -> dict[str, Any]:
    """Generate optional Better Combat data-driven weapon profiles for Core Craft weapons."""
    records: list[dict[str, str]] = []
    parent_counts: dict[str, int] = {}
    seen: set[str] = set()
    for item in sorted(catalog.get("items", []), key=lambda entry: str(entry.get("id", ""))):
        if not isinstance(item, dict):
            continue
        item_id = str(item.get("id", "")).lower().split(":", 1)[-1]
        parent = classify_better_combat_weapon(item)
        if parent is None:
            continue
        if not re.fullmatch(r"[a-z0-9_./-]+", item_id) or ".." in item_id.split("/"):
            raise ValueError(f"Unsafe Better Combat item identifier: {item_id!r}")
        if item_id in seen:
            raise ValueError(f"Duplicate Better Combat weapon identifier: {item_id}")
        if parent not in BETTER_COMBAT_PRESETS:
            raise ValueError(f"Unknown Better Combat preset: {parent}")
        seen.add(item_id)

        relative = f"data/corecraft/weapon_attributes/{item_id}.json"
        write_json(output / relative, {"parent": f"bettercombat:{parent}"})
        parent_counts[parent] = parent_counts.get(parent, 0) + 1
        records.append({
            "id": item_id,
            "bedrock_identifier": str(item.get("bedrock_identifier", "")),
            "source_weapon_archetype": str(item.get("weapon", "") or ""),
            "parent": f"bettercombat:{parent}",
            "resource": f"corecraft:weapon_attributes/{item_id}",
        })

    manifest = {
        "schema_version": 1,
        "source": SOURCE,
        "integration": "bettercombat",
        "optional_dependency": True,
        "items": records,
        "parent_counts": dict(sorted(parent_counts.items())),
    }
    write_json(output / "assets/corecraft/bedrock/bettercombat-weapons.json", manifest)
    return {
        "weapon_items": len(records),
        "parent_counts": dict(sorted(parent_counts.items())),
        "manifest_resource": "assets/corecraft/bedrock/bettercombat-weapons.json",
        "resource_directory": "data/corecraft/weapon_attributes/",
    }


def export_assets(output: Path, report_path: Path | None = None) -> dict[str, Any]:
    output.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="corecraft-entity-assets-") as temp:
        tmp = Path(temp)
        combined = tmp / "core-craft_v1.2.10.zip"
        import_repository_sources.join_parts(import_repository_sources.source_parts(), combined)
        imported = tmp / "imported"
        coverage = import_bedrock_pack.run_import([combined], [], imported, install=False)
        generated = imported / "generated" / "bedrock-import"
        resource_root = generated / "bedrock" / "resource_packs" / "0"
        catalog = json.loads((imported / "data" / "identifiers.json").read_text(encoding="utf-8"))
        geometry_index = build_geometry_index(resource_root)
        animation_index = build_animation_index(resource_root)
        animation_controller_index = build_animation_controller_index(resource_root)

        candidates = []
        referenced_geometry: set[str] = set()
        missing_client: list[str] = []
        missing_geometry: list[dict[str, str]] = []
        missing_texture: list[dict[str, str]] = []
        invalid_client: list[dict[str, str]] = []

        missing_geometry_variants: list[dict[str, str]] = []
        missing_texture_variants: list[dict[str, str]] = []

        for entry in catalog.get("entities", []):
            java_id = entry.get("java_id", "")
            entity_id = java_id.split(":", 1)[-1]
            client_rel = entry.get("client_entity_file")
            if not client_rel:
                missing_client.append(entity_id)
                continue
            client_path = generated / client_rel
            try:
                client = import_bedrock_pack.read_json(client_path)
                description = client.get("minecraft:client_entity", {}).get("description", {})
                if not isinstance(description, dict):
                    raise ValueError("missing client entity description")
            except Exception as exc:
                invalid_client.append({"entity": entity_id, "reason": str(exc)})
                continue

            geometry_key, geometry_value = select_variant(description.get("geometry"))
            texture_key, texture_value = select_variant(description.get("textures"))
            geometry_id = resource_reference(geometry_value)
            texture_ref = resource_reference(texture_value)
            resolved_geometry_variants, missing_geometry_for_entity = resolve_geometry_variants(
                description.get("geometry"), geometry_index
            )
            resolved_texture_variants, missing_texture_for_entity = resolve_texture_variants(
                description.get("textures"), resource_root
            )
            referenced_geometry.update(
                variant["reference"] for variant in resolved_geometry_variants.values()
            )
            missing_geometry_variants.extend(
                {"entity": entity_id, **item} for item in missing_geometry_for_entity
            )
            missing_texture_variants.extend(
                {"entity": entity_id, **item} for item in missing_texture_for_entity
            )
            model = geometry_index.get(geometry_id) if geometry_id else None
            texture_file = find_texture(resource_root, texture_ref)
            if model is None:
                missing_geometry.append({"entity": entity_id, "reference": geometry_id or "", "reason": "model JSON not found"})
            texture_dimensions = png_dimensions(texture_file) if texture_file is not None and texture_file.suffix.lower() == ".png" else None
            if texture_dimensions is None:
                missing_texture.append({
                    "entity": entity_id,
                    "reference": texture_ref or "",
                    "reason": "valid PNG texture with IHDR dimensions not found",
                })
            if model is None or texture_dimensions is None or texture_file is None:
                continue

            model_slug = resource_slug(geometry_id)
            texture_slug = resource_slug(texture_ref or texture_file.stem)
            script_animate = description.get("scripts", {}).get("animate", []) if isinstance(description.get("scripts", {}), dict) else []
            animation_aliases, animation_source_files, missing_animation_references, automatic_states = (
                resolve_animation_references(description.get("animations", {}), animation_index, script_animate)
            )
            # Bedrock boat animations use "general" and "row" aliases rather than
            # conventional idle/walk names. AzureLib's entity states can provide
            # a useful movement-driven approximation for the source rowing cycle.
            if entity_id.endswith("_boat"):
                if "animation.cc.boat.general" in animation_aliases.values():
                    automatic_states.setdefault("idle", "animation.cc.boat.general")
                if "animation.cc.boat.row" in animation_aliases.values():
                    automatic_states.setdefault("walk", "animation.cc.boat.row")
            animation_controller_aliases, animation_controller_source_files, missing_animation_controller_references = (
                resolve_animation_controller_references(description.get("animations", {}), animation_controller_index)
            )
            resolved_controller_aliases = set(animation_controller_aliases)
            missing_animation_references = [
                item for item in missing_animation_references
                if item.get("alias") not in resolved_controller_aliases
                and not str(item.get("reference", "")).startswith("controller.animation.")
            ]
            candidates.append({
                "id": entity_id,
                "geometry_id": geometry_id,
                "geometry_key": geometry_key,
                "texture_reference": texture_ref,
                "texture_key": texture_key,
                "model_slug": model_slug,
                "texture_slug": texture_slug,
                "source_client_entity": client_rel,
                "geometry_variants": description.get("geometry", {}),
                "texture_variants": description.get("textures", {}),
                "resolved_geometry_variants": resolved_geometry_variants,
                "resolved_texture_variants": resolved_texture_variants,
                "missing_geometry_variants": missing_geometry_for_entity,
                "missing_texture_variants": missing_texture_for_entity,
                "animation_references": description.get("animations", {}),
                "animation_aliases": animation_aliases,
                "animation_source_files": animation_source_files,
                "animation_controller_aliases": animation_controller_aliases,
                "animation_controller_source_files": animation_controller_source_files,
                "missing_animation_controller_references": missing_animation_controller_references,
                "missing_animation_references": missing_animation_references,
                "automatic_states": automatic_states,
                "script_animate": script_animate,
                "render_controllers": description.get("render_controllers", []),
                "texture_source": texture_file,
            })

        exported_models = set()
        for geometry_id in sorted(referenced_geometry):
            if geometry_id not in geometry_index:
                continue
            geometry, format_version = geometry_index[geometry_id]
            slug = resource_slug(geometry_id)
            write_json(output / "assets/corecraft/geo/bedrock" / f"{slug}.geo.json", {
                "format_version": format_version,
                "minecraft:geometry": [geometry],
            })
            exported_models.add(geometry_id)

        entities: dict[str, dict[str, Any]] = {}
        copied_textures: set[str] = set()
        texture_files = 0
        exported_animation_resources: dict[Path, str] = {}
        animation_root = resource_root / "animations"
        for candidate in candidates:
            for source_file in candidate["animation_source_files"]:
                if source_file in exported_animation_resources:
                    continue
                relative = source_file.relative_to(animation_root)
                # Minecraft resource paths must be lower-case and use a restricted character set.
                # A stable hash keeps similarly named source files distinct after normalization.
                animation_resource_path = resource_slug(relative.as_posix()) + ".json"
                destination = output / "assets" / "corecraft" / "animations" / "bedrock" / animation_resource_path
                destination.parent.mkdir(parents=True, exist_ok=True)
                # Normalize comments/trailing commas accepted by the Bedrock importer into strict JSON
                # that the Minecraft/AzureLib resource loader can parse reliably.
                write_json(destination, import_bedrock_pack.read_json(source_file))
                exported_animation_resources[source_file] = (
                    "corecraft:animations/bedrock/" + animation_resource_path
                )
        animation_controller_source_files = {
            source_file
            for candidate in candidates
            for source_file in candidate["animation_controller_source_files"]
        }
        exported_animation_controller_resources = export_animation_controller_files(
            output,
            resource_root,
            animation_controller_source_files,
        )
        animation_controller_root = resource_root / "animation_controllers"
        for candidate in candidates:
            geometry_variant_resources: dict[str, str] = {}
            for key, variant in candidate["resolved_geometry_variants"].items():
                geometry_variant_resources[key] = (
                    f"corecraft:geo/bedrock/{variant['slug']}.geo.json"
                )

            texture_variant_resources: dict[str, str] = {}
            for key, variant in candidate["resolved_texture_variants"].items():
                texture_slug = variant["slug"]
                relative_texture = f"assets/corecraft/textures/entity/bedrock/{texture_slug}.png"
                if texture_slug not in copied_textures:
                    destination = output / relative_texture
                    destination.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copyfile(variant["source"], destination)
                    copied_textures.add(texture_slug)
                    texture_files += 1
                texture_variant_resources[key] = (
                    f"corecraft:textures/entity/bedrock/{texture_slug}.png"
                )

            entities[candidate["id"]] = {
                "model": geometry_variant_resources.get(
                    candidate["geometry_key"],
                    f"corecraft:geo/bedrock/{candidate['model_slug']}.geo.json",
                ),
                "texture": texture_variant_resources.get(
                    candidate["texture_key"],
                    f"corecraft:textures/entity/bedrock/{candidate['texture_slug']}.png",
                ),
                "geometry_variant_resources": geometry_variant_resources,
                "texture_variant_resources": texture_variant_resources,
                "missing_geometry_variants": candidate["missing_geometry_variants"],
                "missing_texture_variants": candidate["missing_texture_variants"],
                "geometry_id": candidate["geometry_id"],
                "texture_reference": candidate["texture_reference"],
                "geometry_variants": candidate["geometry_variants"],
                "texture_variants": candidate["texture_variants"],
                "animation_references": candidate["animation_references"],
                "animation_aliases": candidate["animation_aliases"],
                "animation_files": [
                    exported_animation_resources[source_file]
                    for source_file in candidate["animation_source_files"]
                ],
                "animation_source_files": [
                    source_file.relative_to(animation_root).as_posix()
                    for source_file in candidate["animation_source_files"]
                ],
                "animation_controller_aliases": candidate["animation_controller_aliases"],
                "animation_controller_files": [
                    exported_animation_controller_resources[source_file]
                    for source_file in candidate["animation_controller_source_files"]
                ],
                "animation_controller_source_files": [
                    source_file.relative_to(animation_controller_root).as_posix()
                    for source_file in candidate["animation_controller_source_files"]
                ],
                "missing_animation_controller_references": candidate["missing_animation_controller_references"],
                "automatic_states": candidate["automatic_states"],
                "script_animate": candidate["script_animate"],
                "missing_animation_references": candidate["missing_animation_references"],
                "render_controllers": candidate["render_controllers"],
                "source_client_entity": candidate["source_client_entity"],
            }

        write_json(output / "assets/corecraft/bedrock/entity-renderers.json", {
            "schema_version": 2,
            "source": SOURCE,
            "entities": dict(sorted(entities.items())),
        })
        wearable_report = export_wearable_assets(catalog, resource_root, geometry_index, output)
        better_combat_report = export_better_combat_weapon_attributes(catalog, output)

        bones = cubes = 0
        for geometry_id in exported_models:
            geometry, _ = geometry_index[geometry_id]
            for bone in geometry.get("bones", []) or []:
                if isinstance(bone, dict):
                    bones += 1
                    cubes += sum(1 for cube in bone.get("cubes", []) or [] if isinstance(cube, dict))

        report = {
            "source": SOURCE,
            "source_behavior_entities": len(catalog.get("entities", [])),
            "source_client_definitions": coverage.get("entities", {}).get("client_definitions", 0),
            "referenced_geometry_identifiers": len(referenced_geometry),
            "exported_geometry_files": len(exported_models),
            "geometry_variant_resources": sum(len(item["resolved_geometry_variants"]) for item in candidates),
            "texture_variant_resources": sum(len(item["resolved_texture_variants"]) for item in candidates),
            "missing_geometry_variants": missing_geometry_variants,
            "missing_texture_variants": missing_texture_variants,
            "geometry_bones": bones,
            "geometry_cubes": cubes,
            "entities_with_default_model_and_png_texture": len(entities),
            "exported_unique_png_textures": texture_files,
            "animation_identifiers_indexed": len(animation_index),
            "animation_files_exported": len(exported_animation_resources),
            "animation_controller_identifiers_indexed": len(animation_controller_index),
            "animation_controller_files_exported": len(exported_animation_controller_resources),
            "entity_animation_aliases_resolved": sum(len(item["animation_aliases"]) for item in candidates),
            "entity_animation_references_unresolved": sum(len(item["missing_animation_references"]) for item in candidates),
            "entity_animation_controller_aliases_resolved": sum(len(item["animation_controller_aliases"]) for item in candidates),
            "entity_animation_controller_references_unresolved": sum(len(item["missing_animation_controller_references"]) for item in candidates),
            "entities_with_automatic_idle": sum("idle" in item["automatic_states"] for item in candidates),
            "entities_with_automatic_walk": sum("walk" in item["automatic_states"] for item in candidates),
            "entities_with_automatic_death": sum("death" in item["automatic_states"] for item in candidates),
            "exported_texture_dimension_range": {
                "min_width": min(png_dimensions(item["texture_source"])[0] for item in candidates),
                "max_width": max(png_dimensions(item["texture_source"])[0] for item in candidates),
                "min_height": min(png_dimensions(item["texture_source"])[1] for item in candidates),
                "max_height": max(png_dimensions(item["texture_source"])[1] for item in candidates),
            } if candidates else {},
            "missing_client_definitions": sorted(missing_client),
            "missing_geometry": missing_geometry,
            "missing_default_png_texture": missing_texture,
            "invalid_client_definitions": invalid_client,
            "manifest_resource": "assets/corecraft/bedrock/entity-renderers.json",
            "wearables": wearable_report,
            "better_combat": better_combat_report,
        }
        if report_path:
            write_json(report_path, report)
        if not entities or not exported_models or not texture_files:
            raise RuntimeError("No usable Bedrock model/texture mappings were exported")
        return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--report", type=Path)
    args = parser.parse_args()
    report = export_assets(args.out.resolve(), args.report.resolve() if args.report else None)
    print(json.dumps({k: v for k, v in report.items() if k not in {
        "missing_client_definitions", "missing_geometry", "missing_default_png_texture", "invalid_client_definitions",
        "missing_geometry_variants", "missing_texture_variants"
    }} | {
        "missing_client_definitions": len(report["missing_client_definitions"]),
        "missing_geometry_entries": len(report["missing_geometry"]),
        "missing_texture_entries": len(report["missing_default_png_texture"]),
        "missing_geometry_variant_entries": len(report["missing_geometry_variants"]),
        "missing_texture_variant_entries": len(report["missing_texture_variants"]),
    }, indent=2, sort_keys=True))
    return 0


if __name__ == "__main__":
    sys.exit(main())
