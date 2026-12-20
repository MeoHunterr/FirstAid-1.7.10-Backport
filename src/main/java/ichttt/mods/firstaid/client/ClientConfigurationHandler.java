package ichttt.mods.firstaid.client;

import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;

public final class ClientConfigurationHandler {

    @Nullable
    private static AbstractPlayerDamageModel pendingDamageModel;

    private ClientConfigurationHandler() {}

    public static void handleReceiveConfiguration(NBTTagCompound damageModelTag,
        FirstAidConfig.ExternalHealing healingCfg, FirstAidConfig.DamageSystem damageCfg, boolean scaleMaxHealth,
        boolean capMaxHealth, @Nullable EntityPlayer player) {
        FirstAid.activeHealingConfig = healingCfg;
        FirstAid.activeDamageConfig = damageCfg;
        FirstAid.scaleMaxHealth = scaleMaxHealth;
        FirstAid.capMaxHealth = capMaxHealth;

        AbstractPlayerDamageModel damageModel = PlayerDamageModel.create();
        damageModel.deserializeNBT(damageModelTag);
        FirstAid.LOG.info("Received FirstAid configuration from server");

        if (player != null) {
            pendingDamageModel = null;
            applyToPlayer(player, damageModel);
        } else {
            pendingDamageModel = damageModel;
        }
    }

    public static void flushPendingConfiguration(@Nullable EntityPlayer player) {
        if (player != null && pendingDamageModel != null) {
            AbstractPlayerDamageModel damageModel = pendingDamageModel;
            pendingDamageModel = null;
            applyToPlayer(player, damageModel);
        }
    }

    public static void clearPendingConfiguration() {
        pendingDamageModel = null;
    }

    private static void applyToPlayer(EntityPlayer player, AbstractPlayerDamageModel damageModel) {
        PlayerDataManager.setDamageModel(player, damageModel);
        if (damageModel.hasTutorial) {
            PlayerDataManager.tutorialDone.add(player.getCommandSenderName());
        }
    }
}
