package dev.theosis.corecraft;

import dev.theosis.corecraft.compat.FancyTabIntegration;
import dev.theosis.corecraft.compat.FtbQuestsBridge;
import dev.theosis.corecraft.config.CoreCraftConfig;
import dev.theosis.corecraft.entity.BedrockDamageSensorEvents;
import dev.theosis.corecraft.registry.ModRegistries;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModList;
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
        CoreCraftConfig.loadDefault();
        ModRegistries.register(context.getModEventBus());
        MinecraftForge.EVENT_BUS.register(new BedrockDamageSensorEvents());
        dev.theosis.corecraft.registry.BlockRegistry.logSummary();
        if (CoreCraftConfig.get().enableFancyTabSections && ModList.get().isLoaded("fancytabsections")) {
            FancyTabIntegration.register(context.getModEventBus());
        }
        FtbQuestsBridge.init();
        LOGGER.info("Core Craft systems initialized: CoreCraftConfig, PortalSystem (persistent SavedData), VillagerTradeSystem, QuestSystem, FtbQuestsBridge");
    }
}
