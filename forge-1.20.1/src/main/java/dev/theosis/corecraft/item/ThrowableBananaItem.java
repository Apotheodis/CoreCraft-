package dev.theosis.corecraft.item;

import dev.theosis.corecraft.entity.BananaProjectile;
import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Core Craft banana remains edible when used normally. Sneaking while using it
 * throws the source-mapped banana projectile instead.
 */
public final class ThrowableBananaItem extends Item {
    public ThrowableBananaItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) {
            return super.use(level, player, hand);
        }

        // Client predicts the accepted throw; the server creates the authoritative entity.
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(level instanceof ServerLevel server)) {
            return InteractionResultHolder.pass(stack);
        }

        BananaProjectile projectile = EntityRegistry.THROWN_BANANA.get().create(server);
        if (projectile == null) {
            return InteractionResultHolder.pass(stack);
        }

        projectile.launchFrom(player);
        if (!server.addFreshEntity(projectile)) {
            return InteractionResultHolder.pass(stack);
        }

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, false);
    }
}
