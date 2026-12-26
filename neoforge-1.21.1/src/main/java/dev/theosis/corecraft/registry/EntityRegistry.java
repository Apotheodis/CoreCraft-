package dev.theosis.corecraft.registry;

import dev.theosis.corecraft.entity.AdvancedSoldier;
import dev.theosis.corecraft.entity.AdvancedVillager;
import dev.theosis.corecraft.entity.AnimatedSoldier;
import dev.theosis.corecraft.entity.QuestMasterEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class EntityRegistry {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, "corecraft");

    public static final DeferredHolder<EntityType<?>, EntityType<AdvancedSoldier>> ADVANCED_ARCTIC_SOLDIER = ENTITIES.register("advanced_arctic_soldier",
        () -> EntityType.Builder.of(AdvancedSoldier::new, MobCategory.CREATURE).sized(0.6F, 1.95F).clientTrackingRange(8).build("advanced_arctic_soldier"));

    public static final DeferredHolder<EntityType<?>, EntityType<AnimatedSoldier>> ANIMATED_SOLDIER = ENTITIES.register("animated_soldier",
        () -> EntityType.Builder.of(AnimatedSoldier::new, MobCategory.CREATURE).sized(0.6F, 1.95F).clientTrackingRange(8).build("animated_soldier"));

    public static final DeferredHolder<EntityType<?>, EntityType<AdvancedVillager>> ADVANCED_ARCTIC_VILLAGER = ENTITIES.register("advanced_arctic_villager",
        () -> EntityType.Builder.<AdvancedVillager>of(AdvancedVillager::new, MobCategory.CREATURE).sized(0.6F, 1.95F).clientTrackingRange(10).build("advanced_arctic_villager"));

    public static final DeferredHolder<EntityType<?>, EntityType<AdvancedVillager>> ADVANCED_MESA_VILLAGER = ENTITIES.register("advanced_mesa_villager",
        () -> EntityType.Builder.<AdvancedVillager>of(AdvancedVillager::new, MobCategory.CREATURE).sized(0.6F, 1.95F).clientTrackingRange(10).build("advanced_mesa_villager"));

    public static final DeferredHolder<EntityType<?>, EntityType<QuestMasterEntity>> QUEST_MASTER = ENTITIES.register("quest_master",
        () -> EntityType.Builder.<QuestMasterEntity>of(QuestMasterEntity::new, MobCategory.CREATURE).sized(0.6F, 1.95F).clientTrackingRange(10).build("quest_master"));

    private EntityRegistry() {}
}
