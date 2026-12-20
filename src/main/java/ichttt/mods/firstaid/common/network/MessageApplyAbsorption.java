package ichttt.mods.firstaid.common.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.FirstAid;
import io.netty.buffer.ByteBuf;

public class MessageApplyAbsorption implements IMessage {

    private float amount;

    public MessageApplyAbsorption() {}

    public MessageApplyAbsorption(float amount) {
        this.amount = amount;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.amount = buf.readFloat();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeFloat(this.amount);
    }

    public static class Handler implements IMessageHandler<MessageApplyAbsorption, IMessage> {

        @Override
        public IMessage onMessage(MessageApplyAbsorption message, MessageContext ctx) {
            FirstAid.proxy.handleApplyAbsorption(message.amount);
            return null;
        }
    }
}
