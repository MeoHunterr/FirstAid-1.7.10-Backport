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
        PARTS = new ArrayList<>(partArray.length);
        PARTS.addAll(Arrays.asList(partArray));
    }

    public static void distribute(float health, AbstractPlayerDamageModel damageModel, EntityPlayer player,
        boolean sendChanges) {
        if (damageModel == null || player == null || health <= 0F) {
            return;
        }
        if (sendChanges && player.worldObj.isRemote) {
            FirstAid.LOG.error("HealthDistribution.distribute called with sendChanges=true on client!");
            sendChanges = false;
        } else if (sendChanges && !(player instanceof EntityPlayerMP)) {
            sendChanges = false;
        }

        float toHeal = health / 8F;
        List<EnumPlayerPart> shuffled = new ArrayList<>(PARTS);
        Collections.shuffle(shuffled);
        List<AbstractDamageablePart> damageableParts = new ArrayList<>(shuffled.size());
        for (EnumPlayerPart part : shuffled) {
            damageableParts.add(damageModel.getFromEnum(part));
        }
        damageableParts.sort(Comparator.comparingDouble(value -> value.getMaxHealth() - value.currentHealth));
        float[] healingDone = new float[8];

        for (int i = 0; i < 8; i++) {
            AbstractDamageablePart part = damageableParts.get(i);
            float diff = toHeal - part.heal(toHeal, player, !player.worldObj.isRemote);
            diff = Math.round(diff * 10000.0F) / 10000.0F;
            healingDone[part.part.id - 1] = diff;

            health -= diff;
            if (i < 7) {
                toHeal = health / (7F - i);
            }
        }

        if (sendChanges) {
            FirstAid.NETWORKING.sendTo(new MessageAddHealth(healingDone), (EntityPlayerMP) player);
        }
    }

    public static void distributeHealth(float health, EntityPlayer player, boolean sendChanges) {
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        distribute(health, damageModel, player, sendChanges);
    }
}
