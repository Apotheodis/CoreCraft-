package dev.theosis.corecraft.entity;

import mod.azure.azurelib.common.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.common.animation.play_behavior.AzPlayBehaviors;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * AzureLib 3.2 animated soldier. Animation playback is dispatched with AzCommand;
 * the removed GeoEntity API from older AzureLib releases is not used.
 * Guard, patrol, retaliation, and combat scaling come from {@link AbstractSoldier}.
 */
public class AnimatedSoldier extends AbstractSoldier {
    private static final AzCommand IDLE = AzCommand.create("base_controller", "idle", AzPlayBehaviors.LOOP);
    private static final AzCommand WALK = AzCommand.create("base_controller", "walk", AzPlayBehaviors.LOOP);
    private boolean walking;

    public AnimatedSoldier(EntityType<? extends AnimatedSoldier> type, Level level) {
        super(type, level);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide || !this.isAlive()) {
            return;
        }
        boolean moving = this.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4D;
        if (moving != this.walking || this.tickCount == 1) {
            this.walking = moving;
            (moving ? WALK : IDLE).sendForEntity(this);
        }
    }
}
