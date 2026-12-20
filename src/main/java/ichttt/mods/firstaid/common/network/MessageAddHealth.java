package ichttt.mods.firstaid.common.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.FirstAid;
import io.netty.buffer.ByteBuf;

public class MessageAddHealth implements IMessage {

    private float[] table;

    public MessageAddHealth() {}

    public MessageAddHealth(float[] table) {
        this.table = table;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.table = new float[8];
        for (int i = 0; i < 8; i++) {
            this.table[i] = buf.readFloat();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        for (float f : table) {
            buf.writeFloat(f);
        }
    }

    public static class Handler implements IMessageHandler<MessageAddHealth, IMessage> {

        @Override
        public IMessage onMessage(MessageAddHealth message, MessageContext ctx) {
            FirstAid.proxy.handleAddHealth(message.table);
            return null;
        }
    }
}
