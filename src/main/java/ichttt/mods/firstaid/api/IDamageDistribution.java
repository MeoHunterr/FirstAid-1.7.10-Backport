package ichttt.mods.firstaid.api;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;

public interface IDamageDistribution {

    float distributeDamage(float damage, @Nonnull EntityPlayer player, @Nonnull DamageSource source, boolean addStat);

    default boolean skipGlobalPotionModifiers() {
        return false;
    }
}
