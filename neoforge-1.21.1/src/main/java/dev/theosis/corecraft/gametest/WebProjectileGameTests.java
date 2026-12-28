package dev.theosis.corecraft.gametest;

import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;

/** Runtime regression tests for source web projectile collision behavior. */
@GameTestHolder("corecraft")
public final class WebProjectileGameTests {
    private WebProjectileGameTests() {}

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void webProjectileIsRemovedByEntityWithoutDamage(GameTestHelper helper) {
        var owner = helper.spawn(EntityType.ZOMBIE, new Vec3(1.5D, 2.5D, 1.5D));
        owner.setNoAi(true);
        owner.setNoGravity(true);
        // Use a passive, non-burning target so daylight fire cannot masquerade as projectile damage.
        var target = helper.spawn(EntityType.COW, new Vec3(4.5D, 2.5D, 1.5D));
        target.setNoAi(true);
        target.setNoGravity(true);

        var projectile = helper.spawn(EntityRegistry.WEB_PROJECTILE.get(), new Vec3(1.5D, 2.5D, 1.5D));
        projectile.setOwner(owner);
        projectile.setDeltaMovement(1.5D, 0.0D, 0.0D);
        float initialHealth = target.getHealth();

        helper.runAfterDelay(6, () -> {
            helper.assertTrue(!projectile.isAlive(), "web projectile must be removed after entity contact");
            helper.assertTrue(Math.abs(target.getHealth() - initialHealth) < 0.001F,
                "web projectile entity contact must not deal damage");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void webProjectileSticksToBlocks(GameTestHelper helper) {
        for (int y = 1; y <= 3; y++) {
            helper.setBlock(3, y, 1, Blocks.STONE);
        }
        var owner = helper.spawn(EntityType.ZOMBIE, new Vec3(1.5D, 2.5D, 1.5D));
        owner.setNoAi(true);
        owner.setNoGravity(true);

        var projectile = helper.spawn(EntityRegistry.WEB_PROJECTILE.get(), new Vec3(1.5D, 2.5D, 1.5D));
        projectile.setOwner(owner);
        projectile.setDeltaMovement(1.5D, 0.0D, 0.0D);

        helper.runAfterDelay(8, () -> {
            helper.assertTrue(projectile.isAlive(), "web projectile must remain after block contact");
            helper.assertTrue(projectile.getDeltaMovement().lengthSqr() < 1.0E-6D,
                "stuck web projectile must stop moving");
            helper.assertTrue(projectile.isNoGravity(),
                "stuck web projectile must ignore gravity during its source shake interval");
            helper.succeed();
        });
    }
}
