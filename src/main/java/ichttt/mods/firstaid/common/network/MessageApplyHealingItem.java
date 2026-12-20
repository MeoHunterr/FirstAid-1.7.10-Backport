package ichttt.mods.firstaid.common.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import io.netty.buffer.ByteBuf;

public class MessageApplyHealingItem implements IMessage {

    private EnumPlayerPart part;

    public MessageApplyHealingItem() {}

    public MessageApplyHealingItem(EnumPlayerPart part) {
        this.part = part;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int id = buf.readByte();
        this.part = (id >= 1 && id <= 8) ? EnumPlayerPart.fromID(id) : null;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(this.part != null ? this.part.id : -1);
    }

    public static class Handler implements IMessageHandler<MessageApplyHealingItem, IMessage> {

        @Override
        public IMessage onMessage(MessageApplyHealingItem message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || message.part == null) {
                return null;
            }
            applyHeldHealingItem(player, message.part);
            return null;
        }
    }

    public static boolean applyHeldHealingItem(EntityPlayerMP player, EnumPlayerPart part) {
        if (player == null || part == null) {
            return false;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return false;
        }
        ItemStack stack = player.getCurrentEquippedItem();
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            FirstAid.LOG
                .warn("Player {} attempted to apply healing item with empty hand", player.getCommandSenderName());
            player.addChatMessage(new ChatComponentText("Unable to apply healing item!"));
            return false;
        }
        ItemStack healerStack = stack.copy();
        healerStack.stackSize = 1;
        AbstractPartHealer healer = FirstAidRegistryImpl.INSTANCE.getPartHealer(healerStack);
        if (healer == null) {
            FirstAid.LOG.warn(
                "Player {} has invalid item in hand {} while trying to apply a healing item",
                player.getCommandSenderName(),
                stack.getUnlocalizedName());
            player.addChatMessage(new ChatComponentText("Unable to apply healing item!"));
            return false;
        }

        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
            if (stack.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
            player.inventory.markDirty();
        }

        AbstractDamageablePart damageablePart = damageModel.getFromEnum(part);
        damageablePart.activeHealer = healer;
        if (FirstAid.NETWORKING != null) {
            FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(damageModel, false), player);
        }
        return true;
    }
}
