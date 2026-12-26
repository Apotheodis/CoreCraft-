package dev.theosis.corecraft.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "corecraft");

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CORECRAFT = TABS.register("corecraft",
        () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.corecraft"))
            .icon(() -> new ItemStack(BlockRegistry.ACACIA_CANDLE_STAND_ITEM.get()))
            .displayItems((params, output) -> BlockRegistry.ITEMS.getEntries().forEach(item -> output.accept(item.get())))
            .build());

    private ModCreativeTabs() {}
}
