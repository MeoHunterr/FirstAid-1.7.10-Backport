package ichttt.mods.firstaid.common.util;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.ISpecialArmor;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;

public class ArmorUtils {

    private static float getModifier(int slot) {
        switch (slot) {
            case EnumPlayerPart.ARMOR_SLOT_CHESTPLATE:
                return 2.5F;
            case EnumPlayerPart.ARMOR_SLOT_LEGGINGS:
                return 3.0F;
            case EnumPlayerPart.ARMOR_SLOT_BOOTS:
            case EnumPlayerPart.ARMOR_SLOT_HELMET:
                return 6.5F;
            default:
                throw new IllegalArgumentException("Invalid armor slot " + slot);
        }
    }

    public static float applyArmor(@Nonnull EntityPlayer player, @Nullable ItemStack itemStack,
        @Nonnull DamageSource source, double damage, int slot) {
        if (source.isUnblockable() || itemStack == null
            || itemStack.getItem() == null
            || itemStack.stackSize <= 0
            || damage <= 0.0D
            || !CommonUtils.isValidArmorSlot(slot)) {
            return (float) damage;
        }

        Item item = itemStack.getItem();
        if (item instanceof ISpecialArmor) {
            ISpecialArmor specialArmor = (ISpecialArmor) item;
            ISpecialArmor.ArmorProperties rawProp = specialArmor.getProperties(player, itemStack, source, damage, slot);
            if (rawProp == null) {
                return (float) damage;
            }
            ISpecialArmor.ArmorProperties prop = rawProp.copy();
            double scaledRatio = Math.min(0.8D, Math.max(0.0D, prop.AbsorbRatio * getModifier(slot)));
            double absorb = Math.min(prop.AbsorbMax, damage * scaledRatio);
            if (absorb > 0.0D) {
                int itemDamage = (int) Math.max(1.0D, absorb);
                specialArmor.damageArmor(player, itemStack, source, itemDamage, slot);
                if (itemStack.stackSize <= 0) {
                    player.inventory.armorInventory[slot] = null;
                }
                damage -= absorb;
            }
            return (float) Math.max(0.0D, damage);
        }

        if (item instanceof ItemArmor) {
            ItemArmor armor = (ItemArmor) item;
            double totalArmor = armor.damageReduceAmount * getModifier(slot);
            if (totalArmor > 0.0D) {
                totalArmor += 0.5D;
            }
            totalArmor = Math.min(20.0D, totalArmor);

            if (totalArmor > 0.0D) {
                int armorDamage = (int) Math.max(1.0F, (float) damage);
                itemStack.damageItem(armorDamage, player);
                if (itemStack.stackSize <= 0) {
                    player.inventory.armorInventory[slot] = null;
                }
                damage = damage * (25.0D - totalArmor) / 25.0D;
            }
        }

        return (float) Math.max(0.0D, damage);
    }

    public static float applyGlobalPotionModifiers(@Nonnull EntityPlayer player, @Nonnull DamageSource source,
        float damage) {
        if (source.isDamageAbsolute()) {
            return damage;
        }
        if (player.isPotionActive(Potion.resistance) && source != DamageSource.outOfWorld) {
            PotionEffect effect = player.getActivePotionEffect(Potion.resistance);
            if (effect != null) {
                int i = (effect.getAmplifier() + 1) * 5;
                int j = 25 - i;
                float f = damage * (float) j;
                damage = f / 25.0F;
            }
        }
        return Math.max(0.0F, damage);
    }

    public static float applyEnchantmentModifiers(@Nullable ItemStack stack, @Nonnull DamageSource source,
        float damage) {
        if (stack == null || stack.getItem() == null
            || stack.stackSize <= 0
            || source.isDamageAbsolute()
            || damage <= 0.0F) {
            return damage;
        }
        int k = EnchantmentHelper.getEnchantmentModifierDamage(new ItemStack[] { stack }, source);
        k *= 4;
        if (k > 20) {
            k = 20;
        }
        if (k > 0) {
            int j = 25 - k;
            float f = damage * (float) j;
            damage = f / 25.0F;
        }
        return Math.max(0.0F, damage);
    }
}
