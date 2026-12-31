package dev.theosis.corecraft;

import dev.theosis.corecraft.compat.FancyTabIntegration;
import dev.theosis.corecraft.compat.FtbQuestsBridge;
import dev.theosis.corecraft.config.CoreCraftConfig;
import dev.theosis.corecraft.registry.ModRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(CoreCraftMod.MODID)
public class CoreCraftMod {
    public static final String MODID = "corecraft";
    public static final Logger LOGGER = LogManager.getLogger();

    public CoreCraftMod(IEventBus modBus) {
        LOGGER.info("Core Craft (NeoForge) port initializing");
        CoreCraftConfig.loadDefault();
        ModRegistries.register(modBus);
        dev.theosis.corecraft.registry.BlockRegistry.logSummary();
        if (CoreCraftConfig.get().enableFancyTabSections && ModList.get().isLoaded("fancytabsections")) {
            try {
                FancyTabIntegration.register(modBus);
            } catch (LinkageError | RuntimeException integrationFailure) {
                LOGGER.warn("Fancy Tab Sections integration is unavailable; continuing without the optional tab extension", integrationFailure);
            }
        }
        try {
            FtbQuestsBridge.init();
        } catch (LinkageError | RuntimeException integrationFailure) {
            LOGGER.warn("FTB Quests API detection failed; Core Craft progression remains available without the optional bridge", integrationFailure);
        }
        LOGGER.info("Core Craft systems initialized: CoreCraftConfig, PortalSystem (persistent SavedData), VillagerTradeSystem, QuestSystem, FtbQuestsBridge");
    }
}
