package ichttt.mods.firstaid.common.items;

import java.util.function.Function;

import net.minecraft.item.ItemStack;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.item.ItemHealing;

public class DefaultItemHealing extends ItemHealing {

    public DefaultItemHealing(String name, Function<ItemStack, AbstractPartHealer> healerFunction,
        Function<ItemStack, Integer> time) {
        super(healerFunction, time);
        setMaxStackSize(16);
        setUnlocalizedName(name);
        setTextureName(FirstAid.MODID + ":" + name);
    }
}
