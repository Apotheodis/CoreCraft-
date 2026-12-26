package dev.theosis.corecraft;

import dev.theosis.corecraft.registry.ModRegistries;
import dev.theosis.corecraft.tabs.CoreCraftSection;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(CoreCraftMod.MODID)
public class CoreCraftMod {
    public static final String MODID = "corecraft";
    public static final Logger LOGGER = LogManager.getLogger();

    public CoreCraftMod(FMLJavaModLoadingContext context) {
        LOGGER.info("Core Craft port initializing");
        ModRegistries.register(context.getModEventBus());
        // Fancy Tab Sections registration (requires the mod on classpath)
        // FTS registration call would go here once API is linked
        // Example: SectionRegistry or equivalent from FTS
    }
}
