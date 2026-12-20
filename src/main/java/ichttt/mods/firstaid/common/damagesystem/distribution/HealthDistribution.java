package ichttt.mods.firstaid.common.damagesystem.distribution;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageAddHealth;

public class HealthDistribution {

    private static final List<EnumPlayerPart> PARTS;

    static {
        EnumPlayerPart[] partArray = EnumPlayerPart.VALUES;
        PARTS = new ArrayList<EnumPlayerPart>(partArray.length);
        PARTS.addAll(Arrays.asList(partArray));
    }

    public static void manageHealth(float health, AbstractPlayerDamageModel damageModel, EntityPlayer player,
        boolean sendChanges, boolean distribute) {
        if (damageModel == null || player == null || Float.isNaN(health) || Float.isInfinite(health) || health <= 0F) {
            return;
        }
        if (sendChanges && player.worldObj != null && player.worldObj.isRemote) {
            FirstAid.LOG.error("HealthDistribution.manageHealth called with sendChanges=true on client!");
            sendChanges = false;
        } else if (sendChanges && !(player instanceof EntityPlayerMP)) {
            sendChanges = false;
        }

        float toHeal = distribute ? health / 8F : health;
        List<EnumPlayerPart> shuffled = new ArrayList<EnumPlayerPart>(PARTS);
        Collections.shuffle(shuffled);
        List<AbstractDamageablePart> damageableParts = new ArrayList<AbstractDamageablePart>(shuffled.size());
        for (EnumPlayerPart part : shuffled) {
            damageableParts.add(damageModel.getFromEnum(part));
        }

        if (distribute) {
            damageableParts.sort(Comparator.comparingDouble(value -> value.getMaxHealth() - value.currentHealth));
        }

        float[] healingDone = new float[8];

        for (int i = 0; i < 8; i++) {
            AbstractDamageablePart part = damageableParts.get(i);
            float diff = toHeal - part.heal(toHeal, player, player.worldObj != null && !player.worldObj.isRemote);
            diff = Math.round(diff * 10000.0F) / 10000.0F;
            healingDone[part.part.id - 1] = diff;

            health -= diff;
            if (distribute) {
                if (i < 7) {
                    toHeal = health / (7F - i);
                }
            } else {
                toHeal -= diff;
                if (toHeal <= 0F) {
                    break;
                }
            }
        }

        if (sendChanges) {
            EntityPlayerMP playerMP = (EntityPlayerMP) player;
            if (playerMP.playerNetServerHandler != null) {
                FirstAid.NETWORKING.sendTo(new MessageAddHealth(healingDone), playerMP);
            } else {
                damageModel.scheduleResync();
            }
        }
    }

    public static void distribute(float health, AbstractPlayerDamageModel damageModel, EntityPlayer player,
        boolean sendChanges) {
        manageHealth(health, damageModel, player, sendChanges, true);
    }

    public static void distributeHealth(float health, EntityPlayer player, boolean sendChanges) {
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        manageHealth(health, damageModel, player, sendChanges, true);
    }

    public static void addRandomHealth(float health, EntityPlayer player, boolean sendChanges) {
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        manageHealth(health, damageModel, player, sendChanges, false);
    }
}
