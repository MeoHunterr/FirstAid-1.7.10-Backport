package ichttt.mods.firstaid.common.util;

import java.util.Locale;
import java.util.Random;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.ISpecialArmor;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.FirstAidConfig;

public class ArmorUtils {

    private static final Random FALLBACK_RANDOM = new Random();

    private static FirstAidConfig.LocationalArmor getLocationalArmorConfig() {
        return FirstAid.activeLocationalArmorConfig != null ? FirstAid.activeLocationalArmorConfig
            : FirstAidConfig.locationalArmor;
    }

    private static FirstAidConfig.EnchantmentHandling getEnchantmentConfig() {
        return FirstAid.activeEnchantmentConfig != null ? FirstAid.activeEnchantmentConfig
            : FirstAidConfig.enchantmentHandling;
    }

    private static FirstAidConfig.ExternalHealing getHealingConfig() {
        return FirstAid.activeHealingConfig != null ? FirstAid.activeHealingConfig : FirstAidConfig.externalHealing;
    }

    public static double getArmorMultiplier(int slot) {
        FirstAidConfig.LocationalArmor cfg = getLocationalArmorConfig();
        switch (slot) {
            case EnumPlayerPart.ARMOR_SLOT_HELMET:
                return cfg.headArmorMultiplier;
            case EnumPlayerPart.ARMOR_SLOT_CHESTPLATE:
                return cfg.chestArmorMultiplier;
            case EnumPlayerPart.ARMOR_SLOT_LEGGINGS:
                return cfg.legsArmorMultiplier;
            case EnumPlayerPart.ARMOR_SLOT_BOOTS:
                return cfg.feetArmorMultiplier;
            default:
                throw new IllegalArgumentException("Invalid armor slot " + slot);
        }
    }

    public static double getArmorOffset(int slot) {
        FirstAidConfig.LocationalArmor cfg = getLocationalArmorConfig();
        switch (slot) {
            case EnumPlayerPart.ARMOR_SLOT_HELMET:
                return cfg.headArmorOffset;
            case EnumPlayerPart.ARMOR_SLOT_CHESTPLATE:
                return cfg.chestArmorOffset;
            case EnumPlayerPart.ARMOR_SLOT_LEGGINGS:
                return cfg.legsArmorOffset;
            case EnumPlayerPart.ARMOR_SLOT_BOOTS:
                return cfg.feetArmorOffset;
            default:
                throw new IllegalArgumentException("Invalid armor slot " + slot);
        }
    }

    public static double applyArmorModifier(int slot, double rawArmor) {
        if (rawArmor <= 0.0D) {
            return 0.0D;
        }
        return rawArmor * getArmorMultiplier(slot) + getArmorOffset(slot);
    }

    public static float applyArmor(@Nonnull EntityPlayer player, @Nullable ItemStack itemStack,
        @Nonnull DamageSource source, double damage, int slot) {
        if (itemStack == null || itemStack.getItem() == null
            || itemStack.stackSize <= 0
            || Double.isNaN(damage)
            || Double.isInfinite(damage)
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
            if (Double.isNaN(prop.AbsorbRatio) || Double.isInfinite(prop.AbsorbRatio) || prop.AbsorbMax <= 0) {
                return (float) damage;
            }
            double multiplier = getArmorMultiplier(slot);
            if (Double.isNaN(multiplier) || Double.isInfinite(multiplier)) {
                return (float) damage;
            }
            double rawScaledRatio = prop.AbsorbRatio * multiplier;
            if (Double.isNaN(rawScaledRatio) || Double.isInfinite(rawScaledRatio)) {
                return (float) damage;
            }
            double scaledRatio = Math.min(1.0D, Math.max(0.0D, rawScaledRatio));
            double maxAbsorb = prop.AbsorbMax == Integer.MAX_VALUE ? Double.MAX_VALUE : prop.AbsorbMax / 25.0D;
            if (Double.isNaN(maxAbsorb) || Double.isInfinite(maxAbsorb)) {
                return (float) damage;
            }
            double absorb = Math.min(maxAbsorb, damage * scaledRatio);
            if (!Double.isNaN(absorb) && !Double.isInfinite(absorb) && absorb > 0.0D) {
                int itemDamage = (int) Math.max(1.0D, absorb);
                specialArmor.damageArmor(player, itemStack, source, itemDamage, slot);
                if (itemStack.stackSize <= 0) {
                    player.inventory.armorInventory[slot] = null;
                }
                damage -= absorb;
            }
            return (float) Math.max(0.0D, damage);
        }

        if (!source.isUnblockable() && item instanceof ItemArmor) {
            ItemArmor armor = (ItemArmor) item;
            double totalArmor = applyArmorModifier(slot, armor.damageReduceAmount);
            totalArmor = Math.min(20.0D, Math.max(0.0D, totalArmor));

            if (totalArmor > 0.0D) {
                int armorDamage = (int) Math.max(1.0F, (float) damage);
                itemStack.damageItem(armorDamage, player);
                if (itemStack.stackSize <= 0) {
                    player.inventory.armorInventory[slot] = null;
                }
                // 1.7.10 linear armor reduction formula: (25 - min(20, totalArmor)) / 25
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
                int reductionPercent = (effect.getAmplifier() + 1)
                    * getHealingConfig().resistanceReductionPercentPerLevel;
                int remainingPercent = Math.max(0, 100 - reductionPercent);
                damage = damage * (float) remainingPercent / 100.0F;
            }
        }
        return Math.max(0.0F, damage);
    }

