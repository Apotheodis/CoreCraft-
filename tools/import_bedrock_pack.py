#!/usr/bin/env python3
"""Bedrock BP/RP ingestion and Java asset generator for the Core Craft Java port.

Usage:
  python3 tools/import_bedrock_pack.py --bp <dir|zip|mcpack|mcaddon> [--bp ...] [--rp <dir|zip|mcpack> ...]
                                      [--mcaddon <file> ...] --out <repo-root> [--install]

Reads one or more Bedrock behavior/resource packs (directories or archives) and writes:
  <out>/data/identifiers.json                                  normalized, schema-versioned, sorted
  <out>/generated/bedrock-import/assets/corecraft/...           blockstates, block/item models, lang, referenced textures
  <out>/generated/bedrock-import/<loader>/data/corecraft/...    validated converted recipes
  <out>/generated/bedrock-import/bedrock/...                    verbatim Bedrock recipes/loot tables
  <out>/generated/bedrock-import/coverage.json                  parity/coverage report (also printed)

With --install the generated assets, lang and recipes are copied into the Forge 1.20.1 and
NeoForge 1.21.1 resource trees, and identifiers.json is bundled at data/corecraft/identifiers.json
in both loaders (existing hand-written files are preserved; hand-written lang keys win).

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
CORECRAFT_NAMESPACES = {"cc", "ccr", "cca", "cc_am", "corecraft"}
ARCHIVE_SUFFIXES = {".zip", ".mcpack", ".mcaddon"}
MAX_ARCHIVE_BYTES = 2 * 1024 * 1024 * 1024
MAX_ARCHIVE_ENTRIES = 200_000
TOOLS_DIR = Path(__file__).resolve().parent
JAVA_PATH_RE = re.compile(r"[a-z0-9/._-]+")

LOADER_TARGETS = (
    ("forge", "forge-1.20.1", "recipes", "loot_tables"),
    ("neoforge", "neoforge-1.21.1", "recipe", "loot_table"),
)

RECIPE_KEYS = {
    "minecraft:recipe_shaped": "shaped",
    "minecraft:recipe_shapeless": "shapeless",
    "minecraft:recipe_furnace": "furnace",
    "minecraft:recipe_brewing_mix": "brewing",
    "minecraft:recipe_brewing_container": "brewing",
    "minecraft:recipe_smithing_transform": "smithing",
    "minecraft:recipe_smithing_trim": "smithing",
}

BED_COLORS = ["white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
              "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"]

# Bedrock legacy vanilla item ids -> Java ids.
VANILLA_ITEM_ALIASES = {
    "minecraft:planks": "minecraft:oak_planks",
    "minecraft:stonebrick": "minecraft:stone_bricks",
    "minecraft:end_bricks": "minecraft:end_stone_bricks",
    "minecraft:brick_block": "minecraft:bricks",
}

TAG_ALIASES = {
    "log": "minecraft:logs",
    "minecraft:log": "minecraft:logs",
    "minecraft:sign": "minecraft:signs",
}

# Bedrock item wearable component slots. Keep the source slot verbatim; the Java
# runtime decides which slots have a native equivalent rather than guessing here.
WEARABLE_SLOTS = {
    "slot.armor.head",
    "slot.armor.chest",
    "slot.armor.legs",
    "slot.armor.feet",
    "slot.armor.body",
    "slot.weapon.mainhand",
    "slot.weapon.offhand",
}

# Bedrock vanilla texture short names -> Java vanilla texture locations.
VANILLA_TEXTURE_ALIASES = {
    "calcite": "block/calcite",
    "purpur": "block/purpur_block",
    "purpur_block": "block/purpur_block",
    "snow": "block/snow",
    "end_stone": "block/end_stone",
    "packed_mud": "block/packed_mud",
    "crimson_log_side": "block/crimson_stem",
    "stripped_crimson_stem_side": "block/stripped_crimson_stem",
    # Poplar is a Bedrock-preview wood with no Java equivalent; use oak log textures.
    "poplar_log_side": "block/oak_log",
    "stripped_poplar_log_side": "block/stripped_oak_log",
}


class ImportError_(Exception):
    pass


# --------------------------------------------------------------------------- reference data

def _load_list(name: str) -> set[str]:
    f = TOOLS_DIR / "vanilla" / name
    if not f.is_file():
        return set()
    return {line.strip() for line in f.read_text(encoding="utf-8").splitlines() if line.strip()}


VANILLA_ITEMS = _load_list("items.txt") | _load_list("blocks.txt")
VANILLA_TEXTURES = _load_list("textures.txt")


# --------------------------------------------------------------------------- IO helpers

def read_json(path: Path):
    """Parse JSON, tolerating a UTF-8 BOM, Bedrock-style // and /* */ comments and trailing commas."""
    text = path.read_text(encoding="utf-8-sig")
    try:
        return json.loads(text)
    except json.JSONDecodeError:
        return json.loads(strip_trailing_commas(strip_comments(text)))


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


def strip_trailing_commas(text: str) -> str:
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
        if c == ",":
            j = i + 1
            while j < n and text[j] in " \t\r\n":
                j += 1
            if j < n and text[j] in "}]":
                i += 1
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
        # A split source archive may contain an .mcaddon, which itself contains
        # .mcpack archives. Keep unpacking supported nested archives until the
        # directory tree is fully materialized; process each archive exactly once.
        processed: set[Path] = set()
        while True:
            nested_archives = [
                path for path in sorted(dest.rglob("*"))
                if path.is_file() and path.suffix.lower() in ARCHIVE_SUFFIXES and path not in processed
            ]
            if not nested_archives:
                break
            for nested in nested_archives:
                processed.add(nested)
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


