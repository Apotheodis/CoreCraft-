package dev.theosis.corecraft.systems;

import dev.theosis.corecraft.CoreCraftMod;
import dev.theosis.corecraft.compat.FtbQuestsBridge;
import dev.theosis.corecraft.registry.BlockRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Quest gameplay: accepting the next tier per profession, tracking kill objectives,
 * turning in finished quests for Rubies, and notifying the optional FTB Quests bridge.
 */
@EventBusSubscriber(modid = CoreCraftMod.MODID)
public final class QuestSystem {
    private QuestSystem() {}

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer) {
            CoreCraftMod.LOGGER.debug("Core Craft progression active ({} quests; FTB Quests bridge: {})", QuestRegistry.all().size(), FtbQuestsBridge.state());
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide || dead.getServer() == null) {
            return;
        }
        LivingEntity credit = dead.getKillCredit();
        if (!(credit instanceof ServerPlayer player) || dead instanceof ServerPlayer) {
            return;
        }
        String killed = BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).toString();
        QuestSavedData data = QuestSavedData.get(dead.getServer());
        UUID id = player.getUUID();
        for (Map.Entry<String, Integer> active : new ArrayList<>(data.activeQuests(id).entrySet())) {
            QuestRegistry.QuestDef def = QuestRegistry.get(active.getKey());
            if (def != null && def.type() == QuestRegistry.ObjectiveType.KILL && def.target().equals(killed) && active.getValue() < def.count()) {
                int now = data.addProgress(id, def.id(), 1, def.count());
                if (now >= def.count()) {
                    player.displayClientMessage(Component.translatable("quest.corecraft.ready", def.title()), false);
                }
            }
        }
    }

    public static int countItem(ServerPlayer player, Item item) {
        Inventory inv = player.getInventory();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) {
                total += s.getCount();
            }
        }
        return total;
    }

    private static void removeItems(ServerPlayer player, Item item, int count) {
        Inventory inv = player.getInventory();
        int remaining = count;
        for (int i = 0; i < inv.getContainerSize() && remaining > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) {
                int take = Math.min(remaining, s.getCount());
                s.shrink(take);
                remaining -= take;
            }
        }
        inv.setChanged();
    }

    public static Item resolveItem(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.get(rl);
        return item == Items.AIR ? null : item;
    }

    /** Current progress toward a quest objective. */
    public static int progress(ServerPlayer player, QuestRegistry.QuestDef def, QuestSavedData data) {
        if (def.type() == QuestRegistry.ObjectiveType.KILL) {
            return Math.min(def.count(), data.progress(player.getUUID(), def.id()));
        }
        Item item = resolveItem(def.target());
        return item == null ? 0 : Math.min(def.count(), countItem(player, item));
    }

    public static boolean isReady(ServerPlayer player, QuestRegistry.QuestDef def, QuestSavedData data) {
        return data.isActive(player.getUUID(), def.id()) && progress(player, def, data) >= def.count();
    }

    /** The previous tier of the same profession must be completed before a tier can be accepted. */
    public static boolean isUnlocked(UUID player, QuestRegistry.QuestDef def, QuestSavedData data) {
        int idx = def.tierIndex();
        if (idx <= 0) {
            return true;
        }
        return data.isCompleted(player, def.profession() + "_" + QuestRegistry.TIERS.get(idx - 1));
    }

    /**
     * Accepts the next available quest for each profession (lowest tier not completed, unlocked, not active).
     * Returns the accepted quests.
     */
    public static List<QuestRegistry.QuestDef> acceptNext(ServerPlayer player) {
        QuestSavedData data = QuestSavedData.get(player.getServer());
        UUID id = player.getUUID();
        List<QuestRegistry.QuestDef> accepted = new ArrayList<>();
        for (String profession : QuestRegistry.PROFESSIONS) {
            boolean hasActive = false;
            for (String active : data.activeQuests(id).keySet()) {
                QuestRegistry.QuestDef d = QuestRegistry.get(active);
                if (d != null && d.profession().equals(profession)) {
                    hasActive = true;
                    break;
                }
            }
            if (hasActive) {
                continue;
            }
            for (String tier : QuestRegistry.TIERS) {
                QuestRegistry.QuestDef def = QuestRegistry.get(profession + "_" + tier);
                if (def == null || data.isCompleted(id, def.id())) {
                    continue;
                }
                if (isUnlocked(id, def, data) && data.accept(id, def.id())) {
                    accepted.add(def);
                }
                break;
            }
        }
        return accepted;
    }

    public enum TurnIn { COMPLETED, NOT_ACTIVE, NOT_READY, UNKNOWN }

    /** Turns in one active quest if its objective is met, consuming collected items and paying Rubies. */
    public static TurnIn turnIn(ServerPlayer player, String questId) {
        QuestRegistry.QuestDef def = QuestRegistry.get(questId);
        if (def == null) {
            return TurnIn.UNKNOWN;
        }
        QuestSavedData data = QuestSavedData.get(player.getServer());
        if (!data.isActive(player.getUUID(), questId)) {
            return TurnIn.NOT_ACTIVE;
        }
        if (!isReady(player, def, data)) {
            return TurnIn.NOT_READY;
        }
        if (def.type() == QuestRegistry.ObjectiveType.COLLECT) {
            Item item = resolveItem(def.target());
            if (item == null) {
                return TurnIn.NOT_READY;
            }
            removeItems(player, item, def.count());
        }
        data.complete(player.getUUID(), questId);
        giveRubies(player, def.rewardRubies());
        player.displayClientMessage(Component.translatable("quest.corecraft.turned_in", def.title(), def.rewardRubies()), false);
        FtbQuestsBridge.notifyQuestCompleted(player, questId);
        return TurnIn.COMPLETED;
    }

    /** Turns in every ready active quest. Returns the number completed. */
    public static int turnInReady(ServerPlayer player) {
        QuestSavedData data = QuestSavedData.get(player.getServer());
        int done = 0;
        for (String quest : new ArrayList<>(data.activeQuests(player.getUUID()).keySet())) {
            if (turnIn(player, quest) == TurnIn.COMPLETED) {
                done++;
            }
        }
        return done;
    }

    public static void giveRubies(ServerPlayer player, int count) {
        ItemStack rubies = new ItemStack(BlockRegistry.RUBY.get(), count);
        if (!player.getInventory().add(rubies)) {
            player.drop(rubies, false);
        }
    }
}