    public static float applyEnchantmentModifiers(@Nullable ItemStack stack, @Nonnull DamageSource source,
        float damage) {
        return applyEnchantmentModifiers(null, stack, source, damage);
    }

    public static float applyEnchantmentModifiers(@Nullable EntityPlayer player, @Nullable ItemStack stack,
        @Nonnull DamageSource source, float damage) {
        if (source.isDamageAbsolute() || damage <= 0.0F) {
            return damage;
        }

        FirstAidConfig.EnchantmentHandling enchCfg = getEnchantmentConfig();
        int k;
        if (enchCfg.armorEnchantmentMode == FirstAidConfig.ArmorEnchantmentMode.GLOBAL_ENCHANTMENTS && player != null) {
            k = EnchantmentHelper.getEnchantmentModifierDamage(player.inventory.armorInventory, source);
        } else {
            if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                return damage;
            }
            k = calculateEnchantmentModifierLocal(player, stack, source, enchCfg);
        }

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

    private static int calculateEnchantmentModifierLocal(@Nullable EntityPlayer player, @Nonnull ItemStack stack,
        @Nonnull DamageSource source, @Nonnull FirstAidConfig.EnchantmentHandling enchCfg) {
        NBTTagList enchList = stack.getEnchantmentTagList();
        if (enchList == null || enchList.tagCount() == 0) {
            return 0;
        }
        int total = 0;
        for (int i = 0; i < enchList.tagCount(); i++) {
            NBTTagCompound tag = enchList.getCompoundTagAt(i);
            short id = tag.getShort("id");
            short lvl = tag.getShort("lvl");
            if (id >= 0 && id < Enchantment.enchantmentsList.length) {
                Enchantment ench = Enchantment.enchantmentsList[id];
                if (ench != null) {
                    int mod = ench.calcModifierDamage(lvl, source);
                    if (mod > 0) {
                        total += mod * getEnchantmentMultiplier(ench, enchCfg);
                    }
                }
            }
        }
        if (total <= 0) {
            return 0;
        }
        if (total > 25) {
            total = 25;
        }
        Random rng = (player != null && player.getRNG() != null) ? player.getRNG() : FALLBACK_RANDOM;
        return ((total + 1) >> 1) + rng.nextInt((total >> 1) + 1);
    }

    private static int getEnchantmentMultiplier(@Nonnull Enchantment ench,
        @Nonnull FirstAidConfig.EnchantmentHandling enchCfg) {
        String[] entries = enchCfg.overrideEntries.resourceLocation;
        int[] overrides = enchCfg.overrideEntries.multiplierOverride;
        if (entries != null && overrides != null) {
            int count = Math.min(entries.length, overrides.length);
            for (int i = 0; i < count; i++) {
                if (matchesEnchantment(ench, entries[i])) {
                    return Math.max(1, Math.min(4, overrides[i]));
                }
            }
        }
        return Math.max(1, Math.min(4, enchCfg.enchantmentMultiplier));
    }

    private static boolean matchesEnchantment(@Nonnull Enchantment ench, @Nullable String key) {
        if (key == null) {
            return false;
        }
        String normalized = key.trim()
            .toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return false;
        }
        if (normalized.equals(String.valueOf(ench.effectId))) {
            return true;
        }
        String enchName = ench.getName();
        if (enchName != null && normalized.equals(enchName.toLowerCase(Locale.ROOT))) {
            return true;
        }
        String stripped = normalized.startsWith("minecraft:") ? normalized.substring("minecraft:".length())
            : normalized;
        if ("feather_falling".equals(stripped) && ench == Enchantment.featherFalling) {
            return true;
        }
        if ("protection".equals(stripped) && ench == Enchantment.protection) {
            return true;
        }
        if ("fire_protection".equals(stripped) && ench == Enchantment.fireProtection) {
            return true;
        }
        if ("blast_protection".equals(stripped) && ench == Enchantment.blastProtection) {
            return true;
        }
        if ("projectile_protection".equals(stripped) && ench == Enchantment.projectileProtection) {
            return true;
        }
        return false;
    }
}