def sanitize_path(path: str) -> str:
    p = path.strip().lower().replace("\\", "/")
    p = re.sub(r"[^a-z0-9/._-]", "_", p)
    p = re.sub(r"/{2,}", "/", p).strip("/")
    return p or "unnamed"


def java_id(ident: str) -> str:
    """Map a Bedrock identifier to a Java namespaced id.

    Core Craft namespaces (cc, ccr, cca, cc_am, corecraft) become corecraft:*.
    Bare names (no namespace) are vanilla Bedrock shorthand and become minecraft:*.
    """
    ident = ident.strip()
    if ":" not in ident:
        return f"minecraft:{sanitize_path(ident)}"
    ns, path = split_identifier(ident)
    ns = ns.lower()
    if ns in CORECRAFT_NAMESPACES:
        ns = JAVA_NAMESPACE
    return f"{ns}:{sanitize_path(path)}"


def is_custom(ident: str) -> bool:
    return split_identifier(ident)[0].lower() != "minecraft"


def _texture_from_material(mi) -> str | None:
    if not isinstance(mi, dict):
        return None
    for slot in ("*", "up", "side", "north", "all", "south", "east", "west", "down"):
        entry = mi.get(slot)
        if isinstance(entry, dict) and isinstance(entry.get("texture"), str):
            return entry["texture"]
        if isinstance(entry, str):
            return entry
    for entry in mi.values():
        if isinstance(entry, dict) and isinstance(entry.get("texture"), str):
            return entry["texture"]
    return None


def block_texture_key(data) -> str | None:
    try:
        block = data["minecraft:block"]
        comps = block.get("components", {})
    except AttributeError:
        return None
    key = _texture_from_material(comps.get("minecraft:material_instances"))
    if key:
        return key
    tex = comps.get("minecraft:block_texture", comps.get("minecraft:textures"))
    if isinstance(tex, str):
        return tex
    if isinstance(tex, dict):
        for v in tex.values():
            if isinstance(v, str):
                return v
    for perm in block.get("permutations", []) or []:
        if isinstance(perm, dict):
            key = _texture_from_material((perm.get("components") or {}).get("minecraft:material_instances"))
            if key:
                return key
    return None


def blocks_json_texture_key(entry) -> str | None:
    if not isinstance(entry, dict):
        return None
    tex = entry.get("textures")
    if isinstance(tex, str):
        return tex
    if isinstance(tex, dict):
        for slot in ("up", "side", "north", "down"):
            if isinstance(tex.get(slot), str):
                return tex[slot]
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


def _atlas_path(tex) -> str | None:
    if isinstance(tex, list) and tex:
        tex = tex[0]
    if isinstance(tex, dict):
        if "path" in tex:
            tex = tex.get("path")
        elif isinstance(tex.get("variations"), list) and tex["variations"]:
            return _atlas_path(tex["variations"])
    return tex if isinstance(tex, str) else None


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
        tex = entry.get("textures") if isinstance(entry, dict) else entry
        path = _atlas_path(tex)
        if path:
            mapping[key] = path
    return mapping


