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
                    .icon(() -> new ItemStack(BlockRegistryStub.ACACIA_CANDLE_STAND_ITEM.get()))
                    .displayItems((params, output) -> {
                        // Auto-populate from registry in full gen
                        output.accept(BlockRegistryStub.ACACIA_CANDLE_STAND_ITEM.get());
                    })
                    .build());
}
