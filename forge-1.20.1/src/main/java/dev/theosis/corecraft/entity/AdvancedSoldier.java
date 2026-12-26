package dev.theosis.corecraft.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** Arctic soldier. Guard, patrol, retaliation, and combat scaling come from {@link AbstractSoldier}. */
public class AdvancedSoldier extends AbstractSoldier {
    public AdvancedSoldier(EntityType<? extends AdvancedSoldier> type, Level level) {
        super(type, level);
    }
}
