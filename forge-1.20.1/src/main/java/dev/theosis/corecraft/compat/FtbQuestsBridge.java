package dev.theosis.corecraft.compat;

import dev.theosis.corecraft.CoreCraftMod;
import dev.theosis.corecraft.config.CoreCraftConfig;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;

/**
 * Optional FTB Quests integration. Core Craft progression remains authoritative;
 * explicitly mapped progress is mirrored through the documented FTB server command.
 * Internal API detection is diagnostic only; no FTB class is linked directly.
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
        // The bridge invokes the documented FTB Quests server command, not its
        // internal Java API. Read config at call time so /corecraft reload is respected.
        return CoreCraftConfig.get().enableFtbQuestsBridge && isLoaded();
    }

    /** Returns the detected API class, or null. Callers may reflect on it; failures must be swallowed. */
    public static Class<?> apiClass() {
        if (!isActive() || apiClass == null) {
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
     * Mirrors a completed Core Craft quest into an explicitly mapped FTB Quests quest.
     *
     * The mapping is opt-in per Core Craft quest ID in config/corecraft.json:
     * "ftbQuestMappings": { "farming_common": "0123456789ABCDEF" }
     * No mapping means no FTB command is run. Core Craft completion and rewards
     * have already been committed before this callback, so FTB failures are non-fatal.
     */
    public static void notifyQuestCompleted(net.minecraft.server.level.ServerPlayer player, String questId) {
        if (!isActive() || player == null || player.getServer() == null || questId == null) {
            return;
        }

        String ftbQuestId = CoreCraftConfig.get().ftbQuestMappings.get(questId);
        if (ftbQuestId == null || !ftbQuestId.matches("(?i)[0-9a-f]{16}")) {
            return;
        }

        String playerName = player.getGameProfile().getName();
        if (playerName == null || !playerName.matches("[A-Za-z0-9_]{1,16}")) {
            CoreCraftMod.LOGGER.warn(
                "Skipping FTB Quests progress sync for Core Craft quest {} because the player profile name is not a valid Minecraft username",
                questId
            );
            return;
        }

        try {
            // Both interpolated command arguments are constrained to their
            // documented safe alphabets before building the command string.
            String command = "ftbquests change_progress " + playerName
                + " complete " + ftbQuestId;
            player.getServer().getCommands().performPrefixedCommand(
                player.getServer().createCommandSourceStack().withPermission(2).withSuppressedOutput(),
                command
            );
            // The command API has a void return on NeoForge 1.21.1 and an int
            // return on Forge 1.20.1. Treat this as submission, not proof that
            // an external quest ID existed or that the FTB quest was completed.
            CoreCraftMod.LOGGER.debug(
                "Submitted FTB Quests completion for Core Craft quest {} to external quest {} for {}",
                questId, ftbQuestId, playerName
            );
        } catch (RuntimeException | LinkageError integrationFailure) {
            CoreCraftMod.LOGGER.warn(
                "FTB Quests progress sync failed for Core Craft quest {}; Core Craft rewards remain granted",
                questId, integrationFailure
            );
        }
    }
}
