#!/usr/bin/env python3
"""Bedrock BP/RP ingestion and Java asset generator for the Core Craft Java port.

Usage:
  python3 tools/import_bedrock_pack.py --bp <dir|zip|mcpack|mcaddon> [--rp <dir|zip|mcpack>] --out <repo-root>

Reads Bedrock behavior/resource packs (directories or archives), and writes:
  <out>/data/identifiers.json                                  normalized, schema-versioned, sorted
  <out>/generated/bedrock-import/assets/corecraft/...           blockstates, block/item models, lang, textures
  <out>/generated/bedrock-import/<loader>/data/corecraft/...    converted recipes + copied loot tables
  <out>/generated/bedrock-import/bedrock/...                    verbatim Bedrock recipes/loot tables
  <out>/generated/bedrock-import/coverage.json                  parity/coverage report (also printed)

Output is deterministic: identical inputs produce byte-identical outputs, and re-running is idempotent.
Only identifiers that exist in the source packs are emitted; nothing is invented.
"""
from __future__ import annotations

import argparse
import json
import re
import shutil
import sys
import tempfile
import zipfile
from pathlib import Path, PurePosixPath

SCHEMA_VERSION = 1
JAVA_NAMESPACE = "corecraft"
BEDROCK_NAMESPACE = "cc"
ARCHIVE_SUFFIXES = {".zip", ".mcpack", ".mcaddon"}
MAX_ARCHIVE_BYTES = 2 * 1024 * 1024 * 1024
MAX_ARCHIVE_ENTRIES = 200_000

RECIPE_KEYS = {
    "minecraft:recipe_shaped": "shaped",
    "minecraft:recipe_shapeless": "shapeless",
    "minecraft:recipe_furnace": "furnace",
    "minecraft:recipe_brewing_mix": "brewing",
    "minecraft:recipe_brewing_container": "brewing",
    "minecraft:recipe_smithing_transform": "smithing",
    "minecraft:recipe_smithing_trim": "smithing",
}


class ImportError_(Exception):
    pass


# --------------------------------------------------------------------------- IO helpers

def read_json(path: Path):
    """Parse JSON, tolerating a UTF-8 BOM and Bedrock-style // and /* */ comments."""
    text = path.read_text(encoding="utf-8-sig")
    try:
        return json.loads(text)
    except json.JSONDecodeError:
        return json.loads(strip_comments(text))


def strip_comments(text: str) -> str:
    out = []
    i, n = 0, len(text)
    in_str = False
    while i < n:
        c = text[i]
        if in_str:
            out.append(c)
            if c == "\\" and i + 1 < n:
                out.append(text[i + 1])
                i += 2
                continue
            if c == '"':
                in_str = False
            i += 1
            continue
        if c == '"':
            in_str = True
            out.append(c)
            i += 1
            continue
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            while i < n and text[i] != "\n":
                i += 1
            continue
        if c == "/" and i + 1 < n and text[i + 1] == "*":
            end = text.find("*/", i + 2)
            i = n if end < 0 else end + 2
            continue
        out.append(c)
        i += 1
    return "".join(out)


def write_if_changed(path: Path, data: bytes) -> bool:
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists() and path.read_bytes() == data:
        return False
    path.write_bytes(data)
    return True


def dump_json(obj) -> bytes:
    return (json.dumps(obj, indent=2, sort_keys=True, ensure_ascii=False) + "\n").encode("utf-8")


def safe_extract(archive: Path, dest: Path) -> None:
    with zipfile.ZipFile(archive) as zf:
        infos = zf.infolist()
        if len(infos) > MAX_ARCHIVE_ENTRIES:
            raise ImportError_(f"{archive}: too many entries ({len(infos)})")
        total = sum(i.file_size for i in infos)
        if total > MAX_ARCHIVE_BYTES:
            raise ImportError_(f"{archive}: uncompressed size {total} exceeds limit")
        for info in infos:
            name = info.filename.replace("\\", "/")
            parts = PurePosixPath(name).parts
            if name.startswith("/") or ".." in parts or (parts and ":" in parts[0]):
                raise ImportError_(f"{archive}: unsafe entry path {info.filename!r}")
        zf.extractall(dest)


def is_pack_root(p: Path) -> bool:
    return (p / "manifest.json").is_file() or any((p / d).is_dir() for d in ("blocks", "items", "entities", "textures"))


