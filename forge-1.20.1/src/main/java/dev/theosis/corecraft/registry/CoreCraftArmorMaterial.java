package dev.theosis.corecraft.registry;

import dev.theosis.corecraft.data.ContentCatalog;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;

/** Forge 1.20.1 adapter for the source-derived Bedrock armor values. */
public final class CoreCraftArmorMaterial implements ArmorMaterial {
    private final ContentCatalog.Entry entry;
    private final ArmorItem.Type type;

    public CoreCraftArmorMaterial(ContentCatalog.Entry entry, ArmorItem.Type type) {
        this.entry = entry;
        this.type = type;
    }

    @Override
    public int getDurabilityForType(ArmorItem.Type requestedType) {
        return requestedType == type ? Math.max(1, entry.durability()) : 0;
    }

    @Override
    public int getDefenseForType(ArmorItem.Type requestedType) {
        return requestedType == type ? Math.max(0, entry.wearableProtection()) : 0;
    }

    @Override public int getEnchantmentValue() { return 15; }
    @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_IRON; }
    @Override public Ingredient getRepairIngredient() { return Ingredient.EMPTY; }
    @Override public String getName() { return "corecraft:" + entry.id(); }
    @Override public float getToughness() { return 0.0F; }
    @Override public float getKnockbackResistance() { return 0.0F; }
}
