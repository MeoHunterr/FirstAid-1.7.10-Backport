package ichttt.mods.firstaid.common.network;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import io.netty.buffer.ByteBuf;

public class MessageClientRequest implements IMessage {

    private Type type;

    public MessageClientRequest() {}

    public MessageClientRequest(Type type) {
        this.type = type;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int id = buf.readByte();
        this.type = (id >= 0 && id < Type.VALUES.length) ? Type.VALUES[id] : null;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(type != null ? type.ordinal() : -1);
    }

    public Type getType() {
        return type;
    }

    public enum Type {

        TUTORIAL_COMPLETE,
        REQUEST_REFRESH;

        public static final Type[] VALUES = values();
    }

    public static class Handler implements IMessageHandler<MessageClientRequest, IMessage> {

        @Override
        public IMessage onMessage(MessageClientRequest message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || message.type == null) {
                return null;
            }
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
            if (damageModel == null) {
                return null;
            }
            if (message.type == Type.TUTORIAL_COMPLETE) {
                damageModel.hasTutorial = true;
                PlayerDataManager.tutorialDone.add(player.getCommandSenderName());
            } else if (message.type == Type.REQUEST_REFRESH) {
                if (player.playerNetServerHandler != null) {
                    FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(damageModel, true), player);
                }
            }
            return null;
        }
    }
}
