package dev.theosis.corecraft.registry;

import dev.theosis.corecraft.CoreCraftMod;
import dev.theosis.corecraft.data.ContentCatalog;
import dev.theosis.corecraft.item.CoreCraftWeaponItem;
import dev.theosis.corecraft.item.CoreCraftBoatItem;
import dev.theosis.corecraft.entity.CoreCraftBoat;
import dev.theosis.corecraft.entity.CoreCraftChestBoat;
import dev.theosis.corecraft.item.JavelinWeaponItem;
import dev.theosis.corecraft.item.ThrowableBananaItem;
import dev.theosis.corecraft.systems.WeaponRules;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.HashSet;
import java.util.Set;

/**
 * Hand-written sample content plus data-driven bulk registration of every block and item imported
 * from the official Bedrock Core Craft packs ({@code data/corecraft/identifiers.json}).
 */
public class BlockRegistry {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, "corecraft");
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "corecraft");

    public static final RegistryObject<Block> ACACIA_CANDLE_STAND = BLOCKS.register("acacia_candle_stand", () -> new Block(Block.Properties.of()));
    public static final RegistryObject<Item> ACACIA_CANDLE_STAND_ITEM = ITEMS.register("acacia_candle_stand", () -> new BlockItem(ACACIA_CANDLE_STAND.get(), new Item.Properties()));

    /** Core Craft currency earned by turning in quests and spent at the Ruby Market. */
    public static final RegistryObject<Item> RUBY = ITEMS.register("ruby", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Block> ACACIA_CHAIR = BLOCKS.register("acacia_chair", () -> new Block(Block.Properties.of()));
    public static final RegistryObject<Item> ACACIA_CHAIR_ITEM = ITEMS.register("acacia_chair", () -> new BlockItem(ACACIA_CHAIR.get(), new Item.Properties()));

    private static final Set<String> HAND_BLOCKS = Set.of("acacia_candle_stand", "acacia_chair");
    private static final Set<String> HAND_ITEMS = Set.of("acacia_candle_stand", "acacia_chair", "ruby");

    public static int importedBlocks;
    public static int importedItems;
    public static int importedWeapons;
    public static int importedArmorItems;

    static {
        ContentCatalog catalog = ContentCatalog.bundled();
        Set<String> wearableArmorBlockItems = new HashSet<>();
        for (ContentCatalog.Entry item : catalog.items()) {
            if (item.blockItem() && item.isArmorWearable()) wearableArmorBlockItems.add(item.id());
        }
        for (ContentCatalog.Entry entry : catalog.blocks()) {
            if (HAND_BLOCKS.contains(entry.id())) {
                continue;
            }
            RegistryObject<Block> block = BLOCKS.register(entry.id(), () -> new Block(blockProperties(entry)));
            if (!HAND_ITEMS.contains(entry.id()) && !wearableArmorBlockItems.contains(entry.id())) {
                ITEMS.register(entry.id(), () -> new BlockItem(block.get(), new Item.Properties()));
            }
            importedBlocks++;
        }
        for (ContentCatalog.Entry entry : catalog.items()) {
            if ((entry.blockItem() && !entry.isArmorWearable()) || HAND_ITEMS.contains(entry.id())) {
                continue;
            }
            ArmorItem.Type armorType = armorType(entry);
            if (armorType != null) {
                if (entry.blockItem()) {
                    ITEMS.register(entry.id(), () -> new CoreCraftWearableBlockArmorItem(
                        new CoreCraftArmorMaterial(entry, armorType), armorType, itemProperties(entry),
                        ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation("corecraft", entry.id()))));
                } else {
                    ITEMS.register(entry.id(), () -> new ArmorItem(
                        new CoreCraftArmorMaterial(entry, armorType), armorType, itemProperties(entry)));
                }
                importedArmorItems++;
            } else if (entry.id().endsWith("_boat")) {
                ITEMS.register(entry.id(), () -> createBoatItem(entry));
            } else if (entry.id().equals("banana")) {
                ITEMS.register(entry.id(), () -> new ThrowableBananaItem(itemProperties(entry)));
            } else {
                WeaponRules.Archetype archetype = WeaponRules.archetype(entry.weapon());
                if (archetype != null) {
                    if (entry.id().endsWith("_javelin")) {
                        ITEMS.register(entry.id(), () -> new JavelinWeaponItem(itemProperties(entry), archetype, entry.attackDamage(), entry.id()));
                    } else {
                        ITEMS.register(entry.id(), () -> new CoreCraftWeaponItem(itemProperties(entry), archetype, entry.attackDamage()));
                    }
                    importedWeapons++;
                } else {
                    ITEMS.register(entry.id(), () -> new Item(itemProperties(entry)));
                }
            }
            importedItems++;
        }
    }

    private static ArmorItem.Type armorType(ContentCatalog.Entry entry) {
        if (!entry.isArmorWearable()) return null;
        return switch (entry.wearableSlot()) {
            case "slot.armor.head" -> ArmorItem.Type.HELMET;
            case "slot.armor.chest" -> ArmorItem.Type.CHESTPLATE;
            case "slot.armor.legs" -> ArmorItem.Type.LEGGINGS;
            case "slot.armor.feet" -> ArmorItem.Type.BOOTS;
            default -> null;
        };
    }

    private static CoreCraftBoatItem createBoatItem(ContentCatalog.Entry entry) {
        return switch (entry.id()) {
            case "cactus_boat" -> new CoreCraftBoatItem(itemProperties(entry), level -> new CoreCraftBoat(EntityRegistry.CACTUS_BOAT.get(), level));
            case "end_spire_boat" -> new CoreCraftBoatItem(itemProperties(entry), level -> new CoreCraftBoat(EntityRegistry.END_SPIRE_BOAT.get(), level));
            case "palm_boat" -> new CoreCraftBoatItem(itemProperties(entry), level -> new CoreCraftBoat(EntityRegistry.PALM_BOAT.get(), level));
            case "umbral_end_spire_boat" -> new CoreCraftBoatItem(itemProperties(entry), level -> new CoreCraftBoat(EntityRegistry.UMBRAL_END_SPIRE_BOAT.get(), level));
            case "cactus_chest_boat" -> new CoreCraftBoatItem(itemProperties(entry), level -> new CoreCraftChestBoat(EntityRegistry.CACTUS_CHEST_BOAT.get(), level));
            case "end_spire_chest_boat" -> new CoreCraftBoatItem(itemProperties(entry), level -> new CoreCraftChestBoat(EntityRegistry.END_SPIRE_CHEST_BOAT.get(), level));
            case "palm_chest_boat" -> new CoreCraftBoatItem(itemProperties(entry), level -> new CoreCraftChestBoat(EntityRegistry.PALM_CHEST_BOAT.get(), level));
            case "umbral_end_spire_chest_boat" -> new CoreCraftBoatItem(itemProperties(entry), level -> new CoreCraftChestBoat(EntityRegistry.UMBRAL_END_SPIRE_CHEST_BOAT.get(), level));
            default -> throw new IllegalArgumentException("Unknown Core Craft boat item: " + entry.id());
        };
    }

    static BlockBehaviour.Properties blockProperties(ContentCatalog.Entry entry) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of();
        double hardness = entry.destroyTime() < 0 ? -1.0D : entry.destroyTime();
        props = props.strength((float) hardness, (float) entry.explosionResistance());
        if (entry.lightEmission() > 0) {
            int light = entry.lightEmission();
            props = props.lightLevel(state -> light);
        }
        if (entry.nonOccluding()) {
            props = props.noOcclusion();
        }
        if (entry.noCollision()) {
            props = props.noCollission();
        }
        return props;
    }

    static Item.Properties itemProperties(ContentCatalog.Entry entry) {
        Item.Properties props = new Item.Properties();
        if (entry.durability() > 0) {
            props = props.durability(entry.durability());
        } else if (entry.maxStackSize() != 64) {
            props = props.stacksTo(entry.maxStackSize());
        }
        if (entry.nutrition() > 0) {
            props = props.food(new FoodProperties.Builder().nutrition(entry.nutrition()).saturationMod(0.3F).build());
        }
        return props;
    }

    public static void logSummary() {
        ContentCatalog c = ContentCatalog.bundled();
        CoreCraftMod.LOGGER.info("Core Craft content: {} imported blocks (+{} hand-registered), {} imported standalone items ({} weapons, {} armor wearables), {} cataloged entities, {} of {} Bedrock recipes converted",
            importedBlocks, HAND_BLOCKS.size(), importedItems, importedWeapons, importedArmorItems, c.entities(), c.recipesConverted(), c.recipes());
    }
}
