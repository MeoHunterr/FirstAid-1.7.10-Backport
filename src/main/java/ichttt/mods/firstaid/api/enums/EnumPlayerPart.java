package ichttt.mods.firstaid.api.enums;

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

    public final byte id;
    public final int armorSlot;
    private ImmutableList<EnumPlayerPart> neighbours;

    EnumPlayerPart(int id, int armorSlot) {
        this.id = (byte) id;
        this.armorSlot = armorSlot;
    }

    public ImmutableList<EnumPlayerPart> getNeighbours() {
        if (neighbours == null) {
            ImmutableList.Builder<EnumPlayerPart> builder = ImmutableList.builder();
            if (this.id != 5 && this.id != 1) {
                builder.add(getUp());
            }
            if (this.id != 4 && this.id != 8) {
                builder.add(getDown());
            }
            if (this.id > 4) {
                builder.add(getLeft());
            } else {
                builder.add(getRight());
            }
            neighbours = builder.build();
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

    public EnumPlayerPart getUp() {
        if (this.id == 1 || this.id == 5) {
            throw new IndexOutOfBoundsException("There is no part up from " + this.id);
        }
        return fromID(this.id - 1);
    }

    public EnumPlayerPart getDown() {
        if (this.id == 4 || this.id == 8) {
            throw new IndexOutOfBoundsException("There is no part down from " + this.id);
        }
        return fromID(this.id + 1);
    }

    public EnumPlayerPart getLeft() {
        return fromID(this.id - 4);
    }

    public EnumPlayerPart getRight() {
        return fromID(this.id + 4);
    }
}
