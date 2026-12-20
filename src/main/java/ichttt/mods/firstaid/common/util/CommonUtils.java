package ichttt.mods.firstaid.common.util;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;

import com.google.common.collect.ImmutableMap;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;

public class CommonUtils {

    @Nonnull
    public static final int[] ARMOR_SLOTS = new int[] { EnumPlayerPart.ARMOR_SLOT_BOOTS,
        EnumPlayerPart.ARMOR_SLOT_LEGGINGS, EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, EnumPlayerPart.ARMOR_SLOT_HELMET };

    @Nonnull
    public static final ImmutableMap<Integer, List<EnumPlayerPart>> SLOT_TO_PARTS = ImmutableMap
        .<Integer, List<EnumPlayerPart>>builder()
        .put(EnumPlayerPart.ARMOR_SLOT_HELMET, Collections.singletonList(EnumPlayerPart.HEAD))
        .put(
            EnumPlayerPart.ARMOR_SLOT_CHESTPLATE,
            Arrays.asList(EnumPlayerPart.LEFT_ARM, EnumPlayerPart.RIGHT_ARM, EnumPlayerPart.BODY))
        .put(EnumPlayerPart.ARMOR_SLOT_LEGGINGS, Arrays.asList(EnumPlayerPart.LEFT_LEG, EnumPlayerPart.RIGHT_LEG))
        .put(EnumPlayerPart.ARMOR_SLOT_BOOTS, Arrays.asList(EnumPlayerPart.LEFT_FOOT, EnumPlayerPart.RIGHT_FOOT))
        .build();

    public static void killPlayer(@Nonnull EntityPlayer player, @Nullable DamageSource source) {
        player.setHealth(0F);
    }

    public static boolean isValidArmorSlot(int slot) {
        return slot >= EnumPlayerPart.ARMOR_SLOT_BOOTS && slot <= EnumPlayerPart.ARMOR_SLOT_HELMET;
    }

    public static boolean isSurvivalOrAdventure(@Nullable EntityPlayer player) {
        return player != null && !player.capabilities.isCreativeMode
            && !player.capabilities.disableDamage
            && !player.isEntityInvulnerable();
    }

    public static String getActiveModidSafe() {
        ModContainer activeModContainer = Loader.instance()
            .activeModContainer();
        return activeModContainer == null ? "UNKNOWN-NULL" : activeModContainer.getModId();
    }
}
