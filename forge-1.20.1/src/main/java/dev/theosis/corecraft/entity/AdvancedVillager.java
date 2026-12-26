package dev.theosis.corecraft.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;

/**
 * Example custom villager for the advanced_*_villager family.
 * Can override trades via VillagerTrades or custom profession.
 */
public class AdvancedVillager extends Villager {
    public AdvancedVillager(EntityType<? extends Villager> type, Level level) {
        super(type, level);
    }

    // Override getOffers() or use profession data to inject Core Craft trades
}
