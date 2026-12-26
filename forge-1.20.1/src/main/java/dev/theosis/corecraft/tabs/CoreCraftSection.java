package dev.theosis.corecraft.tabs;

import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.creativetab.ConglomerateOfItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Example Fancy Tab Section for Core Craft content.
 * Requires fancytabsections on the classpath (add the JAR to libs/ and declare in build.gradle).
 */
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
        // Return a representative item once registry is populated
        return ItemStack.EMPTY;
    }

    @Override
    public ConglomerateOfItems items() {
        // Populate with BlockRegistry / ItemRegistry entries
        return new ConglomerateOfItems();
    }
}
