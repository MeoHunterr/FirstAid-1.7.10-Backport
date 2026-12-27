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

public class MessageConfiguration implements IMessage {

    private static final int MAX_OVERRIDE_COUNT = 256;
    // 34 (DamageSystem) + 24 (InternalHealing) + 30 (ExternalHealing) + 64 (LocationalArmor) + 9 (Ench header)
    private static final int FIXED_HEADER_BYTES = 161;
    // scaleMaxHealth + capMaxHealth + vanillaHealthCalculation + useFriendlyRandomDistribution + hardMode +
    // watchSetHealth
    private static final int FIXED_TAIL_BYTES = 6;

    private NBTTagCompound playerDamageModel;
    private FirstAidConfig.DamageSystem damageSystem;
    private FirstAidConfig.InternalHealing internalHealing;
    private FirstAidConfig.ExternalHealing externalHealing;
    private FirstAidConfig.LocationalArmor locationalArmor;
    private FirstAidConfig.EnchantmentHandling enchantmentHandling;
    private boolean scaleMaxHealth;
    private boolean capMaxHealth;
    private FirstAidConfig.VanillaHealthCalculationMode vanillaHealthCalculation;
    private boolean useFriendlyRandomDistribution;
    private boolean hardMode;
    private boolean watchSetHealth;

    public MessageConfiguration() {}

    public static MessageConfiguration createFromActiveConfig(AbstractPlayerDamageModel model) {
        MessageConfiguration msg = new MessageConfiguration();
        msg.playerDamageModel = model.serializeNBT();
        msg.damageSystem = FirstAidConfig.damageSystem;
        msg.internalHealing = FirstAidConfig.internalHealing;
        msg.externalHealing = FirstAidConfig.externalHealing;
        msg.locationalArmor = FirstAidConfig.locationalArmor;
        msg.enchantmentHandling = FirstAidConfig.enchantmentHandling;
        msg.scaleMaxHealth = FirstAidConfig.scaleMaxHealth;
        msg.capMaxHealth = FirstAidConfig.capMaxHealth;
        msg.vanillaHealthCalculation = FirstAidConfig.vanillaHealthCalculation;
        msg.useFriendlyRandomDistribution = FirstAidConfig.useFriendlyRandomDistribution;
        msg.hardMode = FirstAidConfig.hardMode;
        msg.watchSetHealth = FirstAidConfig.watchSetHealth;
        return msg;
    }

    private void clearFields() {
        this.playerDamageModel = null;
        this.damageSystem = null;
        this.internalHealing = null;
        this.externalHealing = null;
        this.locationalArmor = null;
        this.enchantmentHandling = null;
        this.vanillaHealthCalculation = null;
        this.scaleMaxHealth = false;
        this.capMaxHealth = false;
        this.useFriendlyRandomDistribution = false;
        this.hardMode = false;
        this.watchSetHealth = false;
    }

