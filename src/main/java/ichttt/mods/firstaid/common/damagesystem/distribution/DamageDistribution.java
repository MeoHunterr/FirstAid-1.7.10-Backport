package ichttt.mods.firstaid.common.damagesystem.distribution;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatList;
import net.minecraft.util.DamageSource;

import org.apache.commons.lang3.tuple.Pair;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageReceiveDamage;
import ichttt.mods.firstaid.common.util.ArmorUtils;

public abstract class DamageDistribution implements IDamageDistribution {

    protected float minHealth(@Nonnull EntityPlayer player, @Nonnull AbstractDamageablePart part) {
        return 0F;
    }

    protected float distributeDamageOnParts(float damage, @Nonnull AbstractPlayerDamageModel damageModel,
        @Nonnull EnumPlayerPart[] enumParts, @Nonnull EntityPlayer player, boolean addStat) {
        ArrayList<AbstractDamageablePart> damageableParts = new ArrayList<>(enumParts.length);
        for (EnumPlayerPart part : enumParts) {
            damageableParts.add(damageModel.getFromEnum(part));
        }
        Collections.shuffle(damageableParts);
        for (AbstractDamageablePart part : damageableParts) {
            float minHealth = minHealth(player, part);
            if (player instanceof EntityPlayerMP) {
                FirstAid.NETWORKING
                    .sendTo(new MessageReceiveDamage(part.part, damage, minHealth), (EntityPlayerMP) player);
            }
            float dmgDone = damage - part.damage(damage, player, damageModel.getMorphineTicks() == 0, minHealth);
            if (addStat) {
                player.addStat(StatList.damageTakenStat, Math.round(dmgDone * 10.0F));
            }
            damage -= dmgDone;
            if (damage == 0F) {
                break;
            } else if (damage < 0F) {
                FirstAid.LOG.error("Got negative damage {} left during distribution", damage);
                damage = 0F;
                break;
            }
        }
        return damage;
    }

    @Nonnull
    protected abstract List<Pair<Integer, EnumPlayerPart[]>> getPartList();

    @Override
    public float distributeDamage(float damage, @Nonnull EntityPlayer player, @Nonnull DamageSource source,
        boolean addStat) {
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null || damage <= 0F) {
            return 0F;
        }
        for (Pair<Integer, EnumPlayerPart[]> pair : getPartList()) {
            int slot = pair.getLeft();
            ItemStack armorStack = player.getCurrentArmor(slot);
            damage = ArmorUtils.applyArmor(player, armorStack, source, damage, slot);
            if (damage <= 0F) {
                return 0F;
            }
            armorStack = player.getCurrentArmor(slot);
            damage = ArmorUtils.applyEnchantmentModifiers(armorStack, source, damage);
            if (damage <= 0F) {
                return 0F;
            }
            damage = distributeDamageOnParts(damage, damageModel, pair.getRight(), player, addStat);
            if (damage <= 0F) {
                break;
            }
        }
        return damage;
    }
}
