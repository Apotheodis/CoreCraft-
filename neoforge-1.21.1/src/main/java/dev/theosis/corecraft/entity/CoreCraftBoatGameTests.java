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
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 80)
    public static void coreCraftBoatsCarryPassengersAndPersistChestInventory(GameTestHelper helper) {
        Level level = helper.getLevel();
        CoreCraftBoat boat = new CoreCraftBoat(EntityRegistry.CACTUS_BOAT.get(), level);
        boat.setPos(1.5D, 2.0D, 1.5D);
        helper.assertTrue(level.addFreshEntity(boat), "Core Craft boat must spawn in the GameTest world");

        var passenger = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
        helper.assertTrue(passenger != null, "a vanilla passenger entity must be created");
        if (passenger != null) {
            passenger.setPos(1.5D, 2.0D, 1.5D);
            helper.assertTrue(level.addFreshEntity(passenger), "passenger must spawn in the GameTest world");
            boolean mounted = passenger.startRiding(boat);
            helper.assertTrue(mounted && boat.getPassengers().contains(passenger),
                "Core Craft boats must accept a passenger through vanilla riding behavior");
            passenger.stopRiding();
        }

        var secondPassenger = net.minecraft.world.entity.EntityType.COW.create(level);
        helper.assertTrue(secondPassenger != null, "a second vanilla passenger entity must be created");
        if (secondPassenger != null) {
            secondPassenger.setPos(1.5D, 2.0D, 1.5D);
            helper.assertTrue(level.addFreshEntity(secondPassenger), "second passenger must spawn in the GameTest world");
            boolean secondMounted = secondPassenger.startRiding(boat);
            helper.assertTrue(secondMounted && boat.getPassengers().size() == 2,
                "Core Craft boats must retain vanilla two-passenger capacity");
            secondPassenger.stopRiding();
        }

        CoreCraftChestBoat chestBoat = new CoreCraftChestBoat(EntityRegistry.CACTUS_CHEST_BOAT.get(), level);
        chestBoat.setPos(4.5D, 2.0D, 1.5D);
        helper.assertTrue(level.addFreshEntity(chestBoat), "Core Craft chest boat must spawn in the GameTest world");
        chestBoat.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));

        net.minecraft.nbt.CompoundTag saved = chestBoat.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        CoreCraftChestBoat restored = new CoreCraftChestBoat(EntityRegistry.CACTUS_CHEST_BOAT.get(), level);
        restored.load(saved);
        helper.assertTrue(restored.getContainerSize() == 27,
            "restored Core Craft chest boat must retain its 27-slot container");
        helper.assertTrue(restored.getItem(0).is(net.minecraft.world.item.Items.DIAMOND)
                && restored.getItem(0).getCount() == 3,
            "chest boat inventory contents must survive entity NBT save and load");
        helper.succeed();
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