def pack_kind(p: Path) -> str:
    manifest = p / "manifest.json"
    if manifest.is_file():
        try:
            data = read_json(manifest)
            types = {m.get("type") for m in data.get("modules", []) if isinstance(m, dict)}
            if "resources" in types and "data" not in types:
                return "rp"
            if "data" in types:
                return "bp"
        except Exception:
            pass
    if (p / "textures").is_dir() and not any((p / d).is_dir() for d in ("blocks", "items", "entities", "recipes")):
        return "rp"
    return "bp"


def find_pack_roots(root: Path) -> list[Path]:
    roots = []
    if (root / "manifest.json").is_file():
        roots.append(root)
    for manifest in sorted(root.rglob("manifest.json")):
        if manifest.parent != root:
            roots.append(manifest.parent)
    if not roots and is_pack_root(root):
        roots.append(root)
    # Drop nested roots inside another root (e.g. subpacks) to avoid duplicates.
    result = []
    for r in roots:
        if not any(r != o and o in r.parents for o in roots):
            result.append(r)
    return result


class Materialized:
    """Resolves a directory or archive input into pack roots, cleaning temp dirs afterwards."""

    def __init__(self):
        self._tmp: list[tempfile.TemporaryDirectory] = []

    def resolve(self, src: Path) -> list[Path]:
        src = Path(src)
        if not src.exists():
            raise ImportError_(f"input not found: {src}")
        if src.is_dir():
            return find_pack_roots(src)
        if src.suffix.lower() not in ARCHIVE_SUFFIXES:
            raise ImportError_(f"unsupported input type: {src}")
        tmp = tempfile.TemporaryDirectory(prefix="corecraft-import-")
        self._tmp.append(tmp)
        dest = Path(tmp.name)
        safe_extract(src, dest)
        # .mcaddon files contain nested .mcpack archives.
        for nested in sorted(dest.rglob("*")):
            if nested.is_file() and nested.suffix.lower() in {".mcpack", ".zip"}:
                target = nested.with_name(nested.name + "__extracted")
                target.mkdir(exist_ok=True)
                safe_extract(nested, target)
        return find_pack_roots(dest)

    def close(self):
        for t in self._tmp:
            t.cleanup()
        self._tmp.clear()


# --------------------------------------------------------------------------- parsing

def iter_json_files(root: Path, folder: str):
    base = root / folder
    if not base.is_dir():
        return
    for f in sorted(base.rglob("*.json")):
        if f.is_file():
            yield f


def identifier_of(data, key: str):
    try:
        ident = data[key]["description"]["identifier"]
        return ident if isinstance(ident, str) and ":" in ident else None
    except (KeyError, TypeError):
        return None


def split_identifier(ident: str):
    ns, _, path = ident.partition(":")
    return ns, path


def java_id(ident: str) -> str:
    """Map a Bedrock identifier to a Java namespaced id. cc:* becomes corecraft:*."""
    ns, path = split_identifier(ident)
    if ns == BEDROCK_NAMESPACE:
        ns = JAVA_NAMESPACE
    return f"{ns}:{path}"


def is_custom(ident: str) -> bool:
    return split_identifier(ident)[0] != "minecraft"


def block_texture_key(data) -> str | None:
    try:
        comps = data["minecraft:block"].get("components", {})
    except AttributeError:
        return None
    mi = comps.get("minecraft:material_instances")
    if isinstance(mi, dict):
        for slot in ("*", "up", "side", "north", "all"):
            entry = mi.get(slot)
            if isinstance(entry, dict) and isinstance(entry.get("texture"), str):
                return entry["texture"]
            if isinstance(entry, str):
                return entry
        for entry in mi.values():
            if isinstance(entry, dict) and isinstance(entry.get("texture"), str):
                return entry["texture"]
    tex = comps.get("minecraft:block_texture", comps.get("minecraft:textures"))
    if isinstance(tex, str):
        return tex
    if isinstance(tex, dict):
        for v in tex.values():
            if isinstance(v, str):
                return v
    return None


def item_texture_key(data) -> str | None:
    try:
        comps = data["minecraft:item"].get("components", {})
    except AttributeError:
        return None
    icon = comps.get("minecraft:icon")
    if isinstance(icon, str):
        return icon
    if isinstance(icon, dict):
        tex = icon.get("texture", icon.get("textures"))
        if isinstance(tex, str):
            return tex
        if isinstance(tex, dict):
            d = tex.get("default")
            if isinstance(d, str):
                return d
    return None


