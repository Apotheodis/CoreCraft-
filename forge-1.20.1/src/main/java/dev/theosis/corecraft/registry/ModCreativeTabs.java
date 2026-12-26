package dev.theosis.corecraft.registry;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(ForgeRegistries.CREATIVE_MODE_TABS, "corecraft");

    public static final RegistryObject<CreativeModeTab> CORECRAFT = TABS.register("corecraft",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.corecraft"))
                    .icon(() -> ItemStack.EMPTY) // replace with a real item once registry is full
                    .displayItems((params, output) -> {
                        // Auto-populate: iterate BlockRegistry.ITEMS or a generated list
                        // BlockRegistry.ITEMS.getEntries().forEach(ro -> output.accept(ro.get()));
                    })
                    .build());
}
