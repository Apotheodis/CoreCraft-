package dev.theosis.corecraft.entity;

import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Runtime checks for Core Craft boat registrations and their item identities. */
@GameTestHolder("corecraft")
public final class CoreCraftBoatGameTests {
    private CoreCraftBoatGameTests() {}

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.tryParse("corecraft:" + id));
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void coreCraftBoatsKeepItemIdentityAndChestInventory(GameTestHelper helper) {
        Level level = helper.getLevel();
        CoreCraftBoat[] boats = {
            new CoreCraftBoat(EntityRegistry.CACTUS_BOAT.get(), level),
            new CoreCraftBoat(EntityRegistry.END_SPIRE_BOAT.get(), level),
            new CoreCraftBoat(EntityRegistry.PALM_BOAT.get(), level),
            new CoreCraftBoat(EntityRegistry.UMBRAL_END_SPIRE_BOAT.get(), level)
        };
        String[] boatIds = {"cactus_boat", "end_spire_boat", "palm_boat", "umbral_end_spire_boat"};
        for (int i = 0; i < boats.length; i++) {
            Item expected = item(boatIds[i]);
            helper.assertTrue(expected != Items.AIR, "registered boat item exists: " + boatIds[i]);
            helper.assertTrue(boats[i].getDropItem() == expected,
                "boat drops its matching Core Craft item: " + boatIds[i]);
            helper.assertTrue(boats[i].getPickResult().is(expected),
                "pick-block returns its matching Core Craft item: " + boatIds[i]);
        }

        CoreCraftChestBoat[] chestBoats = {
            new CoreCraftChestBoat(EntityRegistry.CACTUS_CHEST_BOAT.get(), level),
            new CoreCraftChestBoat(EntityRegistry.END_SPIRE_CHEST_BOAT.get(), level),
            new CoreCraftChestBoat(EntityRegistry.PALM_CHEST_BOAT.get(), level),
            new CoreCraftChestBoat(EntityRegistry.UMBRAL_END_SPIRE_CHEST_BOAT.get(), level)
        };
        String[] chestBoatIds = {
            "cactus_chest_boat", "end_spire_chest_boat", "palm_chest_boat", "umbral_end_spire_chest_boat"
        };
        for (int i = 0; i < chestBoats.length; i++) {
            Item expected = item(chestBoatIds[i]);
            helper.assertTrue(expected != Items.AIR, "registered chest-boat item exists: " + chestBoatIds[i]);
            helper.assertTrue(chestBoats[i].getContainerSize() == 27,
                "chest boat keeps the vanilla 27-slot inventory: " + chestBoatIds[i]);
            helper.assertTrue(chestBoats[i].getDropItem() == expected,
                "chest boat drops its matching Core Craft item: " + chestBoatIds[i]);
            helper.assertTrue(chestBoats[i].getPickResult().is(expected),
                "chest-boat pick-block returns its matching Core Craft item: " + chestBoatIds[i]);
        }
        helper.succeed();
    }
}
