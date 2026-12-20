package ichttt.mods.firstaid.common.damagesystem.distribution;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;

import org.apache.commons.lang3.tuple.Pair;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;

public class StandardDamageDistribution extends DamageDistribution {

    private final List<Pair<Integer, EnumPlayerPart[]>> partList;

    public StandardDamageDistribution(List<Pair<Integer, EnumPlayerPart[]>> partList) {
        this.partList = partList;
    }

    @Override
    @Nonnull
    protected List<Pair<Integer, EnumPlayerPart[]>> getPartList() {
        return partList;
    }

    @Override
    public float distributeDamage(float damage, @Nonnull EntityPlayer player, @Nonnull DamageSource source,
        boolean addStat) {
        float rest = super.distributeDamage(damage, player, source, addStat);
        if (rest > 0F && !partList.isEmpty()) {
            EnumPlayerPart[] parts = partList.get(partList.size() - 1)
                .getRight();
            EnumPlayerPart anchorPart = null;
            for (EnumPlayerPart candidate : parts) {
                if (!candidate.getNeighbours()
                    .isEmpty()) {
                    anchorPart = candidate;
                    break;
                }
            }
            if (anchorPart != null) {
                List<EnumPlayerPart> neighbours = new ArrayList<>();
                for (EnumPlayerPart neighbour : anchorPart.getNeighbours()) {
                    if (!containsPart(neighbour)) {
                        neighbours.add(neighbour);
                    }
                }
                for (EnumPlayerPart part : neighbours) {
                    rest = new PreferredDamageDistribution(part).distributeDamage(rest, player, source, addStat);
                    if (rest <= 0F) {
                        break;
                    }
                }
            }
        }
        return rest;
    }

    private boolean containsPart(EnumPlayerPart target) {
        for (Pair<Integer, EnumPlayerPart[]> pair : partList) {
            for (EnumPlayerPart part : pair.getRight()) {
                if (part == target) {
                    return true;
                }
            }
        }
        return false;
    }
}
