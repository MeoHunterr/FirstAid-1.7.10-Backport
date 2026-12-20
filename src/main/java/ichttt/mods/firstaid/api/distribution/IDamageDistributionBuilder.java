package ichttt.mods.firstaid.api.distribution;

import java.util.function.Predicate;

import net.minecraft.util.DamageSource;

public interface IDamageDistributionBuilder {

    void registerStatic(DamageSource... sources);

    void registerStatic(String... damageTypes);

    void registerDynamic(Predicate<DamageSource> matcher);
}
