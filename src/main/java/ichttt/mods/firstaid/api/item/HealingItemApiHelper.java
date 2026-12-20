package ichttt.mods.firstaid.api.item;

import javax.annotation.Nonnull;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public abstract class HealingItemApiHelper {

    public static HealingItemApiHelper INSTANCE;

    public static void setImpl(HealingItemApiHelper impl) {
        INSTANCE = impl;
    }

    public static HealingItemApiHelper getImpl() {
        return INSTANCE;
    }

    @Nonnull
    public abstract ItemStack onItemRightClick(ItemHealing itemHealing, ItemStack stack, World world,
        EntityPlayer player);

    public abstract CreativeTabs getFirstAidTab();
}
