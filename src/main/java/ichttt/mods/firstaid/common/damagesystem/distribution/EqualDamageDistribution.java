package ichttt.mods.firstaid.common.damagesystem.distribution;

import java.lang.reflect.Method;

import javax.annotation.Nonnull;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.stats.StatList;
import net.minecraft.util.DamageSource;

import cpw.mods.fml.relauncher.ReflectionHelper;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;
import ichttt.mods.firstaid.common.util.ArmorUtils;
import ichttt.mods.firstaid.common.util.CommonUtils;

public class EqualDamageDistribution implements IDamageDistribution {

    private static final Method APPLY_POTION_DAMAGE = findApplyPotionMethod();

    private final boolean tryNoKill;
    private final float reductionMultiplier;

    public EqualDamageDistribution(boolean tryNoKill, float reductionMultiplier) {
        this.tryNoKill = tryNoKill;
        this.reductionMultiplier = reductionMultiplier;
    }

    private float reduceDamage(float originalDamage, EntityPlayer player, DamageSource source) {
        float damage = originalDamage;
        for (int slot : CommonUtils.ARMOR_SLOTS) {
            damage = ArmorUtils.applyArmor(player, player.getCurrentArmor(slot), source, damage, slot);
            if (damage <= 0F) {
                return 0F;
            }
        }
        damage = applyPotionCalculations(player, source, damage);
        if (damage <= 0F) {
            return 0F;
        }
        float reduction = originalDamage - damage;
        if (reduction > 0F) {
            reduction *= reductionMultiplier;
        }
        damage = originalDamage - reduction;
        return Math.max(0F, damage);
    }

    private float applyPotionCalculations(EntityPlayer player, DamageSource source, float damage) {
        if (APPLY_POTION_DAMAGE != null) {
            try {
                return ((Float) APPLY_POTION_DAMAGE.invoke(player, source, Float.valueOf(damage))).floatValue();
            } catch (Exception e) {
                FirstAid.LOG.error("Could not invoke applyPotionDamageCalculations!", e);
            }
        }
        return ArmorUtils.applyGlobalPotionModifiers(player, source, damage);
    }

    private float distributeOnParts(float damage, AbstractPlayerDamageModel damageModel, EntityPlayer player,
        boolean tryNoKillThisRound) {
        float minHealth = tryNoKillThisRound ? 1F : 0F;
        int count = 0;
        for (AbstractDamageablePart part : damageModel) {
            if (part.currentHealth > minHealth) {
                count++;
            }
        }
        if (count == 0) {
            return damage;
        }

        boolean applyDebuffs = !(FirstAid.MORPHINE != null && player.isPotionActive(FirstAid.MORPHINE))
            && damageModel.getMorphineTicks(player) <= 0;
        float damageLeft = damage;
        int divCount = count;
        int iterations = 0;
        float prevDamageLeft;
        do {
            prevDamageLeft = damageLeft;
            float toDamage = damageLeft / divCount;
            divCount = 0;
            damageLeft = 0F;
            for (AbstractDamageablePart part : damageModel) {
                if (part.currentHealth > minHealth) {
                    float leftFromPart = part.damage(toDamage, player, applyDebuffs, minHealth);
                    damageLeft += leftFromPart;
                    if (part.currentHealth > minHealth) {
                        divCount++;
                    }
                }
            }
            iterations++;
        } while (damageLeft > 0.001F && divCount > 0
            && Math.abs(prevDamageLeft - damageLeft) > 0.001F
            && iterations < 50);

        return Math.max(0F, damageLeft);
    }

    @Override
    public float distributeDamage(float damage, @Nonnull EntityPlayer player, @Nonnull DamageSource source,
        boolean addStat) {
        if (Float.isNaN(damage) || Float.isInfinite(damage) || damage <= 0F) {
            return 0F;
        }
        damage = reduceDamage(damage, player, source);
        if (damage <= 0F) {
            return 0F;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return damage;
        }

        float effectiveDmg = damage;
        float damageLeft = distributeOnParts(damage, damageModel, player, tryNoKill);
        if (damageLeft > 0F && tryNoKill) {
            damageLeft = distributeOnParts(damageLeft, damageModel, player, false);
        }

        if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).playerNetServerHandler != null) {
            FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(damageModel, false), (EntityPlayerMP) player);
        }
        effectiveDmg = effectiveDmg - damageLeft;
        if (addStat && effectiveDmg > 0F) {
            player.addStat(StatList.damageTakenStat, Math.round(effectiveDmg * 10.0F));
        }
        if (FirstAidConfig.debug) {
            FirstAid.LOG.info("EqualDamageDistribution dealt {}, left {}", effectiveDmg, damageLeft);
        }
        return damageLeft;
    }

    @Override
    public boolean skipGlobalPotionModifiers() {
        return true;
    }

    private static Method findApplyPotionMethod() {
        try {
            return ReflectionHelper.findMethod(
                EntityLivingBase.class,
                null,
                new String[] { "applyPotionDamageCalculations", "func_70672_c" },
                DamageSource.class,
                float.class);
        } catch (Exception e) {
            return null;
        }
    }
}
