package ichttt.mods.firstaid.common.damagesystem.distribution;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;

import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;

public class DirectDamageDistribution implements IDamageDistribution {

    private final EnumPlayerPart part;
    private final boolean debuff;

    public DirectDamageDistribution(EnumPlayerPart part, boolean debuff) {
        this.part = part;
        this.debuff = debuff;
    }

    @Override
    public float distributeDamage(float damage, @Nonnull EntityPlayer player, @Nonnull DamageSource source,
        boolean addStat) {
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return damage;
        }
        return damageModel.getFromEnum(part)
            .damage(damage, player, debuff);
    }
}
