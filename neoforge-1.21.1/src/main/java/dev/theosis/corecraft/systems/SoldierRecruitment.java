package dev.theosis.corecraft.systems;

import dev.theosis.corecraft.CoreCraftMod;
import dev.theosis.corecraft.config.CoreCraftConfig;
import dev.theosis.corecraft.entity.AbstractSoldier;
import dev.theosis.corecraft.entity.AdvancedSoldier;
import dev.theosis.corecraft.entity.AdvancedVillager;
import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.List;

/**
 * Villager soldier recruitment (Sneak + Attack / left-click with an eligible weapon on an Advanced Villager)
 * and goat horn rallying.
 */
@EventBusSubscriber(modid = CoreCraftMod.MODID)
public final class SoldierRecruitment {
    public static final TagKey<Item> SOLDIER_WEAPONS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(CoreCraftMod.MODID, "soldier_weapons"));
    public static final TagKey<Item> LEGENDARY_WEAPONS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(CoreCraftMod.MODID, "legendary_weapons"));
    public static final String LEGENDARY_NBT = "corecraft_legendary";

    private SoldierRecruitment() {}

    public static boolean isLegendary(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(LEGENDARY_NBT);
    }

    public static boolean isEligibleWeapon(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        CoreCraftConfig.Values cfg = CoreCraftConfig.get();
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return SoldierRules.isEligibleWeapon(id, stack.is(SOLDIER_WEAPONS), stack.is(LEGENDARY_WEAPONS),
            isLegendary(stack), cfg.legendaryWeapons, cfg.extraSoldierWeapons);
    }

    /**
     * Converts {@code villager} into an Advanced Soldier at the same position, equipping one of the held weapons.
     * Returns the soldier, or null if conversion is not allowed.
     */
    public static AdvancedSoldier recruit(AdvancedVillager villager, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!(villager.level() instanceof ServerLevel level) || !player.isShiftKeyDown() || !isEligibleWeapon(held)) {
            return null;
        }
        AdvancedSoldier soldier = EntityRegistry.ADVANCED_ARCTIC_SOLDIER.get().create(level);
        if (soldier == null) {
            return null;
        }
        soldier.moveTo(villager.getX(), villager.getY(), villager.getZ(), villager.getYRot(), villager.getXRot());
        soldier.setYHeadRot(villager.getYHeadRot());
        soldier.finalizeSpawn(level, level.getCurrentDifficultyAt(villager.blockPosition()), MobSpawnType.CONVERSION, null);
        if (villager.hasCustomName()) {
            soldier.setCustomName(villager.getCustomName());
            soldier.setCustomNameVisible(villager.isCustomNameVisible());
        }
        ItemStack weapon = held.copy();
        weapon.setCount(1);
        soldier.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        soldier.setBedrockEquipmentRole(weapon);
        soldier.setDropChance(EquipmentSlot.MAINHAND, 0.085F);
        soldier.setHome(villager.blockPosition());
        soldier.setPersistenceRequired();
        soldier.applyConfiguredStats();
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        villager.discard();
        level.addFreshEntity(soldier);
        level.playSound(null, soldier.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, soldier.getX(), soldier.getY() + 1.0D, soldier.getZ(), 12, 0.4D, 0.6D, 0.4D, 0.02D);
        CoreCraftMod.LOGGER.debug("Core Craft recruited {} into a soldier for {}", villager.getType(), player.getGameProfile().getName());
        return soldier;
    }

    /**
     * Sneak + Attack (left-click) an Advanced Villager while holding an eligible non-legendary weapon recruits it.
     * The attack is canceled so the villager takes no damage; plain attacks and right-click trading are untouched.
     */
    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!(event.getTarget() instanceof AdvancedVillager villager)) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (!WeaponRules.shouldRecruitOnAttack(player.isShiftKeyDown(), true, isEligibleWeapon(held))) {
            return;
        }
        event.setCanceled(true);
        if (!player.level().isClientSide && villager.isAlive()) {
            recruit(villager, player, InteractionHand.MAIN_HAND);
        }
    }

    /** Goat horn use rallies nearby friendly Core Craft soldiers toward the player. */
    @SubscribeEvent
    public static void onUseItemFinish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) {
            return;
        }
        if (!event.getItem().is(Items.GOAT_HORN) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        rally(level, player);
    }

    public static int rally(ServerLevel level, Player player) {
        int radius = SoldierRules.clampRallyRadius(CoreCraftConfig.get().goatHornRallyRadius);
        List<AbstractSoldier> soldiers = level.getEntitiesOfClass(AbstractSoldier.class, player.getBoundingBox().inflate(radius),
            s -> s.isAlive() && SoldierRules.withinRallyRadius(s.distanceToSqr(player), radius));
        for (AbstractSoldier soldier : soldiers) {
            soldier.rallyTo(player);
        }
        if (!soldiers.isEmpty()) {
            level.sendParticles(ParticleTypes.NOTE, player.getX(), player.getY() + 2.0D, player.getZ(), 4, 0.5D, 0.3D, 0.5D, 0.5D);
        }
        return soldiers.size();
    }
}
