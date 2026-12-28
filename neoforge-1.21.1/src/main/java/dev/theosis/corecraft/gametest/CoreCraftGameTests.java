package dev.theosis.corecraft.gametest;

import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * Runtime regression tests for the source-mapped Ender Bat and purple orb.
 * CI executes these in a real Forge client through MC-Runtime-Test.
 */
@GameTestHolder("corecraft")
public final class CoreCraftGameTests {
    private CoreCraftGameTests() {}

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 80)
    public static void enderBatAcquiresItsSourceTarget(GameTestHelper helper) {
        var bat = helper.spawn(EntityRegistry.ENDER_BAT.get(), new Vec3(1.5D, 1.0D, 1.5D));
        bat.setNoAi(false);
        WanderingTrader target = helper.spawn(EntityType.WANDERING_TRADER, new Vec3(5.5D, 1.0D, 1.5D));
        target.setNoAi(true);
        target.setNoGravity(true);

        helper.assertTrue(bat.isNoGravity(), "Ender Bat must remain gravity-free");
        helper.assertTrue(Math.abs(bat.getMaxHealth() - 10.0F) < 0.001F, "Ender Bat health must match source");
        helper.assertTrue(Math.abs(bat.getAttributeValue(Attributes.FLYING_SPEED) - 0.35D) < 0.001D,
            "Ender Bat flying speed must match source");
        helper.runAfterDelay(15, () -> {
            helper.assertTrue(bat.getTarget() == target, "Ender Bat must acquire wandering traders");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 80)
    public static void enderBatOrbPassesThroughBlocksAndHitsEntities(GameTestHelper helper) {
        for (int y = 1; y <= 3; y++) {
            helper.setBlock(3, y, 1, Blocks.STONE);
        }

        var owner = helper.spawn(EntityRegistry.ENDER_BAT.get(), new Vec3(1.5D, 1.0D, 1.5D));
        owner.setNoAi(true);
        owner.setNoGravity(true);

        Zombie target = helper.spawn(EntityType.ZOMBIE, new Vec3(5.5D, 1.0D, 1.5D));
        target.setNoAi(true);
        target.setNoGravity(true);
        // Isolate projectile base damage from the Zombie's default armor attribute.
        target.getAttribute(Attributes.ARMOR).setBaseValue(0.0D);

        var orb = helper.spawn(EntityRegistry.ENDER_BAT_PROJECTILE.get(), new Vec3(1.5D, 2.0D, 1.5D));
        orb.setOwner(owner);
        orb.setDeltaMovement(1.0D, 0.0D, 0.0D);

        float initialHealth = target.getHealth();
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(!orb.isAlive(), "Ender Bat orb should be removed after entity impact");
            helper.assertTrue(target.getHealth() < initialHealth,
                "Ender Bat orb must hit entities beyond a solid block");
            helper.assertTrue(target.getHealth() <= initialHealth - 11.9F,
                "Ender Bat orb must apply the source 12 damage");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 80)
    public static void enderBatChargesBeforeReleasingOrb(GameTestHelper helper) {
        var bat = helper.spawn(EntityRegistry.ENDER_BAT.get(), new Vec3(1.5D, 1.0D, 1.5D));
        Zombie target = helper.spawn(EntityType.ZOMBIE, new Vec3(6.5D, 1.0D, 1.5D));
        target.setNoAi(true);
        target.setNoGravity(true);

        bat.performRangedAttack(target, 1.0F);
        helper.assertTrue(bat.level().getEntitiesOfClass(
            dev.theosis.corecraft.entity.EnderBatProjectile.class,
            bat.getBoundingBox().inflate(32.0D)
        ).isEmpty(), "Ender Bat must not release its orb at charge start");

        helper.runAfterDelay(19, () -> {
            helper.assertTrue(bat.level().getEntitiesOfClass(
                dev.theosis.corecraft.entity.EnderBatProjectile.class,
                bat.getBoundingBox().inflate(32.0D)
            ).isEmpty(), "Ender Bat must hold the orb until the one-second source cue");
            helper.runAfterDelay(3, () -> {
                helper.assertTrue(!bat.level().getEntitiesOfClass(
                    dev.theosis.corecraft.entity.EnderBatProjectile.class,
                    bat.getBoundingBox().inflate(32.0D)
                ).isEmpty(), "Ender Bat must release its orb after the source charge cue");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void enderBatEntersDeadGroupAtOneHealth(GameTestHelper helper) {
        var bat = helper.spawn(EntityRegistry.ENDER_BAT.get(), new Vec3(1.5D, 1.0D, 1.5D));
        bat.setHealth(2.0F);

        boolean fallAccepted = bat.hurt(bat.damageSources().fall(), 3.0F);
        helper.assertTrue(!fallAccepted, "source alive group must suppress fall damage");
        helper.assertTrue(Math.abs(bat.getHealth() - 2.0F) < 0.001F,
            "fall damage must not change Ender Bat health");
        boolean accepted = bat.hurt(bat.damageSources().generic(), 50.0F);
        helper.assertTrue(accepted, "Ender Bat must accept an overkill hit while clamping health at the source minimum");
        helper.assertTrue(bat.isAlive(), "source dead group keeps the Ender Bat alive during its disappearance timer");
        helper.assertTrue(Math.abs(bat.getHealth() - 1.0F) < 0.001F,
            "source dead group preserves the one-health minimum instead of invoking vanilla death");
        helper.assertTrue(bat.isNoAi(), "dead group must stop the living AI goals");
        helper.assertTrue(!bat.isNoGravity(), "dead group must restore normal gravity");
        boolean furtherDamageAccepted = bat.hurt(bat.damageSources().generic(), 1.0F);
        helper.assertTrue(!furtherDamageAccepted, "dead group must reject further damage");
        helper.assertTrue(Math.abs(bat.getHealth() - 1.0F) < 0.001F,
            "suppressed damage must not reduce the dead-group health");
        helper.runAfterDelay(19, () -> {
            helper.assertTrue(bat.isAlive(), "Ender Bat remains present until its one-second source timer expires");
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(!bat.isAlive(), "Ender Bat must be silently removed after the one-second source timer");
                helper.succeed();
            });
        });
    }
}
