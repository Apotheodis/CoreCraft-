# Particle Registration Notes

Server-side particles are registered in ParticleRegistry.

Client-side:
- Register particle factories in a ClientModEvents or FMLClientSetupEvent
- Use ParticleEngine.register(type, factory)
- For SimpleParticleType, use the vanilla sprite particle or custom

Example:
@SubscribeEvent
public static void onClientSetup(FMLClientSetupEvent event) {
    event.enqueueWork(() -> {
        Minecraft.getInstance().particleEngine.register(ParticleRegistry.PORTAL_FIRE_FLY.get(), SpriteParticleRegistration::new);
    });
}
