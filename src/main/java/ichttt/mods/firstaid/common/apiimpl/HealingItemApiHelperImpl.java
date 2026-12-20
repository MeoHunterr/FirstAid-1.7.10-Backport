package ichttt.mods.firstaid.common.apiimpl;

import javax.annotation.Nonnull;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.item.HealingItemApiHelper;
import ichttt.mods.firstaid.api.item.ItemHealing;

public class HealingItemApiHelperImpl extends HealingItemApiHelper {

    public static final HealingItemApiHelperImpl INSTANCE = new HealingItemApiHelperImpl();

    @Nonnull
    @Override
    public ItemStack onItemRightClick(ItemHealing itemHealing, ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) {
            FirstAid.proxy.showGuiApplyHealth();
        }
        return stack;
    }

    @Override
    public CreativeTabs getFirstAidTab() {
        return FirstAid.creativeTab;
    }
}
