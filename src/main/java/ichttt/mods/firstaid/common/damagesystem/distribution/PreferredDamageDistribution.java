package ichttt.mods.firstaid.common.damagesystem.distribution;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nonnull;

import org.apache.commons.lang3.tuple.Pair;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.util.CommonUtils;

public class PreferredDamageDistribution extends DamageDistribution {

    private final int slot;

    public PreferredDamageDistribution(EnumPlayerPart preferred) {
        this.slot = preferred.armorSlot;
        List<EnumPlayerPart> parts = CommonUtils.SLOT_TO_PARTS.get(slot);
        if (parts == null || !parts.contains(preferred)) {
            throw new IllegalArgumentException("ArmorSlot " + slot + " is not valid for PlayerPart " + preferred);
        }
    }

    public PreferredDamageDistribution(int slot) {
        if (!CommonUtils.isValidArmorSlot(slot)) {
            throw new IllegalArgumentException("Invalid armor slot " + slot);
        }
        this.slot = slot;
    }

    @Nonnull
    @Override
    protected List<Pair<Integer, EnumPlayerPart[]>> getPartList() {
        List<EnumPlayerPart> parts = new ArrayList<>(CommonUtils.SLOT_TO_PARTS.get(slot));
        Collections.shuffle(parts);
        return Collections.singletonList(Pair.of(slot, parts.toArray(new EnumPlayerPart[0])));
    }
}
