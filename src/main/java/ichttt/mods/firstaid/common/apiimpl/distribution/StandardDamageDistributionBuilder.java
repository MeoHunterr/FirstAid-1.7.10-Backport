package ichttt.mods.firstaid.common.apiimpl.distribution;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;

import org.apache.commons.lang3.tuple.Pair;

import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.distribution.IStandardDamageDistributionBuilder;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.damagesystem.distribution.StandardDamageDistribution;

public class StandardDamageDistributionBuilder extends BaseDamageDistributionBuilder
    implements IStandardDamageDistributionBuilder {

    private final List<Pair<Integer, EnumPlayerPart[]>> partList = new ArrayList<Pair<Integer, EnumPlayerPart[]>>();
    private boolean shuffle = false;
    private boolean doNeighbours = true;

    @Nonnull
    @Override
    public IStandardDamageDistributionBuilder addDistributionLayer(int armorSlot, @Nonnull EnumPlayerPart... parts) {
        partList.add(Pair.of(Integer.valueOf(armorSlot), parts));
        return this;
    }

    @Nonnull
    @Override
    public IStandardDamageDistributionBuilder ignoreOrder() {
        this.shuffle = true;
        return this;
    }

    @Nonnull
    @Override
    public IStandardDamageDistributionBuilder disableNeighbourRestDistribution() {
        this.doNeighbours = false;
        return this;
    }

    @Override
    protected IDamageDistribution build() {
        if (partList.isEmpty()) {
            throw new IllegalArgumentException("Missing parts!");
        }
        return new StandardDamageDistribution(partList, shuffle, doNeighbours);
    }
}
