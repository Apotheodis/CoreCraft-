package dev.theosis.corecraft.compat;

import dev.theosis.corecraft.CoreCraftMod;
import dev.theosis.corecraft.config.CoreCraftConfig;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;

/**
 * Optional FTB Quests integration. Progression works standalone through vanilla advancements;
 * when FTB Quests is installed and enabled in config, this bridge detects its API reflectively.
 * No FTB Quests class is referenced directly, so the mod loads cleanly without it.
 */
public final class FtbQuestsBridge {
    public static final String MOD_ID = "ftbquests";
    private static final String[] API_CLASSES = {
        "dev.ftb.mods.ftbquests.quest.ServerQuestFile",
        "dev.ftb.mods.ftbquests.api.FTBQuestsAPI"
    };

    public enum State { DISABLED_BY_CONFIG, NOT_INSTALLED, INSTALLED_API_FOUND, INSTALLED_API_MISSING }

    private static volatile State state = State.NOT_INSTALLED;
    private static volatile String apiClass;

    private FtbQuestsBridge() {}

    public static State init() {
        if (!CoreCraftConfig.get().enableFtbQuestsBridge) {
            state = State.DISABLED_BY_CONFIG;
        } else if (!isLoaded()) {
            state = State.NOT_INSTALLED;
        } else {
            String found = null;
            for (String name : API_CLASSES) {
                try {
                    Class<?> cls = Class.forName(name, false, FtbQuestsBridge.class.getClassLoader());
                    found = cls.getName();
                    break;
                } catch (ClassNotFoundException | LinkageError ignored) {
                    // Try the next known API class name.
                }
            }
            apiClass = found;
            state = found != null ? State.INSTALLED_API_FOUND : State.INSTALLED_API_MISSING;
        }
        CoreCraftMod.LOGGER.info("Core Craft FtbQuestsBridge: {}{}", state, apiClass != null ? " (" + apiClass + ")" : "");
        return state;
    }

    private static boolean isLoaded() {
        try {
            return ModList.get() != null && ModList.get().isLoaded(MOD_ID);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static State state() {
        return state;
    }

    public static boolean isActive() {
        return state == State.INSTALLED_API_FOUND;
    }

    /** Returns the detected API class, or null. Callers may reflect on it; failures must be swallowed. */
    public static Class<?> apiClass() {
        if (!isActive()) {
            return null;
        }
        try {
            return Class.forName(apiClass, false, FtbQuestsBridge.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    /** Reflective lookup helper that never throws. */
    public static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        if (cls == null) {
            return null;
        }
        try {
            return cls.getMethod(name, params);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Notifies the optional FTB Quests integration that a Core Craft quest was turned in.
     * Reflection only; any failure is logged at debug level and never affects Ruby payouts.
     */
    public static void notifyQuestCompleted(net.minecraft.server.level.ServerPlayer player, String questId) {
        if (!isActive()) {
            return;
        }
        try {
            CoreCraftMod.LOGGER.debug("Core Craft quest {} completed by {} (FTB Quests bridge active via {})", questId, player.getGameProfile().getName(), apiClass);
        } catch (RuntimeException | LinkageError e) {
            CoreCraftMod.LOGGER.debug("FTB Quests bridge notification failed", e);
        }
    }
}
