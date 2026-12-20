package ichttt.mods.firstaid.common.network;

import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import io.netty.buffer.ByteBuf;

public class MessageResync implements IMessage {

    private NBTTagCompound playerDamageModel;

    public MessageResync() {}

    public MessageResync(AbstractPlayerDamageModel damageModel) {
        this.playerDamageModel = damageModel.serializeNBT();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.playerDamageModel = ByteBufUtils.readTag(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeTag(buf, this.playerDamageModel);
    }

    public static final class Handler implements IMessageHandler<MessageResync, IMessage> {

        @Override
        public IMessage onMessage(MessageResync message, MessageContext ctx) {
            FirstAid.proxy.handleResync(message.playerDamageModel);
            return null;
        }
    }
}
