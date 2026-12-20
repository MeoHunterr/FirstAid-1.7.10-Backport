package ichttt.mods.firstaid.common.items;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageResync;

public class ItemMorphine extends Item {

    public ItemMorphine() {
        setMaxStackSize(16);
        setUnlocalizedName("morphine");
        setTextureName(FirstAid.MODID + ":morphine");
        setCreativeTab(FirstAid.creativeTab);
    }

    @Override
    public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
        if (player != null) {
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
            if (damageModel != null) {
                if (!world.isRemote) {
                    damageModel.applyMorphine();
                    if (player instanceof EntityPlayerMP) {
                        FirstAid.NETWORKING.sendTo(new MessageResync(damageModel), (EntityPlayerMP) player);
                    }
                }
            }
            if (!player.capabilities.isCreativeMode) {
                stack.stackSize--;
            }
        }
        return stack;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.eat;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        player.setItemInUse(stack, this.getMaxItemUseDuration(stack));
        return stack;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 40;
    }
}
