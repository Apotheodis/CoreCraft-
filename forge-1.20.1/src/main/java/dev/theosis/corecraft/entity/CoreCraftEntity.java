package dev.theosis.corecraft.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/**
 * Transitional registered entity implementation for source-catalogued entities
 * that do not yet have a dedicated Java runtime class. Its dimensions, spawn
 * category and basic combat attributes are sourced per identifier; entity-specific
 * projectile physics, vehicle behavior, AI and models remain separate work.
 */
public class CoreCraftEntity extends PathfinderMob {
    public CoreCraftEntity(EntityType<? extends CoreCraftEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes(String id) {
        CoreCraftEntityProfiles.Profile profile = CoreCraftEntityProfiles.get(id);
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, profile.maxHealth())
            .add(Attributes.MOVEMENT_SPEED, 0.25F)
            .add(Attributes.ATTACK_DAMAGE, profile.attackDamage());
    }

    /** Compatibility fallback for non-catalogue callers. */
    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 20.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.25F)
            .add(Attributes.ATTACK_DAMAGE, 1.0D);
    }
}
