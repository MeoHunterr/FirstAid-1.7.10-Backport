package ichttt.mods.firstaid.common.potion;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collections;

import javax.annotation.Nonnull;

import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.common.FirstAidConfig;

/**
 * Morphine potion effect for Minecraft 1.7.10.
 * Client-side inventory icon rendering is handled by ClientFirstAidPotion in the client package
 * to preserve Dedicated Server safety (zero client imports in common code).
 */
public class FirstAidPotion extends Potion {

    public FirstAidPotion(int id, boolean isBadEffect, int liquidColor, String name) {
        super(id, isBadEffect, liquidColor);
        setPotionName("item." + name + ".name");
    }

    @Nonnull
    public static PotionEffect createMorphineEffect(int duration) {
        if (FirstAid.MORPHINE == null) {
            throw new IllegalStateException("Morphine potion is not registered");
        }
        PotionEffect effect = new PotionEffect(FirstAid.MORPHINE.id, duration, 0, false);
        effect.setCurativeItems(Collections.<ItemStack>emptyList());
        return effect;
    }

    public static int allocateMorphinePotionId() {
        int configured = FirstAidConfig.morphinePotionId;
        if (configured >= 24 && configured < 128) {
            ensurePotionArraySize(configured + 1);
            if (configured < Potion.potionTypes.length && Potion.potionTypes[configured] == null) {
                return configured;
            }
            FirstAid.LOG.warn(
                "Configured morphinePotionId {} is already occupied; falling back to auto-allocation.",
                configured);
        }

        int limit = Math.min(128, Potion.potionTypes.length);
        for (int i = 24; i < limit; i++) {
            if (Potion.potionTypes[i] == null) {
                return i;
            }
        }

        int oldLen = Potion.potionTypes.length;
        if (oldLen < 128 && ensurePotionArraySize(128)) {
            for (int i = Math.max(24, oldLen); i < Math.min(128, Potion.potionTypes.length); i++) {
                if (Potion.potionTypes[i] == null) {
                    return i;
                }
            }
        }

        FirstAid.LOG.error("No free potion ID available in 24..127 for Morphine potion!");
        return -1;
    }

    private static boolean ensurePotionArraySize(int minSize) {
        if (Potion.potionTypes.length >= minSize) {
            return true;
        }
        try {
            Field potionTypesField = null;
            for (Field f : Potion.class.getDeclaredFields()) {
                if (f.getType() == Potion[].class) {
                    potionTypesField = f;
                    break;
                }
            }
            if (potionTypesField == null) {
                return false;
            }
            potionTypesField.setAccessible(true);
            Field modifiersField = Field.class.getDeclaredField("modifiers");
            modifiersField.setAccessible(true);
            modifiersField.setInt(potionTypesField, potionTypesField.getModifiers() & ~Modifier.FINAL);

            Potion[] oldArr = (Potion[]) potionTypesField.get(null);
            Potion[] newArr = new Potion[minSize];
            System.arraycopy(oldArr, 0, newArr, 0, oldArr.length);
            potionTypesField.set(null, newArr);
            return true;
        } catch (Exception e) {
            FirstAid.LOG.warn("Could not expand Potion.potionTypes array to {}", minSize, e);
            return false;
        }
    }
}
