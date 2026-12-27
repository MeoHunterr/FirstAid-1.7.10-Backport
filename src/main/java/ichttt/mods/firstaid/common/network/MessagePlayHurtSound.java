package ichttt.mods.firstaid.common.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.FirstAid;
import io.netty.buffer.ByteBuf;

public class MessagePlayHurtSound implements IMessage {

    private String soundName;
    private int duration;

    public MessagePlayHurtSound() {}

    public MessagePlayHurtSound(String soundName, int duration) {
        this.soundName = soundName;
        this.duration = duration;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.soundName = null;
        this.duration = 0;
        String name = PacketByteBufHelper.readUtf8Safe(buf, 32767);
        if (name == null || buf.readableBytes() < 4) {
            return;
        }
        this.soundName = name;
        this.duration = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, this.soundName == null ? "" : this.soundName);
        buf.writeInt(this.duration);
    }

    public static class Handler implements IMessageHandler<MessagePlayHurtSound, IMessage> {

        @Override
        public IMessage onMessage(MessagePlayHurtSound message, MessageContext ctx) {
            if (message == null || message.soundName == null || message.soundName.isEmpty() || message.duration <= 0) {
                return null;
            }
            FirstAid.proxy.handlePlayHurtSound(message.soundName, message.duration);
            return null;
        }
    }
}
