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
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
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
        if (!buf.isReadable()) {
            this.part = null;
            return;
        }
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
            if (message == null || message.part == null || ctx == null || ctx.getServerHandler() == null) {
                return null;
            }
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null) {
                return null;
            }
            final EnumPlayerPart targetPart = message.part;
            EventHandler.INSTANCE.scheduleServerTask(new Runnable() {

                @Override
                public void run() {
                    if (!player.isEntityAlive() || player.playerNetServerHandler == null) {
                        return;
                    }
                    applyHeldHealingItem(player, targetPart);
                }
            });
            return null;
        }
    }

    public static boolean applyHeldHealingItem(EntityPlayerMP player, EnumPlayerPart part) {
        if (player == null || part == null
            || !player.isEntityAlive()
            || player.isDead
            || player.getHealth() <= 0F
            || player.playerNetServerHandler == null) {
            return false;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null || damageModel.isDead(player)) {
            return false;
        }
        AbstractDamageablePart damageablePart = damageModel.getFromEnum(part);
        if (damageablePart.activeHealer != null) {
            FirstAid.LOG.debug(
                "Player {} attempted to apply healing item to part {} with active healer",
                player.getCommandSenderName(),
                part);
            return false;
        }
        ItemStack stack = player.getCurrentEquippedItem();
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            FirstAid.LOG
                .debug("Player {} attempted to apply healing item with empty hand", player.getCommandSenderName());
            player.addChatMessage(new ChatComponentText("Unable to apply healing item!"));
            return false;
        }
        ItemStack healerStack = stack.copy();
        healerStack.stackSize = 1;
        AbstractPartHealer healer = FirstAidRegistryImpl.INSTANCE.getPartHealer(healerStack);
        if (healer == null) {
            FirstAid.LOG.debug(
                "Player {} has invalid item in hand {} while trying to apply a healing item",
                player.getCommandSenderName(),
                stack.getUnlocalizedName());
            player.addChatMessage(new ChatComponentText("Unable to apply healing item!"));
            return false;
        }

        Integer applyTimeObj = FirstAidRegistryImpl.INSTANCE.getPartHealingTime(healerStack);
        int applyTimeMs = applyTimeObj != null ? applyTimeObj.intValue() : 0;
        long requiredTicks = Math.max(5L, (long) (applyTimeMs / 50) - 5L);
        if (damageModel instanceof PlayerDamageModel && player.worldObj != null) {
            long worldTime = player.worldObj.getTotalWorldTime();
            if (!((PlayerDamageModel) damageModel).tryAcquireHealApplyCooldown(worldTime, requiredTicks)) {
                FirstAid.LOG.debug(
                    "Player {} sent MessageApplyHealingItem too quickly (required {} ticks)",
                    player.getCommandSenderName(),
                    Long.valueOf(requiredTicks));
                return false;
            }
        }

        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
            if (stack.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
            player.inventory.markDirty();
        }

        damageablePart.activeHealer = healer;
        if (FirstAid.NETWORKING != null) {
            FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(damageModel, false), player);
        }
        return true;
    }
}
