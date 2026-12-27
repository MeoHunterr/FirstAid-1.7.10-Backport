package ichttt.mods.firstaid.common.network;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import io.netty.buffer.ByteBuf;

public class MessageClientRequest implements IMessage {

    public static final long REFRESH_COOLDOWN_TICKS = 20L;

    private Type type;

    public MessageClientRequest() {}

    public MessageClientRequest(Type type) {
        this.type = type;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (!buf.isReadable()) {
            this.type = null;
            return;
        }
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
            if (message == null || message.type == null || ctx == null || ctx.getServerHandler() == null) {
                return null;
            }
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null) {
                return null;
            }
            final Type requestType = message.type;
            EventHandler.INSTANCE.scheduleServerTask(new Runnable() {

                @Override
                public void run() {
                    if (!player.isEntityAlive() || player.playerNetServerHandler == null) {
                        return;
                    }
                    handleServerRequest(player, requestType);
                }
            });
            return null;
        }
    }

    static void handleServerRequest(EntityPlayerMP player, Type type) {
        if (player == null || type == null || !player.isEntityAlive() || player.playerNetServerHandler == null) {
            return;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return;
        }
        if (type == Type.TUTORIAL_COMPLETE) {
            damageModel.hasTutorial = true;
            String name = player.getCommandSenderName();
            if (name != null) {
                PlayerDataManager.tutorialDone.add(name);
            }
        } else if (type == Type.REQUEST_REFRESH) {
            if (damageModel instanceof PlayerDamageModel && player.worldObj != null) {
                long worldTime = player.worldObj.getTotalWorldTime();
                if (!((PlayerDamageModel) damageModel)
                    .tryAcquireRefreshRequestCooldown(worldTime, REFRESH_COOLDOWN_TICKS)) {
                    FirstAid.LOG.debug("Rate-limited REQUEST_REFRESH from player {}", player.getCommandSenderName());
                    return;
                }
            }
            if (FirstAid.NETWORKING != null) {
                FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(damageModel, true), player);
            }
        }
    }
}
