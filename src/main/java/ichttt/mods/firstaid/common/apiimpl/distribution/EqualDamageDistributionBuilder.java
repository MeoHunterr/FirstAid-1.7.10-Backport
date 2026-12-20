package ichttt.mods.firstaid.common.apiimpl.distribution;

import javax.annotation.Nonnull;

import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.distribution.IEqualDamageDistributionBuilder;
import ichttt.mods.firstaid.common.damagesystem.distribution.EqualDamageDistribution;

public class EqualDamageDistributionBuilder extends BaseDamageDistributionBuilder
    implements IEqualDamageDistributionBuilder {

    private boolean tryNoKill = false;
    private float reductionMultiplier = 1.0F;

    @Nonnull
    @Override
    public IEqualDamageDistributionBuilder tryNoKill() {
        this.tryNoKill = true;
        return this;
    }

    @Nonnull
    @Override
    public IEqualDamageDistributionBuilder reductionMultiplier(float multiplier) {
        if (multiplier <= 0F) {
            throw new IllegalArgumentException("multiplier must be greater than 0!");
        }
        this.reductionMultiplier = multiplier;
        return this;
    }

    @Override
    protected IDamageDistribution build() {
        return new EqualDamageDistribution(tryNoKill, reductionMultiplier);
    }
}
