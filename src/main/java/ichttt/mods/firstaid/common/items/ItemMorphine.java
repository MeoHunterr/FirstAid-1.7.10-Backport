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
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;

public class ItemMorphine extends Item {

    public ItemMorphine() {
        setMaxStackSize(16);
        setUnlocalizedName("morphine");
        setTextureName(FirstAid.MODID + ":morphine");
        setCreativeTab(FirstAid.creativeTab);
    }

    @Override
    public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        if (!world.isRemote) {
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
            if (damageModel != null) {
                damageModel.applyMorphine(player);
                if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).playerNetServerHandler != null) {
                    FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(damageModel, false), (EntityPlayerMP) player);
                }
            }
        }
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
        return stack.stackSize <= 0 ? null : stack;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.eat;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 40;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        player.setItemInUse(stack, this.getMaxItemUseDuration(stack));
        return stack;
    }
}
