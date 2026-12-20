package ichttt.mods.firstaid.common.network;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import io.netty.buffer.ByteBuf;

public class MessageClientUpdate implements IMessage {

    private Type type;

    public MessageClientUpdate() {}

    public MessageClientUpdate(Type type) {
        this.type = type;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        byte ordinal = buf.readByte();
        if (ordinal >= 0 && ordinal < Type.TYPES.length) {
            this.type = Type.TYPES[ordinal];
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(type.ordinal());
    }

    public enum Type {

        TUTORIAL_COMPLETE,
        REQUEST_REFRESH;

        private static final Type[] TYPES = values();
    }

    public static class Handler implements IMessageHandler<MessageClientUpdate, IMessage> {

        @Override
        public IMessage onMessage(MessageClientUpdate message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || message.type == null) {
                return null;
            }
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
            if (damageModel == null) {
                return null;
            }
            if (message.type == Type.TUTORIAL_COMPLETE) {
                PlayerDataManager.tutorialDone.add(player.getCommandSenderName());
                damageModel.hasTutorial = true;
            } else if (message.type == Type.REQUEST_REFRESH) {
                FirstAid.NETWORKING.sendTo(new MessageResync(damageModel), player);
            }
            return null;
        }
    }
}
