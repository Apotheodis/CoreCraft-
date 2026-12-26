package dev.theosis.corecraft.systems;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/**
 * World-persistent per-player quest progress stored as {@code corecraft_quests.dat} in the overworld data storage.
 * Tracks active quests with kill progress and completed quest ids.
 */
public final class QuestSavedData extends SavedData {
    public static final String NAME = "corecraft_quests";

    /** Per-player state. Active quest id -> kill progress (collect quests read the inventory instead). */
    public static final class PlayerQuests {
        public final Map<String, Integer> active = new TreeMap<>();
        public final TreeSet<String> completed = new TreeSet<>();
    }

    private final Map<UUID, PlayerQuests> players = new HashMap<>();

    public QuestSavedData() {}
    public static final SavedData.Factory<QuestSavedData> FACTORY =
        new SavedData.Factory<>(QuestSavedData::new, QuestSavedData::load, null);


    public static QuestSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        QuestSavedData data = new QuestSavedData();
        ListTag list = tag.getList("players", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (!entry.hasUUID("uuid")) {
                continue;
            }
            PlayerQuests pq = new PlayerQuests();
            ListTag active = entry.getList("active", Tag.TAG_COMPOUND);
            for (int j = 0; j < active.size(); j++) {
                CompoundTag a = active.getCompound(j);
                String id = a.getString("id");
                if (!id.isEmpty()) {
                    pq.active.put(id, Math.max(0, a.getInt("progress")));
                }
            }
            ListTag completed = entry.getList("completed", Tag.TAG_STRING);
            for (int j = 0; j < completed.size(); j++) {
                String id = completed.getString(j);
                if (!id.isEmpty()) {
                    pq.completed.add(id);
                }
            }
            data.players.put(entry.getUUID("uuid"), pq);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        List<UUID> ids = new ArrayList<>(players.keySet());
        ids.sort(UUID::compareTo);
        for (UUID id : ids) {
            PlayerQuests pq = players.get(id);
            CompoundTag entry = new CompoundTag();
            entry.putUUID("uuid", id);
            ListTag active = new ListTag();
            for (Map.Entry<String, Integer> a : new TreeMap<>(pq.active).entrySet()) {
                CompoundTag t = new CompoundTag();
                t.putString("id", a.getKey());
                t.putInt("progress", a.getValue());
                active.add(t);
            }
            entry.put("active", active);
            ListTag completed = new ListTag();
            for (String c : pq.completed) {
                completed.add(StringTag.valueOf(c));
            }
            entry.put("completed", completed);
            list.add(entry);
        }
        tag.put("players", list);
        return tag;
    }

    public static QuestSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public PlayerQuests player(UUID id) {
        return players.computeIfAbsent(id, k -> new PlayerQuests());
    }

    public PlayerQuests peek(UUID id) {
        return players.get(id);
    }

    public int playerCount() {
        return players.size();
    }

    public boolean isActive(UUID player, String quest) {
        PlayerQuests pq = players.get(player);
        return pq != null && pq.active.containsKey(quest);
    }

    public boolean isCompleted(UUID player, String quest) {
        PlayerQuests pq = players.get(player);
        return pq != null && pq.completed.contains(quest);
    }

    /** Starts a quest unless it is already active or completed. */
    public boolean accept(UUID player, String quest) {
        PlayerQuests pq = player(player);
        if (pq.active.containsKey(quest) || pq.completed.contains(quest)) {
            return false;
        }
        pq.active.put(quest, 0);
        setDirty();
        return true;
    }

    public int progress(UUID player, String quest) {
        PlayerQuests pq = players.get(player);
        if (pq == null) {
            return 0;
        }
        Integer v = pq.active.get(quest);
        return v == null ? 0 : v;
    }

    /** Adds kill progress to an active quest, capped at {@code cap}. Returns the new progress. */
    public int addProgress(UUID player, String quest, int amount, int cap) {
        PlayerQuests pq = players.get(player);
        if (pq == null || !pq.active.containsKey(quest)) {
            return 0;
        }
        int next = Math.min(cap, pq.active.get(quest) + Math.max(0, amount));
        pq.active.put(quest, next);
        setDirty();
        return next;
    }

    /** Marks an active quest completed. Returns false when it was not active. */
    public boolean complete(UUID player, String quest) {
        PlayerQuests pq = players.get(player);
        if (pq == null || pq.active.remove(quest) == null) {
            return false;
        }
        pq.completed.add(quest);
        setDirty();
        return true;
    }

    public Map<String, Integer> activeQuests(UUID player) {
        PlayerQuests pq = players.get(player);
        return pq == null ? Collections.emptyMap() : Collections.unmodifiableMap(pq.active);
    }

    public int completedCount(UUID player) {
        PlayerQuests pq = players.get(player);
        return pq == null ? 0 : pq.completed.size();
    }
}
