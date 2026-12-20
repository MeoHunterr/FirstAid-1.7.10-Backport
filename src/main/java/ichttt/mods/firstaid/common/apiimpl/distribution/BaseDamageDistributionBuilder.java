package ichttt.mods.firstaid.common.apiimpl.distribution;

import java.util.function.Predicate;

import net.minecraft.util.DamageSource;

import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.distribution.IDamageDistributionBuilder;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;

public abstract class BaseDamageDistributionBuilder implements IDamageDistributionBuilder {

    protected abstract IDamageDistribution build();

    @Override
    public void registerStatic(DamageSource... sources) {
        if (sources == null || sources.length == 0) {
            return;
        }
        IDamageDistribution distribution = build();
        for (DamageSource source : sources) {
            if (source != null && source.damageType != null) {
                FirstAidRegistryImpl.INSTANCE.registerDistributionStatic(source.damageType, distribution);
            }
        }
    }

    @Override
    public void registerStatic(String... damageTypes) {
        if (damageTypes == null || damageTypes.length == 0) {
            return;
        }
        IDamageDistribution distribution = build();
        for (String damageType : damageTypes) {
            if (damageType != null) {
                FirstAidRegistryImpl.INSTANCE.registerDistributionStatic(damageType, distribution);
            }
        }
    }

    @Override
    public void registerDynamic(Predicate<DamageSource> matcher) {
        if (matcher == null) {
            return;
        }
        FirstAidRegistryImpl.INSTANCE.registerDistributionDynamic(matcher, build());
    }
}
