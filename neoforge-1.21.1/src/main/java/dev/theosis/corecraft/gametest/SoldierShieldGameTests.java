package dev.theosis.corecraft.gametest;

import dev.theosis.corecraft.entity.AbstractSoldier;
import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;

/** In-game regression tests for the source swordsman shield cycle. */
@GameTestHolder("corecraft")
public final class SoldierShieldGameTests {
    private SoldierShieldGameTests() {}

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 100)
    public static void swordsmanUsesTimedShieldAndAxeCounter(GameTestHelper helper) {
        var soldier = helper.spawn(EntityRegistry.ADVANCED_ARCTIC_SOLDIER.get(), new Vec3(1.5D, 1.0D, 1.5D));
        var attacker = helper.spawn(EntityType.ZOMBIE, new Vec3(5.5D, 1.0D, 1.5D));

        // Keep both entities stationary so the randomized 20–40 tick shield delay
        // and the subsequent axe counter can be exercised deterministically.
        soldier.setNoAi(true);
        attacker.setNoAi(true);
        attacker.setNoGravity(true);
        soldier.setItemSlot(EquipmentSlot.MAINHAND, Items.IRON_SWORD.getDefaultInstance());
        soldier.setItemSlot(EquipmentSlot.OFFHAND, Items.SHIELD.getDefaultInstance());
        soldier.setTarget(attacker);

        awaitShieldBlock(helper, soldier, attacker, 0);
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 100)
    public static void bedrockEquipUsesActiveShareablesAndSourcePriority(GameTestHelper helper) {
        var soldier = helper.spawn(EntityRegistry.ADVANCED_ARCTIC_SOLDIER.get(), new Vec3(1.5D, 1.0D, 1.5D));
        soldier.setNoAi(true);
        // Freeze this isolated equipment test in place; it does not exercise gravity or navigation.
        soldier.setNoGravity(true);

        ItemEntity pickaxeDrop = spawnEquipmentDrop(helper, 2.5D, Items.IRON_PICKAXE);
        ItemEntity swordDrop = spawnEquipmentDrop(helper, 3.0D, Items.IRON_SWORD);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(soldier.getMainHandItem().is(Items.IRON_SWORD),
                "unarmed source soldier must equip an exact shareables weapon");
            helper.assertTrue(soldier.getBedrockEquipmentRole().equals("swordsman"),
                "equipping a melee weapon must switch out of the no_weapon source group");
            helper.assertTrue(pickaxeDrop.isAlive() && pickaxeDrop.getItem().is(Items.IRON_PICKAXE),
                "an unlisted pickaxe must not be equipped or consumed");

            ItemEntity shieldDrop = spawnEquipmentDrop(helper, 2.5D, new net.minecraft.world.item.ItemStack(Items.SHIELD, 2));
            ItemEntity diamondHelmetDrop = spawnEquipmentDrop(helper, 4.0D, Items.DIAMOND_HELMET);
            ItemEntity netheriteHelmetDrop = spawnEquipmentDrop(helper, 3.5D, Items.NETHERITE_HELMET);
            net.minecraft.world.item.Item mooseHelmet =
                net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.ResourceLocation.tryParse("corecraft:moose_antler_helmet"));
            helper.assertTrue(mooseHelmet != Items.AIR, "Core Craft antler helmet must be registered");
            ItemEntity mooseHelmetDrop = spawnEquipmentDrop(helper, 3.0D, mooseHelmet);
            helper.runAfterDelay(45, () -> {
                helper.assertTrue(soldier.getOffhandItem().is(Items.SHIELD),
                    "swordsman shareables must authorize an offhand shield");
                helper.assertTrue(shieldDrop.isAlive() && shieldDrop.getItem().getCount() == 1,
                    "max_amount=1 must leave the extra shield in the dropped stack");
                helper.assertTrue(soldier.getItemBySlot(EquipmentSlot.HEAD).is(mooseHelmet),
                    "custom cc: equipment must map to the corecraft Java item and honor its higher priority ("
                        + soldier.getBedrockEquipmentDebugState() + ")");
                helper.assertTrue(mooseHelmetDrop.isRemoved(),
                    "the selected custom helmet item entity must be consumed exactly once");
                helper.assertTrue(diamondHelmetDrop.isAlive() && diamondHelmetDrop.getItem().is(Items.DIAMOND_HELMET),
                    "a lower-ranked vanilla helmet must not replace the preferred custom helmet");
                helper.assertTrue(netheriteHelmetDrop.isAlive() && netheriteHelmetDrop.getItem().is(Items.NETHERITE_HELMET),
                    "a lower-ranked vanilla helmet must remain dropped when a preferred custom helmet is available");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 80)
    public static void archerShareablesDoNotAuthorizeShieldPickup(GameTestHelper helper) {
        var soldier = helper.spawn(EntityRegistry.ADVANCED_ARCTIC_SOLDIER.get(), new Vec3(1.5D, 1.0D, 1.5D));
        soldier.setNoAi(true);
        soldier.setNoGravity(true);
        soldier.setItemSlot(EquipmentSlot.MAINHAND, Items.BOW.getDefaultInstance());
        soldier.setBedrockEquipmentRole(Items.BOW.getDefaultInstance());
        ItemEntity shieldDrop = spawnEquipmentDrop(helper, 2.5D, Items.SHIELD);
        ItemEntity helmetDrop = spawnEquipmentDrop(helper, 3.0D, Items.NETHERITE_HELMET);
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(soldier.getBedrockEquipmentRole().equals("archer"),
                "a bow must select the archer shareables group");
            helper.assertTrue(soldier.getOffhandItem().isEmpty(),
                "archer shareables must not authorize a shield");
            helper.assertTrue(soldier.getItemBySlot(EquipmentSlot.HEAD).is(Items.NETHERITE_HELMET),
                "archer shareables still allow source-listed armor");
            helper.assertTrue(shieldDrop.isAlive() && shieldDrop.getItem().is(Items.SHIELD),
                "an archer must leave an unlisted shield untouched");
            helper.assertTrue(helmetDrop.isRemoved(),
                "the authorized helmet must be consumed after equipping");
            helper.succeed();
        });
    }

    private static ItemEntity spawnEquipmentDrop(GameTestHelper helper, double x, net.minecraft.world.item.Item item) {
        return spawnEquipmentDrop(helper, x, new net.minecraft.world.item.ItemStack(item));
    }

    private static ItemEntity spawnEquipmentDrop(GameTestHelper helper, double x, net.minecraft.world.item.ItemStack stack) {
        Vec3 position = helper.absoluteVec(new Vec3(x, 1.0D, 1.5D));
        ItemEntity drop = new ItemEntity(helper.getLevel(), position.x, position.y, position.z, stack);
        drop.setNoPickUpDelay();
        drop.setNoGravity(true);
        drop.setDeltaMovement(Vec3.ZERO);
        helper.getLevel().addFreshEntity(drop);
        return drop;
    }

    /** Polls through the source's randomized 1–2 second wind-up instead of assuming a fixed roll. */
    private static void awaitShieldBlock(
        GameTestHelper helper,
        AbstractSoldier soldier,
        Zombie attacker,
        int waitedTicks
    ) {
        if (soldier.isShieldBlocking()) {
            double blockingSpeed = soldier.getAttributeValue(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(Math.abs(blockingSpeed - 0.115D) < 0.002D,
                "shield block must apply the source movement-speed reduction");

            Arrow arrow = new Arrow(EntityType.ARROW, soldier.level());
            arrow.setOwner(attacker);
            arrow.setPos(soldier.getX() + 1.0D, soldier.getEyeY(), soldier.getZ());
            arrow.setDeltaMovement(-1.0D, 0.0D, 0.0D);
            float healthBeforeArrow = soldier.getHealth();
            boolean arrowAccepted = soldier.hurt(soldier.level().damageSources().arrow(arrow, attacker), 4.0F);
            helper.assertTrue(!arrowAccepted, "source-listed arrows must be reflected instead of damaging the soldier");
            helper.assertTrue(Math.abs(soldier.getHealth() - healthBeforeArrow) < 0.001F,
                "reflected arrows must not reduce soldier health");
            helper.assertTrue(arrow.getOwner() == soldier && arrow.getDeltaMovement().x > 0.0D,
                "reflected arrow must be reassigned to the soldier and reverse direction");

            attacker.setItemSlot(EquipmentSlot.MAINHAND, Items.DIAMOND_AXE.getDefaultInstance());
            boolean accepted = soldier.hurt(soldier.level().damageSources().mobAttack(attacker), 4.0F);
            helper.assertTrue(!accepted, "axe counter hit must be suppressed while breaking the shield stance");
            helper.assertTrue(!soldier.isShieldBlocking(), "axe attack must cancel the active shield stance");
            helper.assertTrue(soldier.getAttributeValue(Attributes.MOVEMENT_SPEED) > blockingSpeed,
                "axe counter must restore the soldier's original movement speed");
            helper.succeed();
            return;
        }

        if (waitedTicks >= 60) {
            helper.assertTrue(false, "soldier did not enter the shield stance within 60 ticks");
            return;
        }
        helper.runAfterDelay(1, () -> awaitShieldBlock(helper, soldier, attacker, waitedTicks + 1));
    }
}
