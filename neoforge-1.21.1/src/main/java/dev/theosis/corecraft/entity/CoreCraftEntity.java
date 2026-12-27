package dev.theosis.corecraft.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/**
 * Generic registered entity for cataloged Bedrock entities with no dedicated Java
 * class/geo model in the port. Registered per-id so the full catalog is present in
 * the EntityType registry; visuals use a safe vanilla humanoid fallback until
 * Bedrock geometry is converted (the pack ships no .geo.json).
 */
public class CoreCraftEntity extends PathfinderMob {
    public CoreCraftEntity(EntityType<? extends CoreCraftEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 20.0)
            .add(Attributes.MOVEMENT_SPEED, 0.25F)
            .add(Attributes.ATTACK_DAMAGE, 1.0);
    }
}
