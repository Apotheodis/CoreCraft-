package dev.theosis.corecraft.gametest;

import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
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

        helper.runAfterDelay(45, () -> {
            helper.assertTrue(soldier.isShieldBlocking(), "melee soldier with offhand shield must enter timed blocking");
            double blockingSpeed = soldier.getAttributeValue(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(Math.abs(blockingSpeed - 0.115D) < 0.002D,
                "shield block must apply the source movement-speed reduction");

            Arrow arrow = new Arrow(soldier.level(), attacker);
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
        });
    }
}