    public boolean isValid() {
        return playerDamageModel != null && damageSystem != null
            && internalHealing != null
            && externalHealing != null
            && locationalArmor != null
            && enchantmentHandling != null
            && vanillaHealthCalculation != null;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        clearFields();
        NBTTagCompound tag = PacketByteBufHelper.readTagSafe(buf);
        if (tag == null || buf.readableBytes() < FIXED_HEADER_BYTES + FIXED_TAIL_BYTES) {
            return;
        }

        this.damageSystem = new FirstAidConfig.DamageSystem();
        damageSystem.maxHealthHead = buf.readInt();
        damageSystem.maxHealthLeftArm = buf.readInt();
        damageSystem.maxHealthLeftLeg = buf.readInt();
        damageSystem.maxHealthLeftFoot = buf.readInt();
        damageSystem.maxHealthBody = buf.readInt();
        damageSystem.maxHealthRightArm = buf.readInt();
        damageSystem.maxHealthRightLeg = buf.readInt();
        damageSystem.maxHealthRightFoot = buf.readInt();
        damageSystem.causeDeathHead = buf.readBoolean();
        damageSystem.causeDeathBody = buf.readBoolean();

        this.internalHealing = new FirstAidConfig.InternalHealing();
        internalHealing.bandage.totalHeals = buf.readInt();
        internalHealing.bandage.secondsPerHeal = buf.readInt();
        internalHealing.bandage.applyTime = buf.readInt();
        internalHealing.plaster.totalHeals = buf.readInt();
        internalHealing.plaster.secondsPerHeal = buf.readInt();
        internalHealing.plaster.applyTime = buf.readInt();

        this.externalHealing = new FirstAidConfig.ExternalHealing();
        externalHealing.allowNaturalRegeneration = buf.readBoolean();
        externalHealing.allowOtherHealingItems = buf.readBoolean();
        externalHealing.sleepHealPercentage = buf.readDouble();
        externalHealing.otherRegenMultiplier = buf.readDouble();
        externalHealing.naturalRegenMultiplier = buf.readDouble();
        externalHealing.resistanceReductionPercentPerLevel = buf.readInt();

        this.locationalArmor = new FirstAidConfig.LocationalArmor();
        locationalArmor.headArmorMultiplier = buf.readDouble();
        locationalArmor.headArmorOffset = buf.readDouble();
        locationalArmor.chestArmorMultiplier = buf.readDouble();
        locationalArmor.chestArmorOffset = buf.readDouble();
        locationalArmor.legsArmorMultiplier = buf.readDouble();
        locationalArmor.legsArmorOffset = buf.readDouble();
        locationalArmor.feetArmorMultiplier = buf.readDouble();
        locationalArmor.feetArmorOffset = buf.readDouble();

        this.enchantmentHandling = new FirstAidConfig.EnchantmentHandling();
        int enchModeIdx = buf.readByte();
        FirstAidConfig.ArmorEnchantmentMode[] enchModes = FirstAidConfig.ArmorEnchantmentMode.values();
        enchantmentHandling.armorEnchantmentMode = (enchModeIdx >= 0 && enchModeIdx < enchModes.length)
            ? enchModes[enchModeIdx]
            : FirstAidConfig.ArmorEnchantmentMode.LOCAL_ENCHANTMENTS;
        enchantmentHandling.enchantmentMultiplier = buf.readInt();
        int rawOverrideCount = buf.readInt();
        if (rawOverrideCount < 0 || rawOverrideCount > MAX_OVERRIDE_COUNT) {
            FirstAid.LOG.warn("Rejecting MessageConfiguration with invalid override count {}", rawOverrideCount);
            clearFields();
            return;
        }
        String[] locs = new String[rawOverrideCount];
        int[] mults = new int[rawOverrideCount];
        for (int i = 0; i < rawOverrideCount; i++) {
            String loc = PacketByteBufHelper.readUtf8Safe(buf, 1024);
            if (loc == null || buf.readableBytes() < 4) {
                clearFields();
                return;
            }
            locs[i] = loc;
            mults[i] = buf.readInt();
        }
        if (buf.readableBytes() < FIXED_TAIL_BYTES) {
            clearFields();
            return;
        }
        enchantmentHandling.overrideEntries.resourceLocation = locs;
        enchantmentHandling.overrideEntries.multiplierOverride = mults;

        this.scaleMaxHealth = buf.readBoolean();
        this.capMaxHealth = buf.readBoolean();
        int calcIdx = buf.readByte();
        FirstAidConfig.VanillaHealthCalculationMode[] calcModes = FirstAidConfig.VanillaHealthCalculationMode.values();
        this.vanillaHealthCalculation = (calcIdx >= 0 && calcIdx < calcModes.length) ? calcModes[calcIdx]
            : FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_ALL;
        this.useFriendlyRandomDistribution = buf.readBoolean();
        this.hardMode = buf.readBoolean();
        this.watchSetHealth = buf.readBoolean();
        this.playerDamageModel = tag;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeTag(buf, playerDamageModel);

        buf.writeInt(damageSystem.maxHealthHead);
        buf.writeInt(damageSystem.maxHealthLeftArm);
        buf.writeInt(damageSystem.maxHealthLeftLeg);
        buf.writeInt(damageSystem.maxHealthLeftFoot);
        buf.writeInt(damageSystem.maxHealthBody);
        buf.writeInt(damageSystem.maxHealthRightArm);
        buf.writeInt(damageSystem.maxHealthRightLeg);
        buf.writeInt(damageSystem.maxHealthRightFoot);
        buf.writeBoolean(damageSystem.causeDeathHead);
        buf.writeBoolean(damageSystem.causeDeathBody);

        buf.writeInt(internalHealing.bandage.totalHeals);
        buf.writeInt(internalHealing.bandage.secondsPerHeal);
        buf.writeInt(internalHealing.bandage.applyTime);
        buf.writeInt(internalHealing.plaster.totalHeals);
        buf.writeInt(internalHealing.plaster.secondsPerHeal);
        buf.writeInt(internalHealing.plaster.applyTime);

        buf.writeBoolean(externalHealing.allowNaturalRegeneration);
        buf.writeBoolean(externalHealing.allowOtherHealingItems);
        buf.writeDouble(externalHealing.sleepHealPercentage);
        buf.writeDouble(externalHealing.otherRegenMultiplier);
        buf.writeDouble(externalHealing.naturalRegenMultiplier);
        buf.writeInt(externalHealing.resistanceReductionPercentPerLevel);

        buf.writeDouble(locationalArmor.headArmorMultiplier);
        buf.writeDouble(locationalArmor.headArmorOffset);
        buf.writeDouble(locationalArmor.chestArmorMultiplier);
        buf.writeDouble(locationalArmor.chestArmorOffset);
        buf.writeDouble(locationalArmor.legsArmorMultiplier);
        buf.writeDouble(locationalArmor.legsArmorOffset);
        buf.writeDouble(locationalArmor.feetArmorMultiplier);
        buf.writeDouble(locationalArmor.feetArmorOffset);

        buf.writeByte(enchantmentHandling.armorEnchantmentMode.ordinal());
        buf.writeInt(enchantmentHandling.enchantmentMultiplier);
        String[] locs = enchantmentHandling.overrideEntries.resourceLocation;
        int[] mults = enchantmentHandling.overrideEntries.multiplierOverride;
        int count = (locs != null && mults != null) ? Math.min(MAX_OVERRIDE_COUNT, Math.min(locs.length, mults.length))
            : 0;
        buf.writeInt(count);
        for (int i = 0; i < count; i++) {
            ByteBufUtils.writeUTF8String(buf, locs[i] != null ? locs[i] : "");
            buf.writeInt(mults[i]);
        }

        buf.writeBoolean(scaleMaxHealth);
        buf.writeBoolean(capMaxHealth);
        buf.writeByte(vanillaHealthCalculation.ordinal());
        buf.writeBoolean(useFriendlyRandomDistribution);
        buf.writeBoolean(hardMode);
        buf.writeBoolean(watchSetHealth);
    }

