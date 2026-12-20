package ichttt.mods.firstaid.client;

import javax.annotation.Nullable;

import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.ClientProxy;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageConfiguration;

@SideOnly(Side.CLIENT)
public final class ClientConfigurationHandler {

    @Nullable
    private static AbstractPlayerDamageModel pendingDamageModel;

    private ClientConfigurationHandler() {}

    public static void handleReceiveConfiguration(MessageConfiguration message, @Nullable EntityPlayer player) {
        if (message == null) {
            return;
        }
        FirstAid.activeDamageConfig = message.getDamageSystem();
        FirstAid.activeInternalHealingConfig = message.getInternalHealing();
        FirstAid.activeHealingConfig = message.getExternalHealing();
        FirstAid.activeLocationalArmorConfig = message.getLocationalArmor();
        FirstAid.activeEnchantmentConfig = message.getEnchantmentHandling();
        FirstAid.scaleMaxHealth = message.isScaleMaxHealth();
        FirstAid.capMaxHealth = message.isCapMaxHealth();
        FirstAid.vanillaHealthCalculation = message.getVanillaHealthCalculation();
        FirstAid.useFriendlyRandomDistribution = message.isUseFriendlyRandomDistribution();
        FirstAid.isSynced = true;

        AbstractPlayerDamageModel damageModel = PlayerDamageModel.create();
        damageModel.deserializeNBT(message.getPlayerDamageModel());
        FirstAid.LOG.info("Received FirstAid configuration from server");

        try {
            HUDHandler.INSTANCE.ticker = 200;
        } catch (Throwable ignored) {
            // Headless unit test environment without client display
        }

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
        FirstAid.isSynced = false;
    }

    private static void applyToPlayer(EntityPlayer player, AbstractPlayerDamageModel damageModel) {
        PlayerDataManager.setDamageModel(player, damageModel);
        if (damageModel.hasTutorial) {
            PlayerDataManager.tutorialDone.add(player.getCommandSenderName());
        } else {
            sendTutorialHintSafe(player);
        }
    }

    private static void sendTutorialHintSafe(EntityPlayer player) {
        try {
            String keyName = GameSettings.getKeyDisplayString(ClientProxy.showWounds.getKeyCode());
            player
                .addChatMessage(new ChatComponentText("[First Aid] " + I18n.format("firstaid.tutorial.hint", keyName)));
        } catch (Throwable ignored) {
            // Headless unit test environment where LWJGL Keyboard/I18n is not initialized
        }
    }
}
