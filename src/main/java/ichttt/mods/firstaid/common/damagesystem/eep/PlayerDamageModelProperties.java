package ichttt.mods.firstaid.common.damagesystem.eep;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.IExtendedEntityProperties;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;

public class PlayerDamageModelProperties implements IExtendedEntityProperties {

    public static final String IDENTIFIER = FirstAid.MODID + ":damageModel";

    private AbstractPlayerDamageModel damageModel;

    public PlayerDamageModelProperties(@Nonnull AbstractPlayerDamageModel damageModel) {
        this.damageModel = damageModel;
    }

    public static PlayerDamageModelProperties register(@Nonnull EntityPlayer player) {
        AbstractPlayerDamageModel model;
        if (player.worldObj != null && player.worldObj.isRemote) {
            model = FirstAid.activeDamageConfig == null ? PlayerDamageModel.createTemp() : PlayerDamageModel.create();
        } else {
            FirstAid.initServerConfig();
            model = PlayerDamageModel.create();
        }
        PlayerDamageModelProperties props = new PlayerDamageModelProperties(model);
        player.registerExtendedProperties(IDENTIFIER, props);
        return props;
    }

    @Nullable
    public static PlayerDamageModelProperties get(@Nullable EntityPlayer player) {
        if (player == null) {
            return null;
        }
        IExtendedEntityProperties props = player.getExtendedProperties(IDENTIFIER);
        if (props instanceof PlayerDamageModelProperties) {
            return (PlayerDamageModelProperties) props;
        }
        return null;
    }

    @Nonnull
    public AbstractPlayerDamageModel getDamageModel() {
        return damageModel;
    }

    public void setDamageModel(@Nonnull AbstractPlayerDamageModel damageModel) {
        this.damageModel = damageModel;
    }

    public void copyFrom(@Nonnull PlayerDamageModelProperties oldProps, boolean wasDeath) {
        AbstractPlayerDamageModel oldModel = oldProps.getDamageModel();
        if (wasDeath) {
            FirstAid.initServerConfig();
            AbstractPlayerDamageModel freshModel = PlayerDamageModel.create();
            freshModel.hasTutorial = oldModel.hasTutorial;
            this.damageModel = freshModel;
        } else {
            this.damageModel.deserializeNBT(oldModel.serializeNBT());
        }
    }

    @Override
    public void saveNBTData(NBTTagCompound compound) {
        if (damageModel != null) {
            compound.setTag(IDENTIFIER, damageModel.serializeNBT());
        }
    }

    @Override
    public void loadNBTData(NBTTagCompound compound) {
        if (compound != null && compound.hasKey(IDENTIFIER)) {
            if (damageModel == null) {
                FirstAid.initServerConfig();
                damageModel = PlayerDamageModel.create();
            }
            damageModel.deserializeNBT(compound.getCompoundTag(IDENTIFIER));
        }
    }

    @Override
    public void init(Entity entity, World world) {
        if (damageModel == null) {
            if (world != null && world.isRemote) {
                damageModel = FirstAid.activeDamageConfig == null ? PlayerDamageModel.createTemp()
                    : PlayerDamageModel.create();
            } else {
                FirstAid.initServerConfig();
                damageModel = PlayerDamageModel.create();
            }
        }
        if (entity instanceof EntityPlayer && !FirstAidConfig.damageSystem.causeDeathHead
            && !FirstAidConfig.damageSystem.causeDeathBody) {
            FirstAid.LOG.debug("Both head and body lethality disabled for player {}", entity.getCommandSenderName());
        }
    }
}