    public NBTTagCompound getPlayerDamageModel() {
        return playerDamageModel;
    }

    public FirstAidConfig.DamageSystem getDamageSystem() {
        return damageSystem;
    }

    public FirstAidConfig.InternalHealing getInternalHealing() {
        return internalHealing;
    }

    public FirstAidConfig.ExternalHealing getExternalHealing() {
        return externalHealing;
    }

    public FirstAidConfig.LocationalArmor getLocationalArmor() {
        return locationalArmor;
    }

    public FirstAidConfig.EnchantmentHandling getEnchantmentHandling() {
        return enchantmentHandling;
    }

    public boolean isScaleMaxHealth() {
        return scaleMaxHealth;
    }

    public boolean isCapMaxHealth() {
        return capMaxHealth;
    }

    public FirstAidConfig.VanillaHealthCalculationMode getVanillaHealthCalculation() {
        return vanillaHealthCalculation;
    }

    public boolean isUseFriendlyRandomDistribution() {
        return useFriendlyRandomDistribution;
    }

    public boolean isHardMode() {
        return hardMode;
    }

    public boolean isWatchSetHealth() {
        return watchSetHealth;
    }

    public static class Handler implements IMessageHandler<MessageConfiguration, IMessage> {

        @Override
        public IMessage onMessage(MessageConfiguration message, MessageContext ctx) {
            if (message == null || !message.isValid()) {
                return null;
            }
            FirstAid.proxy.handleReceiveConfiguration(message);
            return null;
        }
    }
}
