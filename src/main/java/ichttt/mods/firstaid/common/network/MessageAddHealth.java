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
        if (buf.readableBytes() < 32) {
            this.table = null;
            return;
        }
        float[] values = new float[8];
        boolean valid = true;
        for (int i = 0; i < 8; i++) {
            float val = buf.readFloat();
            if (Float.isNaN(val) || Float.isInfinite(val) || val < 0F) {
                valid = false;
            }
            values[i] = val;
        }
        this.table = valid ? values : null;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        for (int i = 0; i < 8; i++) {
            float val = (table != null && i < table.length) ? table[i] : 0F;
            if (Float.isNaN(val) || Float.isInfinite(val) || val < 0F) {
                val = 0F;
            }
            buf.writeFloat(val);
        }
    }

    public static class Handler implements IMessageHandler<MessageAddHealth, IMessage> {

        @Override
        public IMessage onMessage(MessageAddHealth message, MessageContext ctx) {
            if (message == null || message.table == null || message.table.length < 8) {
                return null;
            }
            for (int i = 0; i < 8; i++) {
                float val = message.table[i];
                if (Float.isNaN(val) || Float.isInfinite(val) || val < 0F) {
                    return null;
                }
            }
            FirstAid.proxy.handleAddHealth(message.table);
            return null;
        }
    }
}
