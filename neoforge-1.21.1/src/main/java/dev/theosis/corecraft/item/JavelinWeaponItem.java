package dev.theosis.corecraft.item;

import dev.theosis.corecraft.entity.JavelinProjectile;
import dev.theosis.corecraft.registry.EntityRegistry;
import dev.theosis.corecraft.systems.WeaponRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Throwable material javelin. A charged normal release throws the matching
 * source projectile; a charged sneaking release preserves the existing lunge
 * secondary attack inherited from CoreCraftWeaponItem.
 */
public final class JavelinWeaponItem extends CoreCraftWeaponItem {
    private final String itemId;

    public JavelinWeaponItem(Properties properties, WeaponRules.Archetype archetype, double attackDamage, String itemId) {
        super(properties, archetype, attackDamage);
        if (itemId == null || !itemId.endsWith("_javelin")) {
            throw new IllegalArgumentException("Expected a Core Craft javelin item id");
        }
        this.itemId = itemId;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) {
            return;
        }

        // Preserve the existing charged lunge as the alternate javelin action.
        if (player.isShiftKeyDown()) {
            super.releaseUsing(stack, level, entity, timeLeft);
            return;
        }

        int heldTicks = WeaponRules.heldTicks(this.getUseDuration(stack, entity), timeLeft);
        if (!WeaponRules.charged(heldTicks) || player.getCooldowns().isOnCooldown(this)
            || !(level instanceof ServerLevel server)) {
            return;
        }

        JavelinProjectile projectile = EntityRegistry.javelinType(this.itemId).create(server);
        if (projectile == null) {
            return;
        }
        projectile.launchFrom(player);
        if (!server.addFreshEntity(projectile)) {
            return;
        }

        player.getCooldowns().addCooldown(this, WeaponRules.COOLDOWN_TICKS);
        if (!player.getAbilities().instabuild) {
            EquipmentSlot usedSlot = player.getUsedItemHand() == InteractionHand.MAIN_HAND
                ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
            stack.hurtAndBreak(1, player, usedSlot);
        }
    }
}
