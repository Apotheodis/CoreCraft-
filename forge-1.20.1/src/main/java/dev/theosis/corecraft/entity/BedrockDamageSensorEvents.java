package dev.theosis.corecraft.entity;

import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Forge 1.20.1 bridge for Bedrock damage_sensor processing. */
public final class BedrockDamageSensorEvents {
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onLivingAttack(LivingAttackEvent event) {
        if (BedrockDamageSensorRuntime.handleDamage(
            event.getEntity(), event.getSource(), event.getAmount(),
            BedrockDamageSensorRuntime.Phase.INCOMING, false)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onLivingDamage(LivingDamageEvent event) {
        if (BedrockDamageSensorRuntime.handleDamage(
            event.getEntity(), event.getSource(), event.getAmount(),
            BedrockDamageSensorRuntime.Phase.FINAL, true)) {
            // LivingDamageEvent is after absorption has been consumed. Setting the
            // final health damage to zero preserves the entity for transformations.
            event.setAmount(0.0F);
        }
    }
}
