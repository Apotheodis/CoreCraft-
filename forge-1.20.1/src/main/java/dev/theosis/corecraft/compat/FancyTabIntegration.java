package dev.theosis.corecraft.compat;

import dev.theosis.corecraft.registry.BlockRegistry;
import dev.theosis.corecraft.registry.ModCreativeTabs;
import dev.theosis.corecraft.tabs.CoreCraftSection;
import net.mcexpanded.fancytabsections.FancyTabSections;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Isolated Fancy Tab Sections hook. Loaded only when that mod is present,
 * so a missing optional dependency cannot crash startup.
 */
public final class FancyTabIntegration {
    private FancyTabIntegration() {}

    public static void register(IEventBus bus) {
        FancyTabSections.addSection(ModCreativeTabs.CORECRAFT.getId(), new CoreCraftSection());
    }
}
