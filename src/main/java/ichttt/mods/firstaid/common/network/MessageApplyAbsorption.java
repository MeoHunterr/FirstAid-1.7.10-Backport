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
        if (buf.readableBytes() < 4) {
            this.amount = Float.NaN;
            return;
        }
        float val = buf.readFloat();
        if (Float.isNaN(val) || Float.isInfinite(val) || val < 0F) {
            this.amount = Float.NaN;
            return;
        }
        this.amount = val;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        float val = (Float.isNaN(this.amount) || Float.isInfinite(this.amount) || this.amount < 0F) ? 0F : this.amount;
        buf.writeFloat(val);
    }

    public static class Handler implements IMessageHandler<MessageApplyAbsorption, IMessage> {

        @Override
        public IMessage onMessage(MessageApplyAbsorption message, MessageContext ctx) {
            if (message == null || Float.isNaN(message.amount)
                || Float.isInfinite(message.amount)
                || message.amount < 0F) {
                return null;
            }
            FirstAid.proxy.handleApplyAbsorption(message.amount);
            return null;
        }
    }
}
