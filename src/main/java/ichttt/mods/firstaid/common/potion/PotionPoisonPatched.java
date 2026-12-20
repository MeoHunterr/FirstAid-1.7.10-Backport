package ichttt.mods.firstaid.common.potion;

import java.lang.reflect.Method;

import javax.annotation.Nonnull;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.util.FakePlayer;

import cpw.mods.fml.relauncher.ReflectionHelper;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.distribution.DamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;

/**
 * Replaces Potion.potionTypes[Potion.poison.id] so poison damages players non-lethally
 * through FirstAid's ANY_NOKILL distribution without killing critical organs.
 */
public class PotionPoisonPatched extends Potion {

    private static final Method GET_HURT_SOUND = findLivingMethod(new String[] { "getHurtSound", "func_70621_aR" });
    private static final Method GET_SOUND_VOLUME = findLivingMethod(new String[] { "getSoundVolume", "func_70599_aP" });
    private static final Method GET_SOUND_PITCH = findLivingMethod(new String[] { "getSoundPitch", "func_70647_i" });

    private final Potion delegate;

    private PotionPoisonPatched(int id, boolean isBadEffect, int liquidColor, Potion delegate) {
        super(id, isBadEffect, liquidColor);
        this.delegate = delegate;
        this.setPotionName("effect.poison");
        this.setIconIndex(6, 0);
        this.setEffectiveness(0.25D);
    }

    public static void install() {
        int poisonId = Potion.poison.id;
        Potion current = Potion.potionTypes[poisonId];
        if (current instanceof PotionPoisonPatched) {
            return;
        }
        new PotionPoisonPatched(poisonId, true, 5149489, current != null ? current : Potion.poison);
        FirstAid.LOG.info("Patched minecraft poison potion (ID {}) for FirstAid non-lethal limb damage.", poisonId);
    }

    @Override
    public void performEffect(@Nonnull EntityLivingBase entity, int amplifier) {
        FirstAidConfig.DamageSystem dmgConfig = FirstAid.activeDamageConfig != null ? FirstAid.activeDamageConfig
            : FirstAidConfig.damageSystem;
        if (entity instanceof EntityPlayer && !(entity instanceof FakePlayer)
            && (dmgConfig.causeDeathBody || dmgConfig.causeDeathHead)) {
            if (entity.worldObj == null || entity.worldObj.isRemote || entity.isDead || entity.isEntityInvulnerable()) {
                return;
            }
            EntityPlayer player = (EntityPlayer) entity;
            if (player.capabilities.isCreativeMode || player.capabilities.disableDamage) {
                return;
            }
            AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
            if (model == null) {
                return;
            }
            float left = DamageDistribution.handleDamageTaken(
                RandomDamageDistribution.ANY_NOKILL,
                model,
                1.0F,
                player,
                DamageSource.magic,
                true,
                false);
            if (left != 1.0F) {
                if (player.isPlayerSleeping()) {
                    player.wakeUpPlayer(true, true, false);
                }
                playHurtSound(player);
            }
        } else if (delegate != null && delegate != this) {
            delegate.performEffect(entity, amplifier);
        } else {
            super.performEffect(entity, amplifier);
        }
    }

    @Override
    public boolean isReady(int duration, int amplifier) {
        int k = 25 >> amplifier;
        return k > 0 ? duration % k == 0 : true;
    }

    private static void playHurtSound(EntityPlayer player) {
        if (GET_HURT_SOUND == null || GET_SOUND_VOLUME == null || GET_SOUND_PITCH == null) {
            return;
        }
        try {
            String sound = (String) GET_HURT_SOUND.invoke(player);
            float volume = ((Float) GET_SOUND_VOLUME.invoke(player)).floatValue();
            float pitch = ((Float) GET_SOUND_PITCH.invoke(player)).floatValue();
            if (sound != null) {
                player.worldObj.playSoundAtEntity(player, sound, volume, pitch);
            }
        } catch (Exception e) {
            FirstAid.LOG.error("Could not play hurt sound for poison!", e);
        }
    }

    private static Method findLivingMethod(String[] names) {
        try {
            return ReflectionHelper.findMethod(EntityLivingBase.class, null, names);
        } catch (Exception e) {
            return null;
        }
    }
}
