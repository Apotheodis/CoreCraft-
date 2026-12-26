package dev.theosis.corecraft.item;

import dev.theosis.corecraft.systems.WeaponRules;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.resources.ResourceLocation;

/**
 * Core Craft weapon whose secondary attack is activated by holding Right-Click (no sneak required)
 * and releasing once charged for at least {@link WeaponRules#CHARGE_THRESHOLD_TICKS} ticks.
 */
public class CoreCraftWeaponItem extends Item {
    private final WeaponRules.Archetype archetype;
    private final double attackDamage;

    public CoreCraftWeaponItem(Properties properties, WeaponRules.Archetype archetype, double attackDamage) {
        super(attackDamage > 0 ? properties.attributes(weaponAttributes(archetype, attackDamage)) : properties);
        this.archetype = archetype;
        this.attackDamage = attackDamage;
    }

    private static ItemAttributeModifiers weaponAttributes(WeaponRules.Archetype archetype, double attackDamage) {
        return ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(ResourceLocation.fromNamespaceAndPath("corecraft", "weapon_damage"),
                attackDamage, AttributeModifier.Operation.ADD_VALUE), net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED, new AttributeModifier(ResourceLocation.fromNamespaceAndPath("corecraft", "weapon_speed"),
                archetype == WeaponRules.Archetype.HEAVY ? -3.0D : -2.4D, AttributeModifier.Operation.ADD_VALUE), net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND)
            .build();
    }

    public WeaponRules.Archetype archetype() {
        return archetype;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.pass(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return WeaponRules.USE_DURATION;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return archetype == WeaponRules.Archetype.LUNGE ? UseAnim.SPEAR : UseAnim.BOW;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) {
            return;
        }
        int held = WeaponRules.heldTicks(getUseDuration(stack, entity), timeLeft);
        if (!WeaponRules.charged(held) || player.getCooldowns().isOnCooldown(this)) {
            return;
        }
        player.getCooldowns().addCooldown(this, WeaponRules.COOLDOWN_TICKS);
        if (level instanceof ServerLevel server) {
            performSecondaryAttack(server, player, stack);
        }
    }

    private void performSecondaryAttack(ServerLevel level, Player player, ItemStack stack) {
        float damage = WeaponRules.secondaryDamage(archetype, attackDamage);
        double radius = WeaponRules.radius(archetype);
        Vec3 look = player.getLookAngle();
        if (archetype == WeaponRules.Archetype.LUNGE) {
            Vec3 dash = new Vec3(look.x, Math.max(look.y, 0.0D) * 0.5D, look.z).normalize().scale(1.4D);
            player.setDeltaMovement(player.getDeltaMovement().add(dash));
            player.hurtMarked = true;
        }
        Vec3 center = archetype == WeaponRules.Archetype.LUNGE
            ? player.position().add(look.scale(1.5D))
            : player.position();
        AABB box = new AABB(center, center).inflate(radius, radius * 0.6D + 0.5D, radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !player.isAlliedTo(e) && !(e instanceof Player p && p.isSpectator()))) {
            if (archetype != WeaponRules.Archetype.HEAVY) {
                Vec3 to = target.position().subtract(player.position());
                if (to.horizontalDistanceSqr() > 0.01D && to.normalize().dot(new Vec3(look.x, 0, look.z).normalize()) < 0.2D) {
                    continue;
                }
            }
            target.hurt(level.damageSources().playerAttack(player), damage);
            double kx = target.getX() - player.getX();
            double kz = target.getZ() - player.getZ();
            target.knockback(archetype == WeaponRules.Archetype.HEAVY ? 1.2D : 0.6D, -kx, -kz);
        }
        switch (archetype) {
            case SWEEP -> {
                level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 0.9F);
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, player.getX() + look.x, player.getY() + 1.0D, player.getZ() + look.z, 3, 0.6D, 0.2D, 0.6D, 0.0D);
            }
            case LUNGE -> {
                level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
                level.sendParticles(ParticleTypes.CRIT, player.getX() + look.x, player.getY() + 1.0D, player.getZ() + look.z, 10, 0.3D, 0.3D, 0.3D, 0.1D);
            }
            case HEAVY -> {
                level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0F, 0.7F);
                level.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.2D, player.getZ(), 2, 1.0D, 0.1D, 1.0D, 0.0D);
            }
        }
        if (!player.getAbilities().instabuild) {
            stack.hurtAndBreak(2, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        }
    }
}
