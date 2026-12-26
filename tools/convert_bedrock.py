#!/usr/bin/env python3
"""
v1: Extract IDs and emit a basic DeferredRegister snippet for blocks/items (first N as example).
Full run generates data/identifiers.json + optional stub.
"""
import argparse, json
from pathlib import Path

def extract_id(path):
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        for k in ("minecraft:block", "minecraft:item", "minecraft:entity"):
            if k in data:
                return data[k]["description"]["identifier"]
    except:
        return None

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--bp", type=Path, required=True)
    p.add_argument("--out-json", type=Path, default=Path("data/identifiers.json"))
    p.add_argument("--out-java", type=Path, default=Path("data/BlockRegistryStub.java"))
    p.add_argument("--limit", type=int, default=20, help="How many blocks to emit in stub")
    args = p.parse_args()

    result = {"blocks": [], "items": [], "entities": []}
    for folder, key in [("blocks", "blocks"), ("items", "items"), ("entities", "entities")]:
        d = args.bp / folder
        if d.exists():
            for f in d.rglob("*.json"):
                i = extract_id(f)
                if i and i.startswith("cc:"):
                    result[key].append(i)
    for k in result:
        result[k] = sorted(set(result[k]))

    args.out_json.parent.mkdir(parents=True, exist_ok=True)
    args.out_json.write_text(json.dumps(result, indent=2))

    lines = [
        "package dev.theosis.corecraft.registry;",
        "",
        "import net.minecraft.world.level.block.Block;",
        "import net.minecraft.world.item.BlockItem;",
        "import net.minecraft.world.item.Item;",
        "import net.minecraftforge.registries.DeferredRegister;",
        "import net.minecraftforge.registries.ForgeRegistries;",
        "import net.minecraftforge.registries.RegistryObject;",
        "",
        "public class BlockRegistryStub {",
        "    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, \"corecraft\");",
        "    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, \"corecraft\");",
        ""
    ]
    for b in result["blocks"][:args.limit]:
        name = b.replace("cc:", "").upper().replace("-", "_")
        reg = b.replace("cc:", "")
        lines.append(f"    public static final RegistryObject<Block> {name} = BLOCKS.register(\"{reg}\", () -> new Block(Block.Properties.of()));")
        lines.append(f"    public static final RegistryObject<Item> {name}_ITEM = ITEMS.register(\"{reg}\", () -> new BlockItem({name}.get(), new Item.Properties()));")
    lines.append("    // Remaining entries generated on full run with higher --limit")
    lines.append("}")
    args.out_java.write_text("\n".join(lines))
    print(f"Wrote JSON ({len(result['blocks'])} blocks) and stub with {min(args.limit, len(result['blocks']))} entries")

if __name__ == "__main__":
    main()
