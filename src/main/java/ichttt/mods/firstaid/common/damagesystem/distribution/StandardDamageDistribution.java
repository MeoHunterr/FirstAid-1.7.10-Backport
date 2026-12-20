package ichttt.mods.firstaid.common.damagesystem.distribution;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;

import org.apache.commons.lang3.tuple.Pair;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;

public class StandardDamageDistribution extends DamageDistribution {

    private final List<Pair<Integer, EnumPlayerPart[]>> partList;
    private final boolean shuffle;
    private final boolean doNeighbours;
    private final EnumSet<EnumPlayerPart> blockedParts;

    public StandardDamageDistribution(List<Pair<Integer, EnumPlayerPart[]>> partList) {
        this(partList, false, true);
    }

    public StandardDamageDistribution(List<Pair<Integer, EnumPlayerPart[]>> partList, boolean shuffle,
        boolean doNeighbours) {
        this(partList, shuffle, doNeighbours, EnumSet.noneOf(EnumPlayerPart.class));
    }

    private StandardDamageDistribution(List<Pair<Integer, EnumPlayerPart[]>> partList, boolean shuffle,
        boolean doNeighbours, EnumSet<EnumPlayerPart> blockedParts) {
        this.partList = new ArrayList<Pair<Integer, EnumPlayerPart[]>>(partList);
        this.shuffle = shuffle;
        this.doNeighbours = doNeighbours;
        this.blockedParts = EnumSet.copyOf(blockedParts);
        for (Pair<Integer, EnumPlayerPart[]> pair : partList) {
            int expectedSlot = pair.getLeft()
                .intValue();
            for (EnumPlayerPart part : pair.getRight()) {
                if (part.armorSlot != expectedSlot) {
                    throw new RuntimeException(
                        part + " is not a member of armor slot " + expectedSlot + " (expected " + part.armorSlot + ")");
                }
            }
        }
    }

    @Override
    @Nonnull
    protected List<Pair<Integer, EnumPlayerPart[]>> getPartList() {
        if (this.shuffle) {
            Collections.shuffle(this.partList);
        }
        return this.partList;
    }

    @Override
    public float distributeDamage(float damage, @Nonnull EntityPlayer player, @Nonnull DamageSource source,
        boolean addStat) {
        float rest = super.distributeDamage(damage, player, source, addStat);
        if (rest > 0F && doNeighbours) {
            EnumSet<EnumPlayerPart> localBlocked = EnumSet.copyOf(this.blockedParts);
            for (Pair<Integer, EnumPlayerPart[]> pair : this.partList) {
                localBlocked.addAll(Arrays.asList(pair.getRight()));
            }
            for (int i = this.partList.size() - 1; i >= 0; i--) {
                EnumPlayerPart[] parts = this.partList.get(i)
                    .getRight();
                List<EnumPlayerPart> neighbours = new ArrayList<EnumPlayerPart>();
                for (EnumPlayerPart part : parts) {
                    for (EnumPlayerPart neighbour : part.getNeighbours()) {
                        if (!localBlocked.contains(neighbour) && !neighbours.contains(neighbour)) {
                            neighbours.add(neighbour);
                        }
                    }
                }
                if (!neighbours.isEmpty()) {
                    Collections.shuffle(neighbours);
                    Map<Integer, List<EnumPlayerPart>> slotMap = new LinkedHashMap<Integer, List<EnumPlayerPart>>();
                    for (EnumPlayerPart neighbour : neighbours) {
                        Integer slot = Integer.valueOf(neighbour.armorSlot);
                        List<EnumPlayerPart> list = slotMap.get(slot);
                        if (list == null) {
                            list = new ArrayList<EnumPlayerPart>();
                            slotMap.put(slot, list);
                        }
                        list.add(neighbour);
                    }
                    List<Pair<Integer, EnumPlayerPart[]>> neighbourDistributions = new ArrayList<Pair<Integer, EnumPlayerPart[]>>(
                        slotMap.size());
                    for (Map.Entry<Integer, List<EnumPlayerPart>> entry : slotMap.entrySet()) {
                        neighbourDistributions.add(
                            Pair.of(
                                entry.getKey(),
                                entry.getValue()
                                    .toArray(new EnumPlayerPart[0])));
                    }
                    StandardDamageDistribution remainingDistribution = new StandardDamageDistribution(
                        neighbourDistributions,
                        false,
                        true,
                        localBlocked);
                    rest = remainingDistribution.distributeDamage(rest, player, source, addStat);
                    localBlocked.addAll(remainingDistribution.blockedParts);
                    localBlocked.addAll(neighbours);
                    if (rest <= 0F) {
                        break;
                    }
                }
            }
        }
        return rest;
    }
}
