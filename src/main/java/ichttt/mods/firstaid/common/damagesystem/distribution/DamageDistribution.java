package ichttt.mods.firstaid.common.damagesystem.distribution;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.stats.StatList;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.MinecraftForge;

import org.apache.commons.lang3.tuple.Pair;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.event.FirstAidLivingDamageEvent;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;
import ichttt.mods.firstaid.common.network.MessageUpdatePart;
import ichttt.mods.firstaid.common.util.ArmorUtils;
import ichttt.mods.firstaid.common.util.CommonUtils;

public abstract class DamageDistribution implements IDamageDistribution {

    public static float handleDamageTaken(@Nonnull IDamageDistribution damageDistribution,
        @Nonnull AbstractPlayerDamageModel damageModel, float damage, @Nonnull EntityPlayer player,
        @Nonnull DamageSource source, boolean addStat, boolean redistributeIfLeft) {
        return handleDamageTaken(
            damageDistribution,
            damageModel,
            damage,
            player,
            source,
            addStat,
            redistributeIfLeft,
            false);
    }

    public static float handleDamageTaken(@Nonnull IDamageDistribution damageDistribution,
        @Nonnull AbstractPlayerDamageModel damageModel, float damage, @Nonnull EntityPlayer player,
        @Nonnull DamageSource source, boolean addStat, boolean redistributeIfLeft, boolean triggerOnDeath) {
        if (Float.isNaN(damage) || Float.isInfinite(damage) || damage <= 0F) {
            return 0F;
        }
        if (FirstAidConfig.debug) {
            FirstAid.LOG.info(
                "---DAMAGE TAKEN--- {} dmg with source {} via {}",
                damage,
                source.damageType,
                damageDistribution.getClass()
                    .getSimpleName());
        }

        NBTTagCompound beforeCache = damageModel.serializeNBT();
        if (!damageDistribution.skipGlobalPotionModifiers()) {
            damage = ArmorUtils.applyGlobalPotionModifiers(player, source, damage);
        }
        if (damage != 0.0F) {
            player.addExhaustion(source.getHungerDamage());
            player.func_110142_aN()
                .func_94547_a(source, player.getHealth(), damage);
        }

        float left = damageDistribution.distributeDamage(damage, player, source, addStat);
        if (left > 0F && redistributeIfLeft) {
            boolean hasTriedNoKill = damageDistribution == RandomDamageDistribution.NEAREST_NOKILL
                || damageDistribution == RandomDamageDistribution.ANY_NOKILL;
            IDamageDistribution firstFallback = hasTriedNoKill ? RandomDamageDistribution.NEAREST_KILL
                : RandomDamageDistribution.getDefault();
            left = firstFallback.distributeDamage(left, player, source, addStat);
            if (left > 0F && !hasTriedNoKill) {
                left = RandomDamageDistribution.NEAREST_KILL.distributeDamage(left, player, source, addStat);
            }
        }

        PlayerDamageModel beforeModel = PlayerDamageModel.create();
        beforeModel.deserializeNBT(beforeCache);
        FirstAidLivingDamageEvent event = new FirstAidLivingDamageEvent(player, damageModel, beforeModel, source, left);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            damageModel.deserializeNBT(beforeCache);
            if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).playerNetServerHandler != null) {
                FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(damageModel, false), (EntityPlayerMP) player);
            }
            if (FirstAidConfig.debug) {
                FirstAid.LOG.info("---DAMAGE CANCELED BY FirstAidLivingDamageEvent---");
            }
            return 0F;
        }

        if (damageModel.isDead(player)) {
            CommonUtils.killPlayer(player, source, triggerOnDeath);
        }
        return left;
    }

    protected float minHealth(@Nonnull EntityPlayer player, @Nonnull AbstractDamageablePart part) {
        return 0F;
    }

    protected float distributeDamageOnParts(float damage, @Nonnull AbstractPlayerDamageModel damageModel,
        @Nonnull EnumPlayerPart[] enumParts, @Nonnull EntityPlayer player, boolean addStat) {
        ArrayList<AbstractDamageablePart> damageableParts = new ArrayList<AbstractDamageablePart>(enumParts.length);
        for (EnumPlayerPart part : enumParts) {
            damageableParts.add(damageModel.getFromEnum(part));
        }
        Collections.shuffle(damageableParts);
        boolean applyDebuffs = !isMorphineActive(player, damageModel);
        for (AbstractDamageablePart part : damageableParts) {
            float minHealthAfterDamage = minHealth(player, part);
            float dmgDone = damage - part.damage(damage, player, applyDebuffs, minHealthAfterDamage);
            if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).playerNetServerHandler != null) {
                FirstAid.NETWORKING.sendTo(new MessageUpdatePart(part), (EntityPlayerMP) player);
            }
            if (addStat) {
                player.addStat(StatList.damageTakenStat, Math.round(dmgDone * 10.0F));
            }
            damage -= dmgDone;
            if (damage <= 0F) {
                damage = 0F;
                break;
            }
        }
        return damage;
    }

    private static boolean isMorphineActive(@Nonnull EntityPlayer player,
        @Nonnull AbstractPlayerDamageModel damageModel) {
        if (FirstAid.MORPHINE != null && player.isPotionActive(FirstAid.MORPHINE)) {
            return true;
        }
        return damageModel.getMorphineTicks(player) > 0;
    }

    @Nonnull
    protected abstract List<Pair<Integer, EnumPlayerPart[]>> getPartList();

    @Override
    public float distributeDamage(float damage, @Nonnull EntityPlayer player, @Nonnull DamageSource source,
        boolean addStat) {
        if (Float.isNaN(damage) || Float.isInfinite(damage) || damage <= 0F) {
            return 0F;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return damage;
        }
        if (FirstAidConfig.debug) {
            FirstAid.LOG.info("Starting distribution of {} damage...", damage);
        }

        for (Pair<Integer, EnumPlayerPart[]> pair : getPartList()) {
            int slot = pair.getLeft()
                .intValue();
            EnumPlayerPart[] parts = pair.getRight();
            if (Arrays.stream(parts)
                .map(damageModel::getFromEnum)
                .noneMatch(part -> part.currentHealth > minHealth(player, part))) {
                if (FirstAidConfig.debug) {
                    FirstAid.LOG.info("Skipping slot {} because all parts are at minHealth", slot);
                }
                continue;
            }

            float originalDamage = damage;
            ItemStack armorStack = CommonUtils.isValidArmorSlot(slot) ? player.getCurrentArmor(slot) : null;
            damage = ArmorUtils.applyArmor(player, armorStack, source, damage, slot);
            if (damage <= 0F) {
                return 0F;
            }
            damage = ArmorUtils.applyEnchantmentModifiers(player, armorStack, source, damage);
            if (damage <= 0F) {
                return 0F;
            }

            float dmgAfterReduce = damage;
            damage = distributeDamageOnParts(damage, damageModel, parts, player, addStat);
            if (damage <= 0F) {
                break;
            }
            // Unscale overflow damage before passing it to the next armor slot
            if (dmgAfterReduce > 0F) {
                float absorbFactor = originalDamage / dmgAfterReduce;
                float damageDistributed = dmgAfterReduce - damage;
                damage = originalDamage - (damageDistributed * absorbFactor);
                if (damage < 0F) {
                    damage = 0F;
                }
            }
        }
        return damage;
    }
}
