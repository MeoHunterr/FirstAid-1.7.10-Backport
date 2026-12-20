package ichttt.mods.firstaid.api.distribution;

import javax.annotation.Nonnull;

import ichttt.mods.firstaid.api.IDamageDistribution;

public abstract class DamageDistributionBuilderFactory {

    private static DamageDistributionBuilderFactory instance;

    public static void setInstance(DamageDistributionBuilderFactory factory) {
        instance = factory;
    }

    public static DamageDistributionBuilderFactory getInstance() {
        return instance;
    }

    @Nonnull
    public abstract IStandardDamageDistributionBuilder newStandardBuilder();

    @Nonnull
    public abstract IRandomDamageDistributionBuilder newRandomBuilder();

    @Nonnull
    public abstract IEqualDamageDistributionBuilder newEqualBuilder();

    @Nonnull
    public abstract ICustomDamageDistributionBuilder newCustomBuilder(@Nonnull IDamageDistribution distribution);
}
