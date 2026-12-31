package dev.theosis.corecraft.registry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

/** Armor-slot wearable that also preserves its Bedrock source block placement behavior. */
public final class CoreCraftWearableBlockArmorItem extends ArmorItem {
    private final Block block;

    public CoreCraftWearableBlockArmorItem(
        Holder<ArmorMaterial> material, Type type, Item.Properties properties, Block block
    ) {
        super(material, type, properties);
        if (block == null) throw new IllegalArgumentException("Wearable block item requires its source block");
        this.block = block;
        Item.BY_BLOCK.put(block, this);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        BlockPlaceContext placement = new BlockPlaceContext(context);
        if (!placement.canPlace()) return InteractionResult.FAIL;

        BlockState state = block.getStateForPlacement(placement);
        if (state == null) return InteractionResult.FAIL;

        Level level = context.getLevel();
        BlockPos pos = placement.getClickedPos();
        if (!state.canSurvive(level, pos) || !level.setBlock(pos, state, 11)) {
            return InteractionResult.FAIL;
        }

        ItemStack stack = context.getItemInHand();
        Player player = context.getPlayer();
        BlockItem.updateCustomBlockEntityTag(level, player, pos, stack);

        BlockState placedState = level.getBlockState(pos);
        placedState.getBlock().setPlacedBy(level, pos, placedState, player, stack);
        SoundType sound = placedState.getSoundType(level, pos, player);
        level.playSound(player, pos, sound.getPlaceSound(), SoundSource.BLOCKS,
            (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);

        if (player == null || !player.getAbilities().instabuild) stack.shrink(1);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
