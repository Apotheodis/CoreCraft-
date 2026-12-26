#!/usr/bin/env python3
"""
Generates the complete BlockRegistry.java (all 657 blocks + items) from the extracted BP.
Usage: python tools/generate_full_registry.py --bp /path/to/BP --out forge-1.20.1/src/main/java/dev/theosis/corecraft/registry/BlockRegistry.java
"""
import argparse, json
from pathlib import Path

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--bp", type=Path, required=True)
    p.add_argument("--out", type=Path, required=True)
    args = p.parse_args()

    blocks = []
    for f in (args.bp / "blocks").rglob("*.json"):
        try:
            data = json.loads(f.read_text(encoding="utf-8"))
            ident = data.get("minecraft:block", {}).get("description", {}).get("identifier")
            if ident and ident.startswith("cc:"):
                blocks.append(ident)
        except:
            pass
    blocks = sorted(set(blocks))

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
        "public class BlockRegistry {",
        "    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, \"corecraft\");",
        "    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, \"corecraft\");",
        ""
    ]
    for b in blocks:
        name = b.replace("cc:", "").upper().replace("-", "_").replace(".", "_")
        reg = b.replace("cc:", "")
        lines.append(f"    public static final RegistryObject<Block> {name} = BLOCKS.register(\"{reg}\", () -> new Block(Block.Properties.of()));")
        lines.append(f"    public static final RegistryObject<Item> {name}_ITEM = ITEMS.register(\"{reg}\", () -> new BlockItem({name}.get(), new Item.Properties()));")
    lines.append("}")
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text("\n".join(lines))
    print(f"Wrote {len(blocks)} blocks to {args.out}")

if __name__ == "__main__":
    main()
