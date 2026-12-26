package dev.theosis.corecraft;

import dev.theosis.corecraft.registry.ModRegistries;
import net.neoforged.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(CoreCraftMod.MODID)
public class CoreCraftMod {
    public static final String MODID = "corecraft";
    public static final Logger LOGGER = LogManager.getLogger();

    public CoreCraftMod(net.neoforged.bus.api.IEventBus modBus) {
        LOGGER.info("Core Craft (NeoForge) port initializing");
        ModRegistries.register(modBus);
    }
}
