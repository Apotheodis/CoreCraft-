package dev.theosis.corecraft;

import dev.theosis.corecraft.compat.FancyTabIntegration;
import dev.theosis.corecraft.compat.FtbQuestsBridge;
import dev.theosis.corecraft.config.CoreCraftConfig;
import dev.theosis.corecraft.entity.BedrockDamageSensorEvents;
import dev.theosis.corecraft.registry.ModRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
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
        NeoForge.EVENT_BUS.register(new BedrockDamageSensorEvents());
        dev.theosis.corecraft.registry.BlockRegistry.logSummary();
        if (CoreCraftConfig.get().enableFancyTabSections && ModList.get().isLoaded("fancytabsections")) {
            FancyTabIntegration.register(modBus);
        }
        FtbQuestsBridge.init();
        LOGGER.info("Core Craft systems initialized: CoreCraftConfig, PortalSystem (persistent SavedData), VillagerTradeSystem, QuestSystem, FtbQuestsBridge");
    }
}