def load_texture_atlas(rp: Path | None, filename: str) -> dict[str, str]:
    mapping: dict[str, str] = {}
    if rp is None:
        return mapping
    f = rp / "textures" / filename
    if not f.is_file():
        return mapping
    try:
        data = read_json(f).get("texture_data", {})
    except Exception:
        return mapping
    for key, entry in data.items():
        tex = entry.get("textures") if isinstance(entry, dict) else None
        if isinstance(tex, list) and tex:
            tex = tex[0]
        if isinstance(tex, dict):
            tex = tex.get("path")
        if isinstance(tex, str):
            mapping[key] = tex
    return mapping


LANG_PATTERNS = [
    (re.compile(r"^tile\.([^.:]+[:.][^.]+)\.name$"), "block"),
    (re.compile(r"^item\.([^.:]+[:.][^.]+)\.name$"), "item"),
    (re.compile(r"^entity\.([^.:]+[:.][^.]+)\.name$"), "entity"),
    (re.compile(r"^item\.spawn_egg\.entity\.([^.:]+[:.][^.]+)\.name$"), "spawn_egg"),
]


def parse_lang(path: Path) -> dict[str, str]:
    entries: dict[str, str] = {}
    if not path.is_file():
        return entries
    for raw in path.read_text(encoding="utf-8-sig").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or line.startswith("//"):
            continue
        if "\t#" in line:
            line = line.split("\t#", 1)[0]
        if "=" not in line:
            continue
        key, value = line.split("=", 1)
        entries[key.strip()] = value.strip()
    return entries


def convert_lang(entries: dict[str, str]) -> dict[str, str]:
    out: dict[str, str] = {}
    for key, value in entries.items():
        for pattern, kind in LANG_PATTERNS:
            m = pattern.match(key)
            if not m:
                continue
            ident = m.group(1)
            ns, _, path = ident.partition(":")
            if ns == "minecraft":
                break
            jns = JAVA_NAMESPACE if ns == BEDROCK_NAMESPACE else ns
            if kind == "spawn_egg":
                out[f"item.{jns}.{path}_spawn_egg"] = value
            else:
                out[f"{kind}.{jns}.{path}"] = value
            break
    return out


def ingredient_to_java(ing):
    if isinstance(ing, str):
        return {"item": java_id(ing)} if ing != "minecraft:air" else None
    if isinstance(ing, dict):
        if "item" in ing:
            item = ing["item"]
            if item == "minecraft:air":
                return None
            if "tag" in ing:
                return {"tag": ing["tag"]}
            return {"item": java_id(item)}
        if "tag" in ing:
            return {"tag": ing["tag"]}
    return None


def result_parts(res):
    if isinstance(res, list):
        res = res[0] if res else None
    if isinstance(res, str):
        return res, 1
    if isinstance(res, dict) and "item" in res:
        return res["item"], int(res.get("count", 1))
    return None, 1


