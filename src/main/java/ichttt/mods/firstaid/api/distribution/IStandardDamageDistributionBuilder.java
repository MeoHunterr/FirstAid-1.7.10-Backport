package ichttt.mods.firstaid.api.distribution;

import javax.annotation.Nonnull;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;

public interface IStandardDamageDistributionBuilder extends IDamageDistributionBuilder {

    @Nonnull
    IStandardDamageDistributionBuilder addDistributionLayer(int armorSlot, @Nonnull EnumPlayerPart... parts);

    @Nonnull
    IStandardDamageDistributionBuilder ignoreOrder();

    @Nonnull
    IStandardDamageDistributionBuilder disableNeighbourRestDistribution();
}
