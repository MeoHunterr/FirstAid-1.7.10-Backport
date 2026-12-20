package ichttt.mods.firstaid.api;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

import org.apache.commons.lang3.tuple.Pair;

import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.debuff.IDebuff;
import ichttt.mods.firstaid.api.debuff.builder.IDebuffBuilder;
import ichttt.mods.firstaid.api.enums.EnumDebuffSlot;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;

public abstract class FirstAidRegistry {

    @Nullable
    private static FirstAidRegistry instance;

    public static void setImpl(@Nonnull FirstAidRegistry registry) {
        instance = registry;
    }

    @Nullable
    public static FirstAidRegistry getImpl() {
        return instance;
    }

    @Deprecated
    public abstract void bindDamageSourceStandard(@Nonnull String damageType,
        @Nonnull List<Pair<Integer, EnumPlayerPart[]>> priorityTable);

    @Deprecated
    public abstract void bindDamageSourceRandom(@Nonnull String damageType, boolean nearestFirst, boolean tryNoKill);

    @Deprecated
    public abstract void bindDamageSourceCustom(@Nonnull String damageType,
        @Nonnull IDamageDistribution distributionTable);

    public abstract void registerDebuff(@Nonnull EnumDebuffSlot slot, @Nonnull IDebuffBuilder builder);

    public abstract void registerDebuff(@Nonnull EnumDebuffSlot slot, @Nonnull Supplier<IDebuff> debuffSupplier);

    @Deprecated
    public abstract void registerDebuff(@Nonnull EnumDebuffSlot slot, @Nonnull IDebuff debuff);

    public abstract void registerHealingType(@Nonnull Item item,
        @Nonnull Function<ItemStack, AbstractPartHealer> factory, @Nonnull Function<ItemStack, Integer> applyTime);

    @Deprecated
    public abstract void registerHealingType(@Nonnull Item item,
        @Nonnull Function<ItemStack, AbstractPartHealer> factory, int applyTime);

    @Nullable
    public abstract AbstractPartHealer getPartHealer(@Nullable ItemStack stack);

    @Nullable
    public abstract Integer getPartHealingTime(@Nullable ItemStack stack);

    @Nullable
    @Deprecated
    public abstract Integer getPartHealingTime(@Nullable Item item);

    @Nullable
    public abstract IDamageDistribution getDamageDistributionForSource(@Nullable DamageSource source);

    @Nonnull
    @Deprecated
    public abstract IDamageDistribution getDamageDistribution(@Nullable DamageSource source);

    @Nonnull
    public abstract IDebuff[] getDebuffs(@Nonnull EnumDebuffSlot slot);
}