def convert_recipe(kind: str, body: dict, target: str):
    """Return a Java recipe dict or None if it cannot be converted safely."""
    if kind == "shaped":
        pattern = body.get("pattern")
        key = body.get("key", {})
        if not isinstance(pattern, list) or not pattern or not isinstance(key, dict):
            return None
        jkey = {}
        for sym, ing in key.items():
            conv = ingredient_to_java(ing)
            if conv is not None:
                jkey[sym] = conv
        item, count = result_parts(body.get("result"))
        if item is None:
            return None
        result = {"id": java_id(item), "count": count} if target == "neoforge" else {"item": java_id(item), "count": count}
        return {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": pattern, "key": jkey, "result": result}
    if kind == "shapeless":
        ings = body.get("ingredients")
        if not isinstance(ings, list):
            return None
        jings = []
        for ing in ings:
            conv = ingredient_to_java(ing)
            if conv is None:
                continue
            count = ing.get("count", 1) if isinstance(ing, dict) else 1
            jings.extend([conv] * max(1, int(count)))
        item, count = result_parts(body.get("result"))
        if item is None or not jings:
            return None
        result = {"id": java_id(item), "count": count} if target == "neoforge" else {"item": java_id(item), "count": count}
        return {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": jings, "result": result}
    if kind == "furnace":
        ing = ingredient_to_java(body.get("input"))
        item, _ = result_parts(body.get("output"))
        if ing is None or item is None:
            return None
        result = java_id(item) if target == "neoforge" else {"item": java_id(item)}
        return {"type": "minecraft:smelting", "category": "misc", "ingredient": ing, "result": result, "experience": 0.1, "cookingtime": 200}
    return None


# --------------------------------------------------------------------------- main pipeline

def run_import(bp_src: Path, rp_src: Path | None, out: Path) -> dict:
    mat = Materialized()
    try:
        bp_roots_all = mat.resolve(bp_src)
        rp_roots_all = mat.resolve(rp_src) if rp_src else []
        bps = [p for p in bp_roots_all if pack_kind(p) == "bp"]
        rps = [p for p in bp_roots_all if pack_kind(p) == "rp"]
        for p in rp_roots_all:
            (rps if pack_kind(p) == "rp" else bps).append(p)
        if not bps and not rps:
            raise ImportError_("no behavior or resource pack found in the given inputs")
        return _import(bps, rps, Path(out))
    finally:
        mat.close()


def _import(bps: list[Path], rps: list[Path], out: Path) -> dict:
    warnings: list[str] = []
    blocks: dict[str, dict] = {}
    items: dict[str, dict] = {}
    entities: dict[str, dict] = {}
    recipes: dict[str, dict] = {}
    loot: dict[str, dict] = {}
    skipped_vanilla = {"blocks": 0, "items": 0, "entities": 0}

    for bp in bps:
        for f in iter_json_files(bp, "blocks"):
            try:
                data = read_json(f)
            except Exception as e:
                warnings.append(f"unreadable block file {f.relative_to(bp)}: {e}")
                continue
            ident = identifier_of(data, "minecraft:block")
            if not ident:
                continue
            if not is_custom(ident):
                skipped_vanilla["blocks"] += 1
                continue
            blocks.setdefault(ident, {"texture_key": block_texture_key(data), "source": f.relative_to(bp).as_posix()})
        for f in iter_json_files(bp, "items"):
            try:
                data = read_json(f)
            except Exception as e:
                warnings.append(f"unreadable item file {f.relative_to(bp)}: {e}")
                continue
            ident = identifier_of(data, "minecraft:item")
            if not ident:
                continue
            if not is_custom(ident):
                skipped_vanilla["items"] += 1
                continue
            items.setdefault(ident, {"texture_key": item_texture_key(data), "source": f.relative_to(bp).as_posix()})
        for f in iter_json_files(bp, "entities"):
            try:
                data = read_json(f)
            except Exception as e:
                warnings.append(f"unreadable entity file {f.relative_to(bp)}: {e}")
                continue
            ident = identifier_of(data, "minecraft:entity")
            if not ident:
                continue
            if not is_custom(ident):
                skipped_vanilla["entities"] += 1
                continue
            entities.setdefault(ident, {"source": f.relative_to(bp).as_posix()})
        for f in iter_json_files(bp, "recipes"):
            try:
                data = read_json(f)
            except Exception as e:
                warnings.append(f"unreadable recipe file {f.relative_to(bp)}: {e}")
                continue
            if not isinstance(data, dict):
                continue
            for key, kind in RECIPE_KEYS.items():
                if key in data and isinstance(data[key], dict):
                    ident = identifier_of(data, key) or f.relative_to(bp).as_posix()
                    recipes.setdefault(ident, {"kind": kind, "body": data[key], "raw": data, "rel": f.relative_to(bp / "recipes").as_posix()})
                    break
        base = bp / "loot_tables"
        if base.is_dir():
            for f in sorted(base.rglob("*.json")):
                rel = f.relative_to(base).as_posix()
                loot.setdefault(rel, {"path": f})

    terrain = {}
    item_atlas = {}
    for rp in rps:
        for k, v in load_texture_atlas(rp, "terrain_texture.json").items():
            terrain.setdefault(k, v)
        for k, v in load_texture_atlas(rp, "item_texture.json").items():
            item_atlas.setdefault(k, v)

    def find_texture(rel: str | None) -> Path | None:
        if not rel:
            return None
        for rp in rps:
            for ext in (".png", ".tga"):
                cand = rp / (rel + ext)
                if cand.is_file():
                    return cand
            cand = rp / rel
            if cand.is_file() and cand.suffix:
                return cand
        return None

    gen = out / "generated" / "bedrock-import"
    assets = gen / "assets" / JAVA_NAMESPACE
    written: list[Path] = []
    changed = 0

    def emit(path: Path, data: bytes):
        nonlocal changed
        if write_if_changed(path, data):
            changed += 1
        written.append(path)

    def emit_texture(src: Path, dest: Path) -> bool:
        if src.suffix.lower() != ".png":
            warnings.append(f"texture {src.name} is {src.suffix}; Java needs PNG, skipped")
            return False
        emit(dest, src.read_bytes())
        return True

    block_paths = {split_identifier(java_id(i))[1] for i in blocks}
    block_entries = []
    blocks_with_texture = 0
    for ident in sorted(blocks):
        _, path = split_identifier(ident)
        jid = java_id(ident)
        jns, jpath = split_identifier(jid)
        info = blocks[ident]
        key = info["texture_key"]
        rel = terrain.get(key, key if key and "/" in key else (f"textures/blocks/{key}" if key else None))
        src = find_texture(rel)
        entry = {"id": jpath, "bedrock_identifier": ident, "java_id": jid}
        if src is not None and emit_texture(src, assets / "textures" / "block" / f"{jpath}.png"):
            blocks_with_texture += 1
            entry["texture"] = f"{jns}:block/{jpath}"
        else:
            entry["texture"] = None
        tex_ref = entry["texture"] or f"{jns}:block/{jpath}"
        emit(assets / "blockstates" / f"{jpath}.json", dump_json({"variants": {"": {"model": f"{jns}:block/{jpath}"}}}))
        emit(assets / "models" / "block" / f"{jpath}.json", dump_json({"parent": "minecraft:block/cube_all", "textures": {"all": tex_ref}}))
        emit(assets / "models" / "item" / f"{jpath}.json", dump_json({"parent": f"{jns}:block/{jpath}"}))
        block_entries.append(entry)

    item_entries = []
    items_with_texture = 0
    for ident in sorted(items):
        _, path = split_identifier(ident)
        jid = java_id(ident)
        jns, jpath = split_identifier(jid)
        key = items[ident]["texture_key"]
        rel = item_atlas.get(key, key if key and "/" in key else (f"textures/items/{key}" if key else None))
        src = find_texture(rel)
        entry = {"id": jpath, "bedrock_identifier": ident, "java_id": jid}
        if src is not None and emit_texture(src, assets / "textures" / "item" / f"{jpath}.png"):
            items_with_texture += 1
            entry["texture"] = f"{jns}:item/{jpath}"
        else:
            entry["texture"] = None
        if jpath not in block_paths:
            tex_ref = entry["texture"] or f"{jns}:item/{jpath}"
            emit(assets / "models" / "item" / f"{jpath}.json", dump_json({"parent": "minecraft:item/generated", "textures": {"layer0": tex_ref}}))
        item_entries.append(entry)

    entity_entries = [{"id": split_identifier(java_id(i))[1], "bedrock_identifier": i, "java_id": java_id(i)} for i in sorted(entities)]

    # Lang: BP first, RP overrides.
    merged_lang: dict[str, str] = {}
    lang_sources = 0
    for pack in bps + rps:
        lang = parse_lang(pack / "texts" / "en_US.lang")
        if lang:
            lang_sources += 1
            merged_lang.update(lang)
    java_lang = convert_lang(merged_lang)
    if java_lang:
        emit(assets / "lang" / "en_us.json", dump_json(java_lang))

    # Recipes
    recipe_entries = []
    converted = 0
    unconverted = 0
    for ident in sorted(recipes):
        r = recipes[ident]
        _, path = split_identifier(ident) if ":" in ident else ("", ident)
        safe_path = re.sub(r"[^a-z0-9_./-]", "_", path.lower())
        emit(gen / "bedrock" / "recipes" / r["rel"], dump_json(r["raw"]))
        outs = {}
        for target, folder in (("forge", "recipes"), ("neoforge", "recipe")):
            conv = convert_recipe(r["kind"], r["body"], target)
            if conv is not None:
                emit(gen / f"{target}-{'1.20.1' if target == 'forge' else '1.21.1'}" / "data" / JAVA_NAMESPACE / folder / f"{safe_path}.json", dump_json(conv))
                outs[target] = True
        if outs:
            converted += 1
        else:
            unconverted += 1
        recipe_entries.append({"id": safe_path, "bedrock_identifier": ident, "kind": r["kind"], "converted": bool(outs)})

    loot_entries = []
    for rel in sorted(loot):
        src = loot[rel]["path"]
        data = src.read_bytes()
        emit(gen / "bedrock" / "loot_tables" / rel, data)
        emit(gen / "forge-1.20.1" / "data" / JAVA_NAMESPACE / "loot_tables" / rel, data)
        emit(gen / "neoforge-1.21.1" / "data" / JAVA_NAMESPACE / "loot_table" / rel, data)
        loot_entries.append(rel)

    # Copy remaining RP textures verbatim for later manual mapping (deterministic order).
    copied_textures = 0
    for rp in rps:
        base = rp / "textures"
        if base.is_dir():
            for f in sorted(base.rglob("*.png")):
                rel = f.relative_to(base).as_posix()
                emit(gen / "bedrock" / "textures" / rel, f.read_bytes())
                copied_textures += 1

    identifiers = {
        "schema_version": SCHEMA_VERSION,
        "namespace": JAVA_NAMESPACE,
        "bedrock_namespace": BEDROCK_NAMESPACE,
        "source": {"behavior_packs": len(bps), "resource_packs": len(rps)},
        "blocks": block_entries,
        "items": item_entries,
        "entities": entity_entries,
        "recipes": recipe_entries,
        "loot_tables": loot_entries,
    }
    emit(out / "data" / "identifiers.json", dump_json(identifiers))
    emit(gen / "data" / "identifiers.json", dump_json(identifiers))

    coverage = {
        "schema_version": SCHEMA_VERSION,
        "behavior_packs": len(bps),
        "resource_packs": len(rps),
        "blocks": {"found": len(block_entries), "with_texture": blocks_with_texture, "models_generated": len(block_entries)},
        "items": {"found": len(item_entries), "with_texture": items_with_texture},
        "entities": {"found": len(entity_entries)},
        "recipes": {"found": len(recipe_entries), "converted": converted, "unconverted": unconverted},
        "loot_tables": {"found": len(loot_entries)},
        "lang": {"files": lang_sources, "java_entries": len(java_lang)},
        "textures_copied": copied_textures,
        "skipped_vanilla_overrides": skipped_vanilla,
        "warnings": sorted(warnings),
    }
    emit(gen / "coverage.json", dump_json(coverage))
    coverage["_files_written"] = len(written)
    coverage["_files_changed"] = changed
    return coverage


def print_summary(c: dict) -> None:
    print("Core Craft Bedrock import summary")
    print(f"  packs:            {c['behavior_packs']} behavior, {c['resource_packs']} resource")
    b = c["blocks"]
    print(f"  blocks:           {b['found']} found, {b['with_texture']} with texture, {b['models_generated']} blockstate/model sets generated")
    print(f"  items:            {c['items']['found']} found, {c['items']['with_texture']} with texture")
    print(f"  entities:         {c['entities']['found']} found")
    r = c["recipes"]
    print(f"  recipes:          {r['found']} found, {r['converted']} converted to Java, {r['unconverted']} kept verbatim only")
    print(f"  loot tables:      {c['loot_tables']['found']} found")
    print(f"  lang:             {c['lang']['files']} en_US.lang files merged, {c['lang']['java_entries']} Java lang entries")
    print(f"  textures copied:  {c['textures_copied']}")
    print(f"  vanilla overrides skipped: {c['skipped_vanilla_overrides']}")
    print(f"  files:            {c['_files_written']} output files, {c['_files_changed']} changed this run")
    if c["warnings"]:
        print(f"  warnings ({len(c['warnings'])}):")
        for w in c["warnings"][:50]:
            print(f"    - {w}")


def main(argv=None) -> int:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--bp", type=Path, required=True, help="Bedrock behavior pack directory, .zip, .mcpack or .mcaddon")
    p.add_argument("--rp", type=Path, default=None, help="Optional Bedrock resource pack directory, .zip or .mcpack")
    p.add_argument("--out", type=Path, required=True, help="Repository root to write data/ and generated/ into")
    p.add_argument("--json", action="store_true", help="Print the coverage report as JSON instead of text")
    args = p.parse_args(argv)
    try:
        coverage = run_import(args.bp, args.rp, args.out)
    except ImportError_ as e:
        print(f"error: {e}", file=sys.stderr)
        return 2
    if args.json:
        print(json.dumps(coverage, indent=2, sort_keys=True))
    else:
        print_summary(coverage)
    return 0


if __name__ == "__main__":
    sys.exit(main())
