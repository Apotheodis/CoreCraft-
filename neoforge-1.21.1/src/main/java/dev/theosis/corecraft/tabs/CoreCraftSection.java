package dev.theosis.corecraft.tabs;

import dev.theosis.corecraft.registry.BlockRegistry;
import net.mcexpanded.fancytabsections.Section.SectionColored;
import net.mcexpanded.fancytabsections.creativetab.ConglomerateOfItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class CoreCraftSection extends SectionColored {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("corecraft", "main");

    public CoreCraftSection() {
        super(
            ID,
            Component.translatable("itemGroup.corecraft.section"),
            0xFF2F5D50,
            0xFF1B332C,
            buildItems()
        );
    }

    private static ConglomerateOfItems buildItems() {
        ConglomerateOfItems items = ConglomerateOfItems.create();
        for (var item : BlockRegistry.ITEMS.getEntries()) {
            // DeferredHolder values are not bound during mod construction. Resolve only when the section is populated.
            items.add(() -> item.get().getDefaultInstance());
        }
        return items;
    }
}
