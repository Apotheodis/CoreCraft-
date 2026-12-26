package dev.theosis.corecraft.registry;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;

public class ParticleRegistry {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, "corecraft");

    // From script: portal_fire_fly, portal_x, portal_z etc.
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PORTAL_FIRE_FLY = PARTICLES.register("portal_fire_fly", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PORTAL_X = PARTICLES.register("portal_x", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PORTAL_Z = PARTICLES.register("portal_z", () -> new SimpleParticleType(false));
}
