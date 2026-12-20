package ichttt.mods.firstaid.common.network;

import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.FirstAidConfig;
import io.netty.buffer.ByteBuf;

public class MessageReceiveConfiguration implements IMessage {

    public static void validate() {
        if (FirstAidConfig.DamageSystem.class.getDeclaredFields().length != 10) {
            throw new RuntimeException(
                "DamageSystem config fields changed without updating MessageReceiveConfiguration!");
        }
        if (FirstAidConfig.ExternalHealing.class.getDeclaredFields().length != 5) {
            throw new RuntimeException(
                "ExternalHealing config fields changed without updating MessageReceiveConfiguration!");
        }
    }

    private NBTTagCompound playerDamageModel;
    private FirstAidConfig.ExternalHealing healingCfg;
    private FirstAidConfig.DamageSystem damageCfg;
    private boolean scaleMaxHealth;
    private boolean capMaxHealth;

    public MessageReceiveConfiguration() {}

    public MessageReceiveConfiguration(AbstractPlayerDamageModel model, FirstAidConfig.ExternalHealing healingCfg,
        FirstAidConfig.DamageSystem damageCfg, boolean scaleMaxHealth, boolean capMaxHealth) {
        this.playerDamageModel = model.serializeNBT();
        this.healingCfg = healingCfg;
        this.damageCfg = damageCfg;
        this.scaleMaxHealth = scaleMaxHealth;
        this.capMaxHealth = capMaxHealth;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        healingCfg = new FirstAidConfig.ExternalHealing();
        healingCfg.allowNaturalRegeneration = buf.readBoolean();
        healingCfg.allowOtherHealingItems = buf.readBoolean();
        healingCfg.sleepHealing = buf.readFloat();
        healingCfg.otherRegenMultiplier = buf.readDouble();
        healingCfg.naturalRegenMultiplier = buf.readDouble();

        damageCfg = new FirstAidConfig.DamageSystem();
        damageCfg.maxHealthHead = buf.readByte();
        damageCfg.maxHealthLeftArm = buf.readByte();
        damageCfg.maxHealthLeftLeg = buf.readByte();
        damageCfg.maxHealthLeftFoot = buf.readByte();
        damageCfg.maxHealthBody = buf.readByte();
        damageCfg.maxHealthRightArm = buf.readByte();
        damageCfg.maxHealthRightLeg = buf.readByte();
        damageCfg.maxHealthRightFoot = buf.readByte();
        damageCfg.causeDeathHead = buf.readBoolean();
        damageCfg.causeDeathBody = buf.readBoolean();

        scaleMaxHealth = buf.readBoolean();
        capMaxHealth = buf.readBoolean();

        playerDamageModel = ByteBufUtils.readTag(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(healingCfg.allowNaturalRegeneration);
        buf.writeBoolean(healingCfg.allowOtherHealingItems);
        buf.writeFloat(healingCfg.sleepHealing);
        buf.writeDouble(healingCfg.otherRegenMultiplier);
        buf.writeDouble(healingCfg.naturalRegenMultiplier);

        buf.writeByte(damageCfg.maxHealthHead);
        buf.writeByte(damageCfg.maxHealthLeftArm);
        buf.writeByte(damageCfg.maxHealthLeftLeg);
        buf.writeByte(damageCfg.maxHealthLeftFoot);
        buf.writeByte(damageCfg.maxHealthBody);
        buf.writeByte(damageCfg.maxHealthRightArm);
        buf.writeByte(damageCfg.maxHealthRightLeg);
        buf.writeByte(damageCfg.maxHealthRightFoot);
        buf.writeBoolean(damageCfg.causeDeathHead);
        buf.writeBoolean(damageCfg.causeDeathBody);

        buf.writeBoolean(scaleMaxHealth);
        buf.writeBoolean(capMaxHealth);

        ByteBufUtils.writeTag(buf, playerDamageModel);
    }

    public static class Handler implements IMessageHandler<MessageReceiveConfiguration, IMessage> {

        @Override
        public IMessage onMessage(MessageReceiveConfiguration message, MessageContext ctx) {
            FirstAid.proxy.handleReceiveConfiguration(
                message.playerDamageModel,
                message.healingCfg,
                message.damageCfg,
                message.scaleMaxHealth,
                message.capMaxHealth);
            return null;
        }
    }
}
