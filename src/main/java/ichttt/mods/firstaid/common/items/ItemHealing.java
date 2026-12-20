package ichttt.mods.firstaid.common.items;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import ichttt.mods.firstaid.FirstAid;

public class ItemHealing extends Item {

    public ItemHealing(String name) {
        setMaxStackSize(16);
        setUnlocalizedName(name);
        setTextureName(FirstAid.MODID + ":" + name);
        setCreativeTab(FirstAid.creativeTab);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) {
            FirstAid.proxy.showGuiApplyHealth();
        }
        return stack;
    }
}
