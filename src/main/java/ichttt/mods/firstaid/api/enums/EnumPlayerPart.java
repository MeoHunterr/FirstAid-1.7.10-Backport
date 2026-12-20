package ichttt.mods.firstaid.api.enums;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import javax.annotation.Nonnull;

import com.google.common.collect.ImmutableList;

public enum EnumPlayerPart {

    HEAD(1, EnumPlayerPart.ARMOR_SLOT_HELMET),
    LEFT_ARM(2, EnumPlayerPart.ARMOR_SLOT_CHESTPLATE),
    LEFT_LEG(3, EnumPlayerPart.ARMOR_SLOT_LEGGINGS),
    LEFT_FOOT(4, EnumPlayerPart.ARMOR_SLOT_BOOTS),
    BODY(5, EnumPlayerPart.ARMOR_SLOT_CHESTPLATE),
    RIGHT_ARM(6, EnumPlayerPart.ARMOR_SLOT_CHESTPLATE),
    RIGHT_LEG(7, EnumPlayerPart.ARMOR_SLOT_LEGGINGS),
    RIGHT_FOOT(8, EnumPlayerPart.ARMOR_SLOT_BOOTS);

    public static final int ARMOR_SLOT_BOOTS = 0;
    public static final int ARMOR_SLOT_LEGGINGS = 1;
    public static final int ARMOR_SLOT_CHESTPLATE = 2;
    public static final int ARMOR_SLOT_HELMET = 3;

    public static final EnumPlayerPart[] VALUES = values();

    static {
        for (EnumPlayerPart value : VALUES) {
            List<EnumPlayerPart> neighbours = value.getNeighbours();
            if (neighbours.contains(value)) {
                throw new RuntimeException(value + " contains itself as a neighbour!");
            }
            if (neighbours.isEmpty()) {
                throw new RuntimeException(value + " does not have any neighbours!");
            }
            if (EnumSet.copyOf(neighbours)
                .size() != neighbours.size()) {
                throw new RuntimeException(value + " neighbours contain the same part multiple times!");
            }

            Set<EnumPlayerPart> hopefullyAllParts = EnumSet.copyOf(neighbours);
            int oldSize = -1;
            while (oldSize != hopefullyAllParts.size()) {
                oldSize = hopefullyAllParts.size();
                Set<EnumPlayerPart> neighboursOfNeighbours = EnumSet.noneOf(EnumPlayerPart.class);
                for (EnumPlayerPart part : hopefullyAllParts) {
                    neighboursOfNeighbours.addAll(part.getNeighbours());
                }
                hopefullyAllParts.addAll(neighboursOfNeighbours);
            }
            if (hopefullyAllParts.size() != VALUES.length) {
                throw new RuntimeException(
                    value + " could not reach all player parts "
                        + Arrays.toString(hopefullyAllParts.toArray(new EnumPlayerPart[0])));
            }
        }
    }

    public final byte id;
    public final int armorSlot;
    private ImmutableList<EnumPlayerPart> neighbours;

    EnumPlayerPart(int id, int armorSlot) {
        this.id = (byte) id;
        this.armorSlot = armorSlot;
    }

    public ImmutableList<EnumPlayerPart> getNeighbours() {
        if (neighbours == null) {
            synchronized (this) {
                if (neighbours == null) {
                    ImmutableList.Builder<EnumPlayerPart> builder = ImmutableList.builder();
                    builder.addAll(getNeighboursDown());
                    builder.addAll(getNeighboursUp());
                    builder.addAll(getNeighboursLeft());
                    builder.addAll(getNeighboursRight());
                    neighbours = builder.build();
                }
            }
        }
        return neighbours;
    }

    public static EnumPlayerPart fromID(int id) {
        switch (id) {
            case 1:
                return HEAD;
            case 2:
                return LEFT_ARM;
            case 3:
                return LEFT_LEG;
            case 4:
                return LEFT_FOOT;
            case 5:
                return BODY;
            case 6:
                return RIGHT_ARM;
            case 7:
                return RIGHT_LEG;
            case 8:
                return RIGHT_FOOT;
            default:
                throw new IndexOutOfBoundsException("Invalid id " + id);
        }
    }

    @Nonnull
    private List<EnumPlayerPart> getNeighboursUp() {
        switch (this) {
            case BODY:
                return singletonList(HEAD);
            case LEFT_LEG:
            case RIGHT_LEG:
                return singletonList(BODY);
            case LEFT_FOOT:
                return singletonList(LEFT_LEG);
            case RIGHT_FOOT:
                return singletonList(RIGHT_LEG);
            default:
                return emptyList();
        }
    }

    @Nonnull
    private List<EnumPlayerPart> getNeighboursDown() {
        switch (this) {
            case HEAD:
                return singletonList(BODY);
            case BODY:
                return Arrays.asList(LEFT_LEG, RIGHT_LEG);
            case LEFT_LEG:
                return singletonList(LEFT_FOOT);
            case RIGHT_LEG:
                return singletonList(RIGHT_FOOT);
            default:
                return emptyList();
        }
    }

    @Nonnull
    private List<EnumPlayerPart> getNeighboursLeft() {
        switch (this) {
            case RIGHT_ARM:
                return singletonList(BODY);
            case RIGHT_LEG:
                return singletonList(LEFT_LEG);
            case RIGHT_FOOT:
                return singletonList(LEFT_FOOT);
            case BODY:
                return singletonList(LEFT_ARM);
            default:
                return emptyList();
        }
    }

    @Nonnull
    private List<EnumPlayerPart> getNeighboursRight() {
        switch (this) {
            case LEFT_ARM:
                return singletonList(BODY);
            case LEFT_LEG:
                return singletonList(RIGHT_LEG);
            case LEFT_FOOT:
                return singletonList(RIGHT_FOOT);
            case BODY:
                return singletonList(RIGHT_ARM);
            default:
                return emptyList();
        }
    }

    @Deprecated
    public EnumPlayerPart getUp() {
        if (this.id == 1 || this.id == 5) {
            throw new IndexOutOfBoundsException("There is no part up from " + this.id);
        }
        return fromID(this.id - 1);
    }

    @Deprecated
    public EnumPlayerPart getDown() {
        if (this.id == 4 || this.id == 8) {
            throw new IndexOutOfBoundsException("There is no part down from " + this.id);
        }
        return fromID(this.id + 1);
    }

    @Deprecated
    public EnumPlayerPart getLeft() {
        return fromID(this.id - 4);
    }

    @Deprecated
    public EnumPlayerPart getRight() {
        return fromID(this.id + 4);
    }
}
