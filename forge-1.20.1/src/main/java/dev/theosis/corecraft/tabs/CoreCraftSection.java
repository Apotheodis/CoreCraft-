package dev.theosis.corecraft.tabs;

import dev.theosis.corecraft.registry.BlockRegistry;
import net.mcexpanded.fancytabsections.Section.SectionColored;
import net.mcexpanded.fancytabsections.creativetab.ConglomerateOfItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.RegistryObject;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class CoreCraftSection extends SectionColored {
    public static final ResourceLocation ID = new ResourceLocation("corecraft", "main");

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
        for (RegistryObject<Item> item : BlockRegistry.ITEMS.getEntries()) {
            // Fancy Tab Sections resolves suppliers after registry binding; don't dereference here.
            items.add(() -> item.get().getDefaultInstance());
        }
        return items;
    }
}
