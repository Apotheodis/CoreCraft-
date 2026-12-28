"""Validate the compressed NBT structure templates used by GameTests."""

from __future__ import annotations

import gzip
import struct
import unittest
from pathlib import Path
from typing import Any


def _read_string(data: bytes, offset: int) -> tuple[str, int]:
    if offset + 2 > len(data):
        raise ValueError("truncated string length")
    length = struct.unpack_from(">H", data, offset)[0]
    offset += 2
    end = offset + length
    if end > len(data):
        raise ValueError("truncated string")
    return data[offset:end].decode("utf-8"), end


def _read_payload(tag_type: int, data: bytes, offset: int) -> tuple[Any, int]:
    if tag_type == 1:
        return struct.unpack_from(">b", data, offset)[0], offset + 1
    if tag_type == 2:
        return struct.unpack_from(">h", data, offset)[0], offset + 2
    if tag_type == 3:
        return struct.unpack_from(">i", data, offset)[0], offset + 4
    if tag_type == 4:
        return struct.unpack_from(">q", data, offset)[0], offset + 8
    if tag_type == 5:
        return struct.unpack_from(">f", data, offset)[0], offset + 4
    if tag_type == 6:
        return struct.unpack_from(">d", data, offset)[0], offset + 8
    if tag_type == 7:
        length = struct.unpack_from(">i", data, offset)[0]
        offset += 4
        end = offset + length
        if length < 0 or end > len(data):
            raise ValueError("invalid byte-array length")
        return data[offset:end], end
    if tag_type == 8:
        return _read_string(data, offset)
    if tag_type == 9:
        if offset + 5 > len(data):
            raise ValueError("truncated list header")
        element_type = data[offset]
        length = struct.unpack_from(">i", data, offset + 1)[0]
        offset += 5
        if length < 0:
            raise ValueError("negative list length")
        values = []
        for _ in range(length):
            value, offset = _read_payload(element_type, data, offset)
            values.append(value)
        return {"element_type": element_type, "values": values}, offset
    if tag_type == 10:
        values = {}
        while True:
            if offset >= len(data):
                raise ValueError("unterminated compound")
            child_type = data[offset]
            offset += 1
            if child_type == 0:
                return values, offset
            name, offset = _read_string(data, offset)
            value, offset = _read_payload(child_type, data, offset)
            values[name] = {"type": child_type, "value": value}
    if tag_type == 11:
        length = struct.unpack_from(">i", data, offset)[0]
        offset += 4
        if length < 0 or offset + length * 4 > len(data):
            raise ValueError("invalid int-array length")
        values = list(struct.unpack_from(">" + "i" * length, data, offset))
        return values, offset + length * 4
    if tag_type == 12:
        length = struct.unpack_from(">i", data, offset)[0]
        offset += 4
        if length < 0 or offset + length * 8 > len(data):
            raise ValueError("invalid long-array length")
        values = list(struct.unpack_from(">" + "q" * length, data, offset))
        return values, offset + length * 8
    raise ValueError(f"unsupported NBT tag type {tag_type}")


def _read_root(path: Path) -> dict[str, dict[str, Any]]:
    raw = gzip.decompress(path.read_bytes())
    if not raw or raw[0] != 10:
        raise ValueError("root tag must be a compound")
    _, offset = _read_string(raw, 1)
    root, offset = _read_payload(10, raw, offset)
    if offset != len(raw):
        raise ValueError("trailing bytes after root compound")
    return root


def _tag(root: dict[str, dict[str, Any]], name: str, tag_type: int) -> Any:
    value = root.get(name)
    if value is None or value["type"] != tag_type:
        raise ValueError(f"{name} must use NBT tag type {tag_type}")
    return value["value"]


class GameTestStructureNbtTests(unittest.TestCase):
    def test_loader_structure_templates_are_valid(self) -> None:
        root = Path(__file__).resolve().parents[1]
        locations = (
            ("Forge 1.20.1", 3465, root / "forge-1.20.1/src/main/resources/data/corecraft/structures"),
            ("Forge 1.20.1 GameTest", 3465, root / "forge-1.20.1/src/main/resources/data/corecraft/gameteststructures"),
            ("NeoForge 1.21.1", 3955, root / "neoforge-1.21.1/src/main/resources/data/corecraft/structure"),
            ("NeoForge 1.21.1 GameTest", 3955, root / "neoforge-1.21.1/src/main/resources/data/corecraft/gameteststructures"),
        )
        checked = 0
        for label, expected_version, directory in locations:
            for path in sorted(directory.glob("*gametests.empty.nbt")):
                with self.subTest(loader=label, structure=path.name):
                    root_tag = _read_root(path)
                    self.assertEqual(_tag(root_tag, "DataVersion", 3), expected_version)
                    size = _tag(root_tag, "size", 9)
                    self.assertEqual(size["element_type"], 3)
                    self.assertEqual(len(size["values"]), 3)
                    self.assertTrue(all(dimension > 0 for dimension in size["values"]))

                    palette = _tag(root_tag, "palette", 9)
                    self.assertEqual(palette["element_type"], 10)
                    self.assertGreaterEqual(len(palette["values"]), 1)
                    for entry in palette["values"]:
                        self.assertEqual(entry["Name"]["type"], 8)
                        self.assertTrue(entry["Name"]["value"])

                    blocks = _tag(root_tag, "blocks", 9)
                    self.assertEqual(blocks["element_type"], 10)
                    self.assertGreaterEqual(len(blocks["values"]), 1)
                    for block in blocks["values"]:
                        position = block["pos"]
                        self.assertEqual(position["type"], 9)
                        self.assertEqual(position["value"]["element_type"], 3)
                        self.assertEqual(len(position["value"]["values"]), 3)
                        self.assertEqual(block["state"]["type"], 3)
                        self.assertGreaterEqual(block["state"]["value"], 0)
                        self.assertLess(block["state"]["value"], len(palette["values"]))

                    entities = _tag(root_tag, "entities", 9)
                    self.assertEqual(entities["element_type"], 10)
                    checked += 1
        self.assertGreater(checked, 0, "no GameTest structure NBT files were found")


if __name__ == "__main__":
    unittest.main()
