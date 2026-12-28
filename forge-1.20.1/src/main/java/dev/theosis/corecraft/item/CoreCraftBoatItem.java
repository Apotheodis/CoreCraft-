package dev.theosis.corecraft.item;

import java.util.Objects;
import java.util.function.Function;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

/** Places a registered Core Craft boat or chest boat using vanilla placement checks. */
public final class CoreCraftBoatItem extends Item {
    private final Function<Level, ? extends Boat> boatFactory;

    public CoreCraftBoatItem(Properties properties, Function<Level, ? extends Boat> boatFactory) {
        super(properties);
        this.boatFactory = Objects.requireNonNull(boatFactory, "boatFactory");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        HitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResultHolder.pass(stack);
        }

        Boat boat = boatFactory.apply(level);
        boat.setPos(hit.getLocation().x, hit.getLocation().y, hit.getLocation().z);
        boat.setYRot(player.getYRot());
        boat.setVariant(Boat.Type.OAK);
        if (!level.noCollision(boat, boat.getBoundingBox().inflate(-0.1D))) {
            return InteractionResultHolder.pass(stack);
        }

        if (!level.isClientSide) {
            level.addFreshEntity(boat);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            player.awardStat(Stats.ITEM_USED.get(this));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
