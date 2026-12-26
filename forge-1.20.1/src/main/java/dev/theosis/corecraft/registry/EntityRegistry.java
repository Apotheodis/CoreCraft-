package dev.theosis.corecraft.registry;

import dev.theosis.corecraft.entity.AdvancedSoldier;
import dev.theosis.corecraft.entity.AnimatedSoldier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class EntityRegistry {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, "corecraft");

    public static final RegistryObject<EntityType<AdvancedSoldier>> ADVANCED_ARCTIC_SOLDIER = ENTITIES.register("advanced_arctic_soldier",
            () -> EntityType.Builder.of(AdvancedSoldier::new, MobCategory.MISC).sized(0.6f, 1.8f).build("advanced_arctic_soldier"));

    public static final RegistryObject<EntityType<AnimatedSoldier>> ANIMATED_SOLDIER = ENTITIES.register("animated_soldier",
            () -> EntityType.Builder.of(AnimatedSoldier::new, MobCategory.MISC).sized(0.6f, 1.8f).build("animated_soldier"));
}