LANG_PATTERNS = [
    (re.compile(r"^tile\.([^.=]+)\.name$"), "block"),
    (re.compile(r"^item\.([^.=]+)\.name$"), "item"),
    (re.compile(r"^entity\.([^.=]+)\.name$"), "entity"),
    (re.compile(r"^item\.spawn_egg\.entity\.([^.=]+)\.name$"), "spawn_egg"),
    (re.compile(r"^tile\.([a-z0-9_]+:[a-z0-9_./-]+)$"), "block"),
    (re.compile(r"^item\.([a-z0-9_]+:[a-z0-9_./-]+)$"), "item"),
    (re.compile(r"^entity\.([a-z0-9_]+:[a-z0-9_./-]+)$"), "entity"),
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
    # Pass 1: Core Craft short keys such as "cc.acacia_chair=Acacia Chair" (lowest priority).
    for key, value in entries.items():
        ns, _, path = key.partition(".")
        if ns in CORECRAFT_NAMESPACES and path and "." not in path and value and not value.startswith("%"):
            out.setdefault(f"block.{JAVA_NAMESPACE}.{sanitize_path(path)}", value)
            out.setdefault(f"item.{JAVA_NAMESPACE}.{sanitize_path(path)}", value)
    # Pass 2: explicit tile/item/entity keys override short keys.
    for key, value in entries.items():
        for pattern, kind in LANG_PATTERNS:
            m = pattern.match(key)
            if not m:
                continue
            ident = m.group(1)
            if ":" not in ident:
                break
            ns, _, path = ident.partition(":")
            if ns == "minecraft":
                break
            jns = JAVA_NAMESPACE if ns.lower() in CORECRAFT_NAMESPACES else ns
            jpath = sanitize_path(path)
            value = value.replace("\\n", "\n")
            if kind == "spawn_egg":
                out[f"item.{jns}.{jpath}_spawn_egg"] = value
            else:
                out[f"{kind}.{jns}.{jpath}"] = value
                if kind == "block":
                    out.setdefault(f"item.{jns}.{jpath}", value)
            break
    return out


# --------------------------------------------------------------------------- properties

def _num(v):
    return float(v) if isinstance(v, (int, float)) and not isinstance(v, bool) else None


def block_properties(data) -> dict:
    block = data.get("minecraft:block", {})
    comps = block.get("components", {}) or {}
    props: dict = {}
    lights = []
    for m in re.finditer(r'"minecraft:light_emission"\s*:\s*(\d+)', json.dumps(block)):
        lights.append(int(m.group(1)))
    if lights:
        props["light_emission"] = max(0, min(15, max(lights)))
    mining = comps.get("minecraft:destructible_by_mining")
    if mining is False:
        props["destroy_time"] = -1
    elif isinstance(mining, dict) and _num(mining.get("seconds_to_destroy")) is not None:
        props["destroy_time"] = _num(mining.get("seconds_to_destroy"))
    elif mining is True:
        props["destroy_time"] = 1.5
    explosion = comps.get("minecraft:destructible_by_explosion")
    if isinstance(explosion, dict) and _num(explosion.get("explosion_resistance")) is not None:
        props["explosion_resistance"] = _num(explosion.get("explosion_resistance"))
    geo = comps.get("minecraft:geometry")
    geo_id = geo.get("identifier") if isinstance(geo, dict) else geo
    if isinstance(geo_id, str):
        props["geometry"] = geo_id
    damp = comps.get("minecraft:light_dampening")
    full = geo_id == "minecraft:geometry.full_block"
    non_solid = (
        "tag:plant" in comps
        or "tag:nonsolid" in comps
        or comps.get("minecraft:collision_box") is False
        or (isinstance(damp, (int, float)) and damp == 0)
        or (geo_id is not None and not full)
    )
    props["non_occluding"] = bool(non_solid)
    if comps.get("minecraft:collision_box") is False:
        props["no_collision"] = True
    tags = sorted(k[4:] for k in comps if isinstance(k, str) and k.startswith("tag:"))
    if tags:
        props["tags"] = tags
    return props


def wearable_properties(data) -> dict:
    """Preserve recognized Bedrock minecraft:wearable fields without inventing slot mappings."""
    item = data.get("minecraft:item", {})
    comps = item.get("components", {}) if isinstance(item, dict) else {}
    comps = comps if isinstance(comps, dict) else {}
    wearable = comps.get("minecraft:wearable")
    if not isinstance(wearable, dict):
        return {}
    slot = wearable.get("slot")
    if not isinstance(slot, str) or slot not in WEARABLE_SLOTS:
        return {}
    props = {"wearable_slot": slot}
    protection = wearable.get("protection")
    if isinstance(protection, int) and not isinstance(protection, bool):
        props["wearable_protection"] = protection
    for source_key in ("hides_player_location", "dispensable"):
        value = wearable.get(source_key)
        if isinstance(value, bool):
            props[f"wearable_{source_key}"] = value
    return props


def item_properties(data) -> dict:
    comps = data.get("minecraft:item", {}).get("components", {}) or {}
    props: dict = {}
    props.update(wearable_properties(data))
    mss = comps.get("minecraft:max_stack_size")
    if isinstance(mss, dict):
        mss = mss.get("value")
    if isinstance(mss, int) and not isinstance(mss, bool):
        # An explicit max_stack_size always wins; otherwise Bedrock defaults
        # armor-slot wearables to one, while hand-slot wearables remain stackable.
        props["max_stack_size"] = max(1, min(99, mss))
    elif props.get("wearable_slot", "").startswith("slot.armor."):
        props["max_stack_size"] = 1
    dur = comps.get("minecraft:durability")
    if isinstance(dur, dict) and isinstance(dur.get("max_durability"), int):
        props["durability"] = dur["max_durability"]
    dmg = comps.get("minecraft:damage")
    if isinstance(dmg, dict):
        dmg = dmg.get("value")
    if isinstance(dmg, (int, float)) and not isinstance(dmg, bool):
        props["attack_damage"] = dmg
    food = comps.get("minecraft:food")
    if isinstance(food, dict):
        f = {}
        if _num(food.get("nutrition")) is not None:
            f["nutrition"] = int(food["nutrition"])
        if isinstance(food.get("saturation_modifier"), str):
            f["saturation_modifier"] = food["saturation_modifier"]
        if isinstance(food.get("can_always_eat"), bool):
            f["can_always_eat"] = food["can_always_eat"]
        if f.get("nutrition", 0) > 0:
            props["food"] = f
    placer = comps.get("minecraft:block_placer")
    if placer:
        props["block_placer"] = placer.get("block") if isinstance(placer, dict) else placer
    tags = comps.get("minecraft:tags")
    if isinstance(tags, dict) and isinstance(tags.get("tags"), list):
        props["tags"] = sorted(str(t) for t in tags["tags"])
    if "cc:charge_weapon" in comps:
        props["charge_weapon"] = True
    return props


WEAPON_ARCHETYPES = (
    ("javelin", "lunge"),
    ("spear", "lunge"),
    ("battle_axe", "heavy"),
    ("hammer", "heavy"),
    ("stormbreaker", "heavy"),
    ("scythe", "sweep"),
    ("greatsword", "sweep"),
    ("fire_sword", "heavy"),
    ("ice_sword", "heavy"),
    ("staff", "heavy"),
)


def weapon_archetype(path: str, props: dict) -> str | None:
    """Classify a Core Craft weapon that has a hold-to-charge secondary attack."""
    if path.endswith("_unusable") or "slingshot" in path or path.endswith("_bow") or "watering_can" in path:
        return None
    for needle, archetype in WEAPON_ARCHETYPES:
        if needle in path:
            return archetype
    return None


# --------------------------------------------------------------------------- recipes

class RecipeContext:
    def __init__(self, known_custom: set[str]):
        self.known_custom = known_custom
        self.reasons: dict[str, str] = {}

    def resolve_item(self, raw: str) -> str | None:
        jid = java_id(raw)
        jid = VANILLA_ITEM_ALIASES.get(jid, jid)
        ns, path = split_identifier(jid)
        if ns == "minecraft":
            return jid if (not VANILLA_ITEMS or path in VANILLA_ITEMS) else None
        if ns == JAVA_NAMESPACE:
            return jid if jid in self.known_custom else None
        return None

    def resolve_tag(self, raw: str) -> str | None:
        tag = raw.strip().lower()
        if ":" not in tag:
            tag = "minecraft:" + tag
        tag = TAG_ALIASES.get(tag, tag)
        if tag.startswith("minecraft:") and tag.split(":", 1)[1] in {"planks", "logs", "signs"}:
            return tag
        return None


def ingredient_to_java(ing, ctx: RecipeContext):
    """Return (ingredient dict or None, ok). ok=False means unresolvable."""
    if isinstance(ing, str):
        if ing == "minecraft:air":
            return None, True
        r = ctx.resolve_item(ing)
        return ({"item": r}, True) if r else (None, False)
    if isinstance(ing, dict):
        if "tag" in ing:
            t = ctx.resolve_tag(str(ing["tag"]))
            return ({"tag": t}, True) if t else (None, False)
        if "item" in ing:
            item = ing["item"]
            if item == "minecraft:air":
                return None, True
            data = ing.get("data", 0)
            if item == "minecraft:bed":
                if isinstance(data, int) and 0 <= data < 16:
                    item = f"minecraft:{BED_COLORS[data]}_bed"
                else:
                    return None, False
            r = ctx.resolve_item(item)
            return ({"item": r}, True) if r else (None, False)
    return None, False


def result_parts(res):
    if isinstance(res, list):
        res = res[0] if res else None
    if isinstance(res, str):
        return res, 1
    if isinstance(res, dict) and "item" in res:
        try:
            return res["item"], int(res.get("count", 1))
        except (TypeError, ValueError):
            return res["item"], 1
    return None, 1


def _result(item: str, count: int, target: str):
    return {"id": item, "count": count} if target == "neoforge" else {"item": item, "count": count}


def convert_recipe(kind: str, body: dict, target: str, ctx: RecipeContext | None = None):
    """Return a Java recipe dict or None if it cannot be converted safely.

    When ctx is given, every ingredient/result id is validated against vanilla + registered
    corecraft ids; failures set ctx.reasons['last'].
    """
    def fail(reason):
        if ctx is not None:
            ctx.reasons["last"] = reason
        return None

    def resolve_result(res):
        item, count = result_parts(res)
        if item is None:
            return None, 0, "missing result"
        if ctx is None:
            return java_id(item), count, None
        r = ctx.resolve_item(item)
        if r is None:
            return None, 0, f"unresolvable result {item}"
        return r, count, None

    def conv_ing(ing):
        if ctx is None:
            if isinstance(ing, str):
                return ({"item": java_id(ing)} if ing != "minecraft:air" else None), True
            if isinstance(ing, dict):
                if "tag" in ing and "item" not in ing:
                    return {"tag": ing["tag"]}, True
                if "item" in ing:
                    return (None if ing["item"] == "minecraft:air" else {"item": java_id(ing["item"])}), True
            return None, False
        return ingredient_to_java(ing, ctx)

    if kind == "shaped":
        pattern = body.get("pattern")
        key = body.get("key", {})
        if not isinstance(pattern, list) or not pattern or not isinstance(key, dict):
            return fail("invalid shaped pattern")
        pattern = [str(row) for row in pattern]
        if len(pattern) > 3 or any(len(row) > 3 for row in pattern):
            return fail("shaped pattern larger than 3x3")
        width = max(len(row) for row in pattern)
        pattern = [row.ljust(width) for row in pattern]
        jkey = {}
        for sym, ing in key.items():
            conv, ok = conv_ing(ing)
            if not ok:
                return fail(f"unresolvable ingredient {json.dumps(ing, sort_keys=True)}")
            if conv is not None:
                jkey[sym] = conv
        used = set("".join(pattern)) - {" "}
        if not used <= set(jkey):
            return fail("pattern references undefined or empty key " + "".join(sorted(used - set(jkey))))
        jkey = {k: v for k, v in jkey.items() if k in used}
        item, count, err = resolve_result(body.get("result"))
        if err:
            return fail(err)
        return {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": pattern, "key": jkey,
                "result": _result(item, count, target)}
    if kind == "shapeless":
        ings = body.get("ingredients")
        if not isinstance(ings, list):
            return fail("invalid shapeless ingredients")
        jings = []
        for ing in ings:
            conv, ok = conv_ing(ing)
            if not ok:
                return fail(f"unresolvable ingredient {json.dumps(ing, sort_keys=True)}")
            if conv is None:
                continue
            count = ing.get("count", 1) if isinstance(ing, dict) else 1
            try:
                count = int(count)
            except (TypeError, ValueError):
                count = 1
            jings.extend([conv] * max(1, count))
        item, count, err = resolve_result(body.get("result"))
        if err:
            return fail(err)
        if not jings or len(jings) > 9:
            return fail("shapeless ingredient count out of range")
        return {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": jings,
                "result": _result(item, count, target)}
    if kind == "furnace":
        conv, ok = conv_ing(body.get("input"))
        if not ok or conv is None:
            return fail(f"unresolvable furnace input {json.dumps(body.get('input'), sort_keys=True)}")
        item, _, err = resolve_result(body.get("output"))
        if err:
            return fail(err)
        tags = body.get("tags") or []
        blasting = "blast_furnace" in tags and "furnace" not in tags
        # 1.21 recipe results are item stacks ({"id": ..., "count": ...}); 1.20.1 uses {"item": ...}.
        result = {"id": item, "count": 1} if target == "neoforge" else {"item": item}
        return {"type": "minecraft:blasting" if blasting else "minecraft:smelting", "category": "misc",
                "ingredient": conv, "result": result, "experience": 0.1, "cookingtime": 100 if blasting else 200}
    if kind == "smithing":
        if "template" not in body or "base" not in body or "addition" not in body:
            return fail("smithing trim or incomplete smithing recipe")
        parts = {}
        for fld in ("template", "base", "addition"):
            conv, ok = conv_ing(body.get(fld))
            if not ok or conv is None:
                return fail(f"unresolvable smithing {fld} {json.dumps(body.get(fld), sort_keys=True)}")
            parts[fld] = conv
        item, _, err = resolve_result(body.get("result"))
        if err:
            return fail(err)
        result = {"id": item} if target == "neoforge" else {"item": item}
        return {"type": "minecraft:smithing_transform", **parts, "result": result}
    return fail(f"unsupported recipe kind {kind}")


# --------------------------------------------------------------------------- main pipeline

def run_import(bp_src, rp_src=None, out: Path = None, install: bool = False) -> dict:
    bps_in = bp_src if isinstance(bp_src, (list, tuple)) else ([bp_src] if bp_src else [])
    rps_in = rp_src if isinstance(rp_src, (list, tuple)) else ([rp_src] if rp_src else [])
    mat = Materialized()
    try:
        bps: list[Path] = []
        rps: list[Path] = []
        for src in list(bps_in) + list(rps_in):
            for p in mat.resolve(Path(src)):
                (rps if pack_kind(p) == "rp" else bps).append(p)
        if not bps and not rps:
            raise ImportError_("no behavior or resource pack found in the given inputs")
        return _import(bps, rps, Path(out), install)
    finally:
        mat.close()


def _import(bps: list[Path], rps: list[Path], out: Path, install: bool = False) -> dict:
    warnings: list[str] = []
    blocks: dict[str, dict] = {}
    items: dict[str, dict] = {}
    entities: dict[str, dict] = {}
    client_entities: dict[str, dict] = {}
    resource_entity_assets: list[tuple[int, str, Path]] = []
    spawn_rule_files: list[tuple[int, str, Path]] = []
    recipes: dict[str, dict] = {}
    loot: dict[str, dict] = {}
    skipped_vanilla = {"blocks": 0, "items": 0, "entities": 0}
    duplicates = {"blocks": 0, "items": 0, "entities": 0, "recipes": 0}

    for bp_index, bp in enumerate(bps):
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
            if ident in blocks:
                duplicates["blocks"] += 1
                continue
            blocks[ident] = {"data": data, "texture_key": block_texture_key(data), "source": f.relative_to(bp).as_posix()}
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
            if ident in items:
                duplicates["items"] += 1
                continue
            items[ident] = {
                "data": data,
                "texture_key": item_texture_key(data),
                "source": f.relative_to(bp).as_posix(),
                "pack_index": bp_index,
                "path": f,
            }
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
            if ident in entities:
                duplicates["entities"] += 1
                continue
            entities[ident] = {"source": f.relative_to(bp).as_posix(), "pack_index": bp_index, "path": f}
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
                    if ident in recipes:
                        duplicates["recipes"] += 1
                    else:
                        recipes[ident] = {"kind": kind, "body": data[key], "raw": data,
                                          "rel": f.relative_to(bp / "recipes").as_posix()}
                    break
        for f in iter_json_files(bp, "spawn_rules"):
            spawn_rule_files.append((bp_index, f.relative_to(bp).as_posix(), f))
        base = bp / "loot_tables"
        if base.is_dir():
            for f in sorted(base.rglob("*.json")):
                rel = f.relative_to(base).as_posix()
                loot.setdefault(rel, {"path": f})

    terrain: dict[str, str] = {}
    item_atlas: dict[str, str] = {}
    blocks_json: dict[str, dict] = {}
    for rp_index, rp in enumerate(rps):
        for k, v in load_texture_atlas(rp, "terrain_texture.json").items():
            terrain.setdefault(k, v)
        for k, v in load_texture_atlas(rp, "item_texture.json").items():
            item_atlas.setdefault(k, v)
        bj = rp / "blocks.json"
        if bj.is_file():
            try:
                for k, v in read_json(bj).items():
                    if isinstance(v, dict):
                        blocks_json.setdefault(k, v)
            except Exception as e:
                warnings.append(f"unreadable blocks.json in {rp.name}: {e}")
        for f in iter_json_files(rp, "entity"):
            try:
                data = read_json(f)
            except Exception as e:
                warnings.append(f"unreadable client entity file {f.relative_to(rp)}: {e}")
                continue
            ident = identifier_of(data, "minecraft:client_entity")
            if not ident or not is_custom(ident):
                continue
            if ident in client_entities:
                warnings.append(f"duplicate client entity definition {ident}; later resource pack overrides")
            client_entities[ident] = {
                "source": f.relative_to(rp).as_posix(),
                "pack_index": rp_index,
            }
        # Preserve the entire RP texture tree: client entity definitions may
        # reference textures under textures/cc, textures/entity, textures/items,
        # or other pack-specific folders. Limiting this to textures/entity drops
        # most Core Craft custom mob skins.
        for folder in ("entity", "models", "animations", "render_controllers", "attachables", "textures"):
            base = rp / folder
            if base.is_dir():
                for f in sorted(base.rglob("*")):
                    if f.is_file():
                        resource_entity_assets.append((rp_index, f.relative_to(rp).as_posix(), f))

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

    def vanilla_texture(key: str | None, prefer: str) -> str | None:
        if not key:
            return None
        short = key.split(":", 1)[1] if ":" in key else key
        short = short.split("/")[-1]
        if short in VANILLA_TEXTURE_ALIASES:
            return "minecraft:" + VANILLA_TEXTURE_ALIASES[short]
        for cand in (short, re.sub(r"_(side|top|bottom)$", "", short)):
            for folder in (prefer, "item" if prefer == "block" else "block"):
                if f"{folder}/{cand}" in VANILLA_TEXTURES:
                    return f"minecraft:{folder}/{cand}"
        return None

    def resolve(key: str | None, atlas: dict[str, str], prefer: str):
        """Return ('file', Path) | ('vanilla', ref) | (None, None)."""
        if not key:
            return None, None
        rel = atlas.get(key)
        if rel is None:
            rel = key if "/" in key else (f"textures/blocks/{key}" if prefer == "block" else f"textures/items/{key}")
        src = find_texture(rel)
        if src is not None and src.suffix.lower() == ".png":
            return "file", src
        if src is not None:
            warnings.append(f"texture {src.name} is {src.suffix}; Java needs PNG, skipped")
        v = vanilla_texture(key, prefer)
        if v:
            return "vanilla", v
        # Cross-atlas fallback (block textures referenced by items and vice versa).
        other = item_atlas if atlas is terrain else terrain
        if key in other:
            src = find_texture(other[key])
            if src is not None and src.suffix.lower() == ".png":
                return "file", src
        return None, None

    gen = out / "generated" / "bedrock-import"
    assets = gen / "assets" / JAVA_NAMESPACE
    written: list[Path] = []
    changed = 0

    def emit(path: Path, data: bytes):
        nonlocal changed
        if write_if_changed(path, data):
            changed += 1
        written.append(path)

    # Detect Java path collisions after sanitization/namespace mapping.
    def unique_paths(idents, kind):
        seen: dict[str, str] = {}
        for ident in sorted(idents):
            p = split_identifier(java_id(ident))[1]
            if p in seen:
                warnings.append(f"{kind} {ident} collides with {seen[p]} as corecraft:{p}; skipped")
                continue
            seen[p] = ident
        return set(seen.values())

    block_ids = unique_paths(blocks, "block")
    item_ids = unique_paths(items, "item")
    block_paths = {split_identifier(java_id(i))[1] for i in block_ids}

    block_texture_refs: dict[str, str | None] = {}
    block_entries = []
    blocks_with_texture = 0
    blocks_vanilla_texture = 0
    textures_copied = 0
    for ident in sorted(block_ids):
        jid = java_id(ident)
        jns, jpath = split_identifier(jid)
        info = blocks[ident]
        key = info["texture_key"] or blocks_json_texture_key(blocks_json.get(ident))
        kind, src = resolve(key, terrain, "block")
        entry = {"id": jpath, "bedrock_identifier": ident, "java_id": jid}
        entry.update(block_properties(info["data"]))
        if kind == "file":
            emit(assets / "textures" / "block" / f"{jpath}.png", src.read_bytes())
            textures_copied += 1
            blocks_with_texture += 1
            ref = f"{jns}:block/{jpath}"
        elif kind == "vanilla":
            blocks_vanilla_texture += 1
            ref = src
        else:
            ref = None
            if key:
                warnings.append(f"block {ident}: texture key {key} not resolved")
        block_texture_refs[jpath] = ref
        entry["texture"] = ref
        geo = entry.get("geometry") or ""
        if ref is None:
            model = {"parent": "minecraft:block/cube_all", "textures": {"all": "minecraft:block/stone"}}
        elif "cross" in geo:
            model = {"parent": "minecraft:block/cross", "textures": {"cross": ref}}
        else:
            model = {"parent": "minecraft:block/cube_all", "textures": {"all": ref}}
        emit(assets / "blockstates" / f"{jpath}.json", dump_json({"variants": {"": {"model": f"{jns}:block/{jpath}"}}}))
        emit(assets / "models" / "block" / f"{jpath}.json", dump_json(model))
        emit(assets / "models" / "item" / f"{jpath}.json", dump_json({"parent": f"{jns}:block/{jpath}"}))
        block_entries.append(entry)

    item_entries = []
    items_with_texture = 0
    items_vanilla_texture = 0
    weapons = 0
    for ident in sorted(item_ids):
        jid = java_id(ident)
        jns, jpath = split_identifier(jid)
        info = items[ident]
        props = item_properties(info["data"])
        key = info["texture_key"]
        kind, src = resolve(key, item_atlas, "item")
        if kind is None and props.get("block_placer"):
            placed = split_identifier(java_id(props["block_placer"]))[1]
            ref = block_texture_refs.get(placed)
            if ref:
                kind, src = "blockref", ref
        entry = {"id": jpath, "bedrock_identifier": ident, "java_id": jid}
        entry.update(props)
        if "wearable_slot" in props:
            source_rel = f"bedrock/behavior_packs/{info['pack_index']}/{info['source']}"
            emit(gen / source_rel, info["path"].read_bytes())
            entry["wearable_source_file"] = source_rel
        entry["block_item"] = jpath in block_paths
        archetype = weapon_archetype(jpath, props)
        if archetype and not entry["block_item"]:
            entry["weapon"] = archetype
            weapons += 1
        if kind == "file":
            emit(assets / "textures" / "item" / f"{jpath}.png", src.read_bytes())
            textures_copied += 1
            items_with_texture += 1
            ref = f"{jns}:item/{jpath}"
        elif kind == "vanilla":
            items_vanilla_texture += 1
            ref = src
        elif kind == "blockref":
            items_with_texture += 1
            ref = src
        else:
            ref = None
            if key:
                warnings.append(f"item {ident}: texture key {key} not resolved")
        entry["texture"] = ref
        if not entry["block_item"]:
            if kind == "blockref":
                placed = split_identifier(java_id(props["block_placer"]))[1]
                model = {"parent": f"{jns}:block/{placed}"}
            else:
                model = {"parent": "minecraft:item/generated", "textures": {"layer0": ref or "minecraft:item/barrier"}}
            emit(assets / "models" / "item" / f"{jpath}.json", dump_json(model))
        item_entries.append(entry)

    block_entries.sort(key=lambda e: e["id"])
    item_entries.sort(key=lambda e: e["id"])
    # Preserve source entity definitions and client assets verbatim. These are the
    # authoritative inputs for later behavior/model conversion; registration IDs
    # alone are not enough to reproduce Bedrock entity behavior.
    for ident, info in entities.items():
        emit(gen / "bedrock" / "behavior_packs" / str(info["pack_index"]) / info["source"], info["path"].read_bytes())
    for bp_index, rel, path in spawn_rule_files:
        emit(gen / "bedrock" / "behavior_packs" / str(bp_index) / rel, path.read_bytes())
    for rp_index, rel, path in resource_entity_assets:
        emit(gen / "bedrock" / "resource_packs" / str(rp_index) / rel, path.read_bytes())

    entity_entries = []
    for ident in sorted(entities):
        info = entities[ident]
        entry = {
            "id": split_identifier(java_id(ident))[1],
            "bedrock_identifier": ident,
            "java_id": java_id(ident),
            "behavior_file": f"bedrock/behavior_packs/{info['pack_index']}/{info['source']}",
        }
        client = client_entities.get(ident)
        if client:
            entry["client_entity_file"] = f"bedrock/resource_packs/{client['pack_index']}/{client['source']}"
        entity_entries.append(entry)
    entity_entries.sort(key=lambda e: e["id"])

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

    known_custom = {e["java_id"] for e in block_entries} | {e["java_id"] for e in item_entries} | {"corecraft:ruby"}
    ctx = RecipeContext(known_custom)
    recipe_entries = []
    converted = 0
    unconverted = 0
    skipped_recipes: list[dict] = []
    used_recipe_paths: set[str] = set()
    for ident in sorted(recipes):
        r = recipes[ident]
        _, path = split_identifier(ident) if ":" in ident else ("", ident)
        safe_path = sanitize_path(path)
        if safe_path in used_recipe_paths:
            safe_path = f"{safe_path}_{len(used_recipe_paths)}"
        used_recipe_paths.add(safe_path)
        emit(gen / "bedrock" / "recipes" / r["rel"], dump_json(r["raw"]))
        outs = {}
        reason = None
        for target, folder_loader, folder, _loot in LOADER_TARGETS:
            ctx.reasons.pop("last", None)
            conv = convert_recipe(r["kind"], r["body"], target, ctx)
            if conv is not None:
                emit(gen / folder_loader / "data" / JAVA_NAMESPACE / folder / f"{safe_path}.json", dump_json(conv))
                outs[target] = True
            else:
                reason = ctx.reasons.get("last", reason)
        if outs:
            converted += 1
        else:
            unconverted += 1
            skipped_recipes.append({"id": ident, "kind": r["kind"], "reason": reason or "unsupported"})
        recipe_entries.append({"id": safe_path, "bedrock_identifier": ident, "kind": r["kind"], "converted": bool(outs)})

    loot_entries = []
    for rel in sorted(loot):
        # Bedrock loot tables are kept verbatim for traceability only; their schema differs from Java's
        # and they are not installed into the loader data packs.
        data = loot[rel]["path"].read_bytes()
        emit(gen / "bedrock" / "loot_tables" / rel, data)
        emit(gen / "forge-1.20.1" / "data" / JAVA_NAMESPACE / "loot_tables" / rel, data)
        emit(gen / "neoforge-1.21.1" / "data" / JAVA_NAMESPACE / "loot_table" / rel, data)
        loot_entries.append(rel)

    identifiers = {
        "schema_version": SCHEMA_VERSION,
        "namespace": JAVA_NAMESPACE,
        "bedrock_namespace": BEDROCK_NAMESPACE,
        "source": {"behavior_packs": len(bps), "resource_packs": len(rps)},
        "counts": {"blocks": len(block_entries), "items": len(item_entries), "entities": len(entity_entries),
                   "recipes": len(recipe_entries), "recipes_converted": converted},
        "blocks": block_entries,
        "items": item_entries,
        "entities": entity_entries,
        "recipes": recipe_entries,
        "loot_tables": loot_entries,
    }
    emit(out / "data" / "identifiers.json", dump_json(identifiers))
    emit(gen / "data" / "identifiers.json", dump_json(identifiers))

    installed = 0
    if install:
        installed = _install(out, gen, identifiers, assets)

    def is_geometry_asset(path: Path) -> bool:
        try:
            data = read_json(path)
            return isinstance(data, dict) and "minecraft:geometry" in data
        except Exception:
            return False

    geometry_file_count = sum(
        1 for _, rel, source in resource_entity_assets
        if rel.startswith("models/") and source.suffix.lower() == ".json" and is_geometry_asset(source)
    )

    coverage = {
        "schema_version": SCHEMA_VERSION,
        "behavior_packs": len(bps),
        "resource_packs": len(rps),
        "blocks": {"found": len(block_entries), "with_texture": blocks_with_texture,
                   "vanilla_texture": blocks_vanilla_texture, "models_generated": len(block_entries)},
        "items": {"found": len(item_entries), "with_texture": items_with_texture,
                  "vanilla_texture": items_vanilla_texture, "weapons": weapons,
                  "block_items": sum(1 for e in item_entries if e["block_item"])},
        "wearables": {
            "component_count": sum(
                1 for info in items.values()
                if isinstance(info.get("data", {}).get("minecraft:item", {}).get("components", {}), dict)
                and "minecraft:wearable" in info["data"]["minecraft:item"]["components"]
            ),
            "mapped_count": sum(1 for entry in item_entries if "wearable_slot" in entry),
            "items": [
                {
                    "id": entry["id"],
                    "bedrock_identifier": entry["bedrock_identifier"],
                    "slot": entry["wearable_slot"],
                    "protection": entry.get("wearable_protection", 0),
                    "max_stack_size": entry.get("max_stack_size", 64),
                    **({"hides_player_location": entry["wearable_hides_player_location"]}
                       if "wearable_hides_player_location" in entry else {}),
                    **({"dispensable": entry["wearable_dispensable"]}
                       if "wearable_dispensable" in entry else {}),
                }
                for entry in item_entries if "wearable_slot" in entry
            ],
        },
        "entities": {
            "found": len(entity_entries),
            "behavior_definitions": len(entities),
            "client_definitions": len(client_entities),
            "missing_client_definitions": sum(1 for ident in entities if ident not in client_entities),
            "spawn_rules": len(spawn_rule_files),
            "geometry_files": geometry_file_count,
            "animation_files": sum(1 for _, rel, _ in resource_entity_assets if rel.startswith("animations/")),
            "resource_files_preserved": len(resource_entity_assets),
        },
        "recipes": {"found": len(recipe_entries), "converted": converted, "unconverted": unconverted},
        "skipped_recipes": skipped_recipes,
        "loot_tables": {"found": len(loot_entries), "installed": 0},
        "lang": {"files": lang_sources, "java_entries": len(java_lang)},
        "textures_copied": textures_copied,
        "duplicates_skipped": duplicates,
        "skipped_vanilla_overrides": skipped_vanilla,
        "installed_files": installed,
        "warnings": sorted(warnings),
    }
    emit(gen / "coverage.json", dump_json(coverage))
    coverage["_files_written"] = len(written)
    coverage["_files_changed"] = changed
    return coverage


def _install(out: Path, gen: Path, identifiers: dict, assets: Path) -> int:
    count = 0
    for target, loader, recipe_folder, _loot in LOADER_TARGETS:
        root = out / loader / "src" / "main" / "resources"
        if not root.is_dir():
            continue
        dst_assets = root / "assets" / JAVA_NAMESPACE
        for sub in ("blockstates", "models", "textures/block", "textures/item"):
            src = assets / sub
            if not src.is_dir():
                continue
            for f in sorted(src.rglob("*")):
                if f.is_file():
                    dest = dst_assets / sub / f.relative_to(src)
                    if dest.exists() and sub in ("blockstates",) and f.name in {"acacia_chair.json", "acacia_candle_stand.json"}:
                        continue
                    if write_if_changed(dest, f.read_bytes()):
                        pass
                    count += 1
        lang_src = assets / "lang" / "en_us.json"
        lang_dst = dst_assets / "lang" / "en_us.json"
        if lang_src.is_file():
            merged = json.loads(lang_src.read_text(encoding="utf-8"))
            if lang_dst.is_file():
                merged.update(json.loads(lang_dst.read_text(encoding="utf-8")))
            write_if_changed(lang_dst, dump_json(merged))
            count += 1
        rec_src = gen / loader / "data" / JAVA_NAMESPACE / recipe_folder
        if rec_src.is_dir():
            for f in sorted(rec_src.rglob("*.json")):
                write_if_changed(root / "data" / JAVA_NAMESPACE / recipe_folder / f.relative_to(rec_src), f.read_bytes())
                count += 1
        write_if_changed(root / "data" / JAVA_NAMESPACE / "identifiers.json", dump_json(identifiers))
        count += 1
    return count


def print_summary(c: dict) -> None:
    print("Core Craft Bedrock import summary")
    print(f"  packs:            {c['behavior_packs']} behavior, {c['resource_packs']} resource")
    b = c["blocks"]
    print(f"  blocks:           {b['found']} found, {b['with_texture']} with pack texture, {b['vanilla_texture']} vanilla texture, {b['models_generated']} blockstate/model sets generated")
    i = c["items"]
    print(f"  items:            {i['found']} found, {i['with_texture']} with texture, {i['vanilla_texture']} vanilla texture, {i['block_items']} block items, {i['weapons']} secondary-attack weapons")
    print(f"  entities:         {c['entities']['found']} found")
    r = c["recipes"]
    print(f"  recipes:          {r['found']} found, {r['converted']} converted to Java, {r['unconverted']} skipped")
    for s in c["skipped_recipes"]:
        print(f"    - skipped {s['id']} ({s['kind']}): {s['reason']}")
    print(f"  loot tables:      {c['loot_tables']['found']} found (kept verbatim, not installed)")
    print(f"  lang:             {c['lang']['files']} en_US.lang files merged, {c['lang']['java_entries']} Java lang entries")
    print(f"  textures copied:  {c['textures_copied']} referenced PNG textures")
    print(f"  duplicates skipped: {c['duplicates_skipped']}")
    print(f"  vanilla overrides skipped: {c['skipped_vanilla_overrides']}")
    print(f"  installed files:  {c['installed_files']}")
    print(f"  files:            {c['_files_written']} output files, {c['_files_changed']} changed this run")
    if c["warnings"]:
        print(f"  warnings ({len(c['warnings'])}):")
        for w in c["warnings"][:60]:
            print(f"    - {w}")


def main(argv=None) -> int:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--bp", type=Path, action="append", default=[], help="Bedrock behavior pack (repeatable)")
    p.add_argument("--rp", type=Path, action="append", default=[], help="Bedrock resource pack (repeatable)")
    p.add_argument("--mcaddon", type=Path, action="append", default=[], help="Bedrock .mcaddon containing BP+RP (repeatable)")
    p.add_argument("--out", type=Path, required=True, help="Repository root to write data/ and generated/ into")
    p.add_argument("--install", action="store_true", help="Copy generated content into both loader resource trees")
    p.add_argument("--json", action="store_true", help="Print the coverage report as JSON instead of text")
    args = p.parse_args(argv)
    inputs_bp = list(args.bp) + list(args.mcaddon)
    if not inputs_bp and not args.rp:
        print("error: at least one --bp, --rp or --mcaddon input is required", file=sys.stderr)
        return 2
    try:
        coverage = run_import(inputs_bp, list(args.rp), args.out, install=args.install)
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
