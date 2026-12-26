package dev.theosis.corecraft.registry;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ParticleRegistry {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, "corecraft");

    // From script: portal_fire_fly, portal_x, portal_z etc.
    public static final RegistryObject<SimpleParticleType> PORTAL_FIRE_FLY = PARTICLES.register("portal_fire_fly", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> PORTAL_X = PARTICLES.register("portal_x", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> PORTAL_Z = PARTICLES.register("portal_z", () -> new SimpleParticleType(false));
}
