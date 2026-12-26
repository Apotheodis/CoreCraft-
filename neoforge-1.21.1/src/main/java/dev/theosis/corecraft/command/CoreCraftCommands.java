package dev.theosis.corecraft.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.theosis.corecraft.CoreCraftMod;
import dev.theosis.corecraft.compat.FtbQuestsBridge;
import dev.theosis.corecraft.config.CoreCraftConfig;
import dev.theosis.corecraft.systems.PortalSavedData;
import dev.theosis.corecraft.systems.QuestRegistry;
import dev.theosis.corecraft.systems.QuestSavedData;
import dev.theosis.corecraft.systems.QuestSystem;
import dev.theosis.corecraft.systems.RubyMarket;
import dev.theosis.corecraft.systems.VillagerTradeSystem;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * {@code /corecraft} debugging and testing commands:
 * status, quests [list|accept|complete <id>], portals, reload.
 */
@EventBusSubscriber(modid = CoreCraftMod.MODID)
public final class CoreCraftCommands {
    private CoreCraftCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("corecraft")
            .then(Commands.literal("status").executes(CoreCraftCommands::status))
            .then(Commands.literal("quests")
                .executes(CoreCraftCommands::listQuests)
                .then(Commands.literal("list").executes(CoreCraftCommands::listQuests))
                .then(Commands.literal("accept").executes(CoreCraftCommands::acceptQuests))
                .then(Commands.literal("complete")
                    .then(Commands.argument("id", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            for (String id : QuestRegistry.all().keySet()) {
                                builder.suggest(id);
                            }
                            return builder.buildFuture();
                        })
                        .executes(CoreCraftCommands::completeQuest))))
            .then(Commands.literal("portals").executes(CoreCraftCommands::portals))
            .then(Commands.literal("reload").requires(src -> src.hasPermission(2)).executes(CoreCraftCommands::reload)));
        CoreCraftMod.LOGGER.info("Core Craft command /corecraft registered");
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        CoreCraftConfig.Values cfg = CoreCraftConfig.get();
        src.sendSuccess(() -> Component.literal("Core Craft status: quests=" + QuestRegistry.all().size()
            + " (datapack=" + QuestRegistry.isLoadedFromData() + "), rubyMarket=" + RubyMarket.listings().length
            + ", villagerTradesFromData=" + VillagerTradeSystem.isLoadedFromData()
            + ", portals=" + PortalSavedData.get(src.getServer()).totalPortals()
            + ", goatHornRallyRadius=" + cfg.goatHornRallyRadius
            + ", ftbQuests=" + FtbQuestsBridge.state()), false);
        return 1;
    }

    private static int listQuests(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        QuestSavedData data = QuestSavedData.get(player.getServer());
        StringBuilder sb = new StringBuilder("Core Craft quests:");
        for (QuestRegistry.QuestDef def : QuestRegistry.sorted()) {
            String state;
            if (data.isCompleted(player.getUUID(), def.id())) {
                state = "completed";
            } else if (data.isActive(player.getUUID(), def.id())) {
                state = "active " + QuestSystem.progress(player, def, data) + "/" + def.count();
            } else if (QuestSystem.isUnlocked(player.getUUID(), def, data)) {
                state = "available";
            } else {
                state = "locked";
            }
            sb.append("\n - ").append(def.id()).append(" [").append(def.profession()).append('/').append(def.tier()).append("] ")
                .append(def.title()).append(": ").append(def.type() == QuestRegistry.ObjectiveType.KILL ? "kill " : "collect ")
                .append(def.count()).append(' ').append(def.target()).append(" -> ").append(def.rewardRubies()).append(" rubies (")
                .append(state).append(')');
        }
        String text = sb.toString();
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return QuestRegistry.all().size();
    }

    private static int acceptQuests(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        var accepted = QuestSystem.acceptNext(player);
        for (QuestRegistry.QuestDef def : accepted) {
            player.displayClientMessage(Component.literal("Accepted quest " + def.id() + ": " + def.title()), false);
        }
        if (accepted.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("No new quests to accept (finish active quests first)."));
            return 0;
        }
        return accepted.size();
    }

    private static int completeQuest(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(ctx, "id");
        QuestSystem.TurnIn result = QuestSystem.turnIn(player, id);
        switch (result) {
            case COMPLETED:
                return 1;
            case UNKNOWN:
                ctx.getSource().sendFailure(Component.literal("Unknown quest: " + id));
                return 0;
            case NOT_ACTIVE:
                ctx.getSource().sendFailure(Component.literal("Quest " + id + " is not active. Use /corecraft quests accept."));
                return 0;
            default:
                QuestRegistry.QuestDef def = QuestRegistry.get(id);
                QuestSavedData data = QuestSavedData.get(player.getServer());
                ctx.getSource().sendFailure(Component.literal("Quest " + id + " is not ready: "
                    + QuestSystem.progress(player, def, data) + "/" + def.count()));
                return 0;
        }
    }

    private static int portals(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        PortalSavedData data = PortalSavedData.get(src.getServer());
        StringBuilder sb = new StringBuilder("Core Craft portals: " + data.totalPortals() + " across " + data.dimensionCount() + " dimensions");
        src.sendSuccess(() -> Component.literal(sb.toString()), false);
        return data.totalPortals();
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        CoreCraftConfig.loadDefault();
        ctx.getSource().sendSuccess(() -> Component.literal("Core Craft config reloaded. Datapack quests and trades reload with /reload."), true);
        return 1;
    }
}
