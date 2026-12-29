package dev.theosis.corecraft.entity;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** NeoForge 1.21.1 bridge for Bedrock damage_sensor processing. */
public final class BedrockDamageSensorEvents {
    @SubscribeEvent
    public void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (BedrockDamageSensorRuntime.handleDamage(
            event.getEntity(), event.getSource(), event.getAmount(),
            BedrockDamageSensorRuntime.Phase.INCOMING, false)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onDamagePre(LivingDamageEvent.Pre event) {
        if (BedrockDamageSensorRuntime.handleDamage(
            event.getEntity(), event.getSource(), event.getNewDamage(),
            BedrockDamageSensorRuntime.Phase.FINAL, false)) {
            // Pre is after armor/potion reductions and before absorption is applied.
            event.setNewDamage(0.0F);
        }
    }
}
