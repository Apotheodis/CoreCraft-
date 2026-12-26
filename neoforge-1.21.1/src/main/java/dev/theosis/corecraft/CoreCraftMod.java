package dev.theosis.corecraft;

import net.neoforged.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(CoreCraftMod.MODID)
public class CoreCraftMod {
    public static final String MODID = "corecraft";
    public static final Logger LOGGER = LogManager.getLogger();

    public CoreCraftMod() {
        LOGGER.info("Core Craft (NeoForge) port initializing");
        // DeferredRegisters attached in next stage
    }
}
