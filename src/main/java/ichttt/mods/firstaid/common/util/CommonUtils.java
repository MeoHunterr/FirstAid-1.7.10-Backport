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
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.DataWatcherWrapper;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.distribution.HealthDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;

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

    @Nonnull
    public static EnumPlayerPart[] getPartArrayForSlot(int slot) {
        List<EnumPlayerPart> parts = SLOT_TO_PARTS.get(Integer.valueOf(slot));
        if (parts == null) {
            throw new IllegalArgumentException("Invalid armor slot " + slot);
        }
        return parts.toArray(new EnumPlayerPart[parts.size()]);
    }

    public static void killPlayer(@Nonnull EntityPlayer player, @Nullable DamageSource source) {
        killPlayer(player, source, false);
    }

    public static void killPlayer(@Nonnull EntityPlayer player, @Nullable DamageSource source, boolean triggerOnDeath) {
        if (player.worldObj != null && player.worldObj.isRemote) {
            FirstAid.LOG.warn("CommonUtils.killPlayer called on client side for {}", player.getCommandSenderName());
        }
        boolean wasAlive = !player.isDead && player.getHealth() > 0F;
        DataWatcherWrapper wrapper = DataWatcherWrapper.getWrapper(player);
        if (wrapper != null) {
            wrapper.setHealthDirect(0F);
        } else {
            player.setHealth(0F);
        }
        if (triggerOnDeath && wasAlive && !player.isDead && (player.worldObj == null || !player.worldObj.isRemote)) {
            player.onDeath(source != null ? source : DamageSource.generic);
        }
    }

    public static void healPlayerByPercentage(double percentage, @Nonnull AbstractPlayerDamageModel damageModel,
        @Nonnull EntityPlayer player) {
        if (percentage <= 0.0D) {
            return;
        }
        int healValue = (int) Math.round(damageModel.getCurrentMaxHealth() * percentage);
        if (healValue > 0) {
            HealthDistribution.manageHealth(healValue, damageModel, player, true, false);
        }
    }

    public static void healAllPartsByPercentage(double percentage, @Nonnull AbstractPlayerDamageModel damageModel,
        @Nonnull EntityPlayer player) {
        if (percentage <= 0.0D) {
            return;
        }
        healPlayerByPercentage(percentage, damageModel, player);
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

    public static void debugLogStacktrace(String name) {
        if (!FirstAidConfig.debug) {
            return;
        }
        FirstAid.LOG.info("------- debug trace: {} -------", name, new Exception(name));
    }

    @Nullable
    public static AbstractPlayerDamageModel getDamageModel(@Nullable EntityPlayer player) {
        return PlayerDataManager.getDamageModel(player);
    }
}
