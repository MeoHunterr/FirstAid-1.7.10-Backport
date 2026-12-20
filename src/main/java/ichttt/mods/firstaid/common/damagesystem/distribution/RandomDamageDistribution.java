package ichttt.mods.firstaid.common.damagesystem.distribution;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;

import org.apache.commons.lang3.tuple.Pair;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.util.CommonUtils;

public class RandomDamageDistribution extends DamageDistribution {

    public static final RandomDamageDistribution NEAREST_NOKILL = new RandomDamageDistribution(true, true);
    public static final RandomDamageDistribution NEAREST_KILL = new RandomDamageDistribution(true, false);
    public static final RandomDamageDistribution ANY_NOKILL = new RandomDamageDistribution(false, true);
    public static final RandomDamageDistribution ANY_KILL = new RandomDamageDistribution(false, false);

    private static final Random RANDOM = new Random();
    private final boolean nearestFirst;
    private final boolean tryNoKill;

    public static RandomDamageDistribution getDefault() {
        return FirstAid.useFriendlyRandomDistribution ? NEAREST_NOKILL : NEAREST_KILL;
    }

    public RandomDamageDistribution(boolean nearestFirst, boolean tryNoKill) {
        this.nearestFirst = nearestFirst;
        this.tryNoKill = tryNoKill;
    }

    @Override
    protected float minHealth(@Nonnull EntityPlayer player, @Nonnull AbstractDamageablePart playerPart) {
        if (tryNoKill && playerPart.canCauseDeath) {
            return 1F;
        }
        return 0F;
    }

    @Override
    @Nonnull
    protected List<Pair<Integer, EnumPlayerPart[]>> getPartList() {
        if (nearestFirst) {
            int startValue = RANDOM.nextInt(4);
            return addAllRandom(startValue, RANDOM.nextBoolean());
        } else {
            List<Pair<Integer, EnumPlayerPart[]>> partList = new ArrayList<Pair<Integer, EnumPlayerPart[]>>(4);
            List<Integer> slots = new ArrayList<Integer>(4);
            for (int slot : CommonUtils.ARMOR_SLOTS) {
                slots.add(Integer.valueOf(slot));
            }
            Collections.shuffle(slots, RANDOM);
            for (Integer slot : slots) {
                List<EnumPlayerPart> parts = new ArrayList<EnumPlayerPart>(CommonUtils.SLOT_TO_PARTS.get(slot));
                Collections.shuffle(parts, RANDOM);
                partList.add(Pair.of(slot, parts.toArray(new EnumPlayerPart[0])));
            }
            return partList;
        }
    }

    public static List<Pair<Integer, EnumPlayerPart[]>> addAllRandom(int startValue, boolean up) {
        List<Pair<Integer, EnumPlayerPart[]>> partList = new ArrayList<Pair<Integer, EnumPlayerPart[]>>(4);
        for (int i = 0; i < CommonUtils.ARMOR_SLOTS.length; i++) {
            int posInArray = Math.abs(i - (up ? 0 : 3)) + startValue;
            if (posInArray > 3) {
                posInArray -= 4;
            }
            int slot = CommonUtils.ARMOR_SLOTS[posInArray];
            List<EnumPlayerPart> parts = new ArrayList<EnumPlayerPart>(CommonUtils.SLOT_TO_PARTS.get(slot));
            Collections.shuffle(parts, RANDOM);
            partList.add(Pair.of(Integer.valueOf(slot), parts.toArray(new EnumPlayerPart[0])));
        }
        return partList;
    }
}
