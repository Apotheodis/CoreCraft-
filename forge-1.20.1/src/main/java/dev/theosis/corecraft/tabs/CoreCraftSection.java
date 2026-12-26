package dev.theosis.corecraft.tabs;

import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.creativetab.ConglomerateOfItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public class CoreCraftSection implements Section<CoreCraftSection> {
    public static final ResourceLocation ID = new ResourceLocation("corecraft", "main");

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public Component title() {
        return Component.translatable("itemGroup.corecraft");
    }

    @Override
    public ItemStack icon() {
        return ItemStack.EMPTY; // set to a real item after full registry gen
    }

    @Override
    public ConglomerateOfItems items() {
        ConglomerateOfItems items = new ConglomerateOfItems();
        // items.add(BlockRegistry.ACACIA_CANDLE_STAND_ITEM.get());
        // Loop over full registry once generated
        return items;
    }
}
