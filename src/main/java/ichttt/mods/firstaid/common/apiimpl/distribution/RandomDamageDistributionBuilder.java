package ichttt.mods.firstaid.common.apiimpl.distribution;

import javax.annotation.Nonnull;

import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.distribution.IRandomDamageDistributionBuilder;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;

public class RandomDamageDistributionBuilder extends BaseDamageDistributionBuilder
    implements IRandomDamageDistributionBuilder {

    private boolean nearestFirst = false;
    private boolean tryNoKill = false;

    @Nonnull
    @Override
    public IRandomDamageDistributionBuilder useNearestFirst() {
        this.nearestFirst = true;
        return this;
    }

    @Nonnull
    @Override
    public IRandomDamageDistributionBuilder tryNoKill() {
        this.tryNoKill = true;
        return this;
    }

    @Override
    protected IDamageDistribution build() {
        if (nearestFirst) {
            return tryNoKill ? RandomDamageDistribution.NEAREST_NOKILL : RandomDamageDistribution.NEAREST_KILL;
        }
        return tryNoKill ? RandomDamageDistribution.ANY_NOKILL : RandomDamageDistribution.ANY_KILL;
    }
}
