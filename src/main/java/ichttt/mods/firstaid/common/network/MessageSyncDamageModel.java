package ichttt.mods.firstaid.common.network;

import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import io.netty.buffer.ByteBuf;

public class MessageSyncDamageModel implements IMessage {

    private NBTTagCompound playerDamageModel;
    private boolean scaleMaxHealth;

    public MessageSyncDamageModel() {}

    public MessageSyncDamageModel(AbstractPlayerDamageModel damageModel, boolean scaleMaxHealth) {
        this.playerDamageModel = damageModel.serializeNBT();
        this.scaleMaxHealth = scaleMaxHealth;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.playerDamageModel = null;
        this.scaleMaxHealth = false;
        if (!PacketByteBufHelper.hasReadableTag(buf)) {
            return;
        }
        NBTTagCompound tag = PacketByteBufHelper.readTagSafe(buf);
        if (tag == null || !buf.isReadable()) {
            return;
        }
        this.playerDamageModel = tag;
        this.scaleMaxHealth = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeTag(buf, playerDamageModel);
        buf.writeBoolean(scaleMaxHealth);
    }

    public NBTTagCompound getPlayerDamageModel() {
        return playerDamageModel;
    }

    public boolean isScaleMaxHealth() {
        return scaleMaxHealth;
    }

    public static class Handler implements IMessageHandler<MessageSyncDamageModel, IMessage> {

        @Override
        public IMessage onMessage(MessageSyncDamageModel message, MessageContext ctx) {
            if (message != null && message.playerDamageModel != null) {
                FirstAid.proxy.handleSyncDamageModel(message.playerDamageModel, message.scaleMaxHealth);
            }
            return null;
        }
    }
}
