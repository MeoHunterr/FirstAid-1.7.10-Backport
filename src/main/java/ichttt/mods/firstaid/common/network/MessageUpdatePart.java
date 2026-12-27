package ichttt.mods.firstaid.common.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import io.netty.buffer.ByteBuf;

public class MessageUpdatePart implements IMessage {

    private byte id;
    private int maxHealth;
    private float absorption;
    private float currentHealth;

    public MessageUpdatePart() {}

    public MessageUpdatePart(AbstractDamageablePart part) {
        this.id = part.part.id;
        this.maxHealth = part.getMaxHealth();
        this.absorption = part.getAbsorption();
        this.currentHealth = part.currentHealth;
    }

    public MessageUpdatePart(byte id, int maxHealth, float absorption, float currentHealth) {
        this.id = id;
        this.maxHealth = maxHealth;
        this.absorption = absorption;
        this.currentHealth = currentHealth;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf.readableBytes() < 13) {
            this.id = -1;
            return;
        }
        this.id = buf.readByte();
        this.maxHealth = buf.readInt();
        this.absorption = buf.readFloat();
        this.currentHealth = buf.readFloat();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(id);
        buf.writeInt(maxHealth);
        buf.writeFloat(absorption);
        buf.writeFloat(currentHealth);
    }

    public byte getId() {
        return id;
    }

    public int getMaxHealth() {
        return maxHealth;
    }

    public float getAbsorption() {
        return absorption;
    }

    public float getCurrentHealth() {
        return currentHealth;
    }

    public static boolean applyPartUpdate(AbstractPlayerDamageModel damageModel, EnumPlayerPart part, int maxHealth,
        float absorption, float currentHealth) {
        if (damageModel == null || part == null
            || maxHealth <= 0
            || Float.isNaN(absorption)
            || Float.isInfinite(absorption)
            || absorption < 0F
            || Float.isNaN(currentHealth)
            || Float.isInfinite(currentHealth)
            || currentHealth < 0F) {
            return false;
        }
        AbstractDamageablePart damageablePart = damageModel.getFromEnum(part);
        damageablePart.setMaxHealth(maxHealth);
        damageablePart.setAbsorption(absorption);
        damageablePart.currentHealth = Math.min(damageablePart.getMaxHealth(), currentHealth);
        return true;
    }

    public static class Handler implements IMessageHandler<MessageUpdatePart, IMessage> {

        @Override
        public IMessage onMessage(MessageUpdatePart message, MessageContext ctx) {
            if (message == null || message.id < 1
                || message.id > 8
                || message.maxHealth <= 0
                || Float.isNaN(message.currentHealth)
                || Float.isInfinite(message.currentHealth)
                || message.currentHealth < 0F
                || Float.isNaN(message.absorption)
                || Float.isInfinite(message.absorption)
                || message.absorption < 0F) {
                FirstAid.LOG.warn("Ignoring invalid MessageUpdatePart packet (id={})", message.id);
                return null;
            }
            FirstAid.proxy.handleUpdatePart(
                EnumPlayerPart.fromID(message.id),
                message.maxHealth,
                message.absorption,
                message.currentHealth);
            return null;
        }
    }
}
