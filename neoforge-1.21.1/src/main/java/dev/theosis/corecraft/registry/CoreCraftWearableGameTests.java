package dev.theosis.corecraft.registry;

import dev.theosis.corecraft.data.ContentCatalog;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Runtime registry assertions for all Bedrock wearable item definitions. */
@GameTestHolder("corecraft")
@PrefixGameTestTemplate(false)
public final class CoreCraftWearableGameTests {
    private CoreCraftWearableGameTests() {}

    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", timeoutTicks = 40)
    public static void bedrockArmorWearablesRegisterSourceStats(GameTestHelper helper) {
        int checked = 0;
        java.util.List<String> nonArmorWearables = new java.util.ArrayList<>();
        java.util.List<String> brokenBlockMappings = new java.util.ArrayList<>();
        for (ContentCatalog.Entry entry : ContentCatalog.bundled().items()) {
            if (!entry.isArmorWearable()) continue;
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("corecraft", entry.id());
            Item item = BuiltInRegistries.ITEM.get(id);
            if (!(item instanceof ArmorItem armorItem)) {
                nonArmorWearables.add(entry.id());
                continue;
            }
            ArmorItem armor = armorItem;
            if (entry.blockItem() && BuiltInRegistries.BLOCK.get(id).asItem() != item) {
                brokenBlockMappings.add(entry.id());
            }
            EquipmentSlot expectedSlot = switch (entry.wearableSlot()) {
                case "slot.armor.head" -> EquipmentSlot.HEAD;
                case "slot.armor.chest" -> EquipmentSlot.CHEST;
                case "slot.armor.legs" -> EquipmentSlot.LEGS;
                case "slot.armor.feet" -> EquipmentSlot.FEET;
                default -> throw new AssertionError("Unsupported armor slot: " + entry.wearableSlot());
            };
            helper.assertTrue(armor.getEquipmentSlot() == expectedSlot,
                "Wrong equipment slot for " + entry.id() + ": " + armor.getEquipmentSlot());
            helper.assertTrue(armor.getDefense() == entry.wearableProtection(),
                "Wrong protection for " + entry.id() + ": " + armor.getDefense());
            helper.assertTrue(new ItemStack(armor).getMaxDamage() == entry.durability(),
                "Wrong durability for " + entry.id() + ": " + new ItemStack(armor).getMaxDamage());
            helper.assertTrue(new ItemStack(armor).getMaxStackSize() == 1,
                "Armor must be single-stack: " + entry.id());
            checked++;
        }
        helper.assertTrue(nonArmorWearables.isEmpty(),
            "Wearables not registered as ArmorItems: " + nonArmorWearables);
        helper.assertTrue(brokenBlockMappings.isEmpty(),
            "Wearable blocks do not resolve back to their ArmorItem: " + brokenBlockMappings);
        helper.assertTrue(checked == 17, "Expected 17 armor wearables, checked " + checked);
        helper.succeed();
    }

    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", timeoutTicks = 40)
    public static void bedrockBackpacksRemainOffhandItems(GameTestHelper helper) {
        int checked = 0;
        for (ContentCatalog.Entry entry : ContentCatalog.bundled().items()) {
            if (!entry.isOffhandWearable()) continue;
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("corecraft", entry.id()));
            helper.assertTrue(!(item instanceof ArmorItem),
                "Offhand backpack must not be registered as armor: " + entry.id());
            helper.assertTrue(new ItemStack(item).getMaxStackSize() == entry.maxStackSize(),
                "Backpack stack size differs from source: " + entry.id());
            checked++;
        }
        helper.assertTrue(checked == 17, "Expected 17 offhand backpacks, checked " + checked);
        helper.succeed();
    }
}
