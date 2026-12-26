package dev.theosis.corecraft;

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
        // DeferredRegisters will be attached here in next stage
    }
}
