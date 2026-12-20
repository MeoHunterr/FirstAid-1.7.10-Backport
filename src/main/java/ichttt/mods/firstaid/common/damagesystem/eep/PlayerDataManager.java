package ichttt.mods.firstaid.common.damagesystem.eep;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.common.util.FakePlayer;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;

public class PlayerDataManager {

    public static final Set<String> tutorialDone = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    public static void tickPlayer(@Nonnull EntityPlayer player) {
        Objects.requireNonNull(player, "Player may not be null");
        AbstractPlayerDamageModel model = getDamageModel(player);
        if (model != null) {
            model.tick(player.worldObj, player);
        }
    }

    public static void clearPlayer(@Nonnull EntityPlayer player) {
        Objects.requireNonNull(player, "Player may not be null");
        if (player instanceof FakePlayer) {
            return;
        }
        PlayerDamageModelProperties props = PlayerDamageModelProperties.get(player);
        if (props != null) {
            boolean hadTutorial = props.getDamageModel().hasTutorial;
            if (!player.worldObj.isRemote) {
                FirstAid.initServerConfig();
            }
            AbstractPlayerDamageModel freshModel = PlayerDamageModel.create();
            freshModel.hasTutorial = hadTutorial;
            props.setDamageModel(freshModel);
        }
    }

    @Nullable
    public static AbstractPlayerDamageModel getDamageModel(@Nullable EntityPlayer player) {
        if (player == null || player instanceof FakePlayer) {
            return null;
        }
        PlayerDamageModelProperties props = PlayerDamageModelProperties.get(player);
        if (props == null) {
            props = PlayerDamageModelProperties.register(player);
        }
        return props.getDamageModel();
    }

    public static void setDamageModel(@Nonnull EntityPlayer player, @Nonnull AbstractPlayerDamageModel damageModel) {
        Objects.requireNonNull(player, "Player may not be null");
        Objects.requireNonNull(damageModel, "DamageModel may not be null");
        if (player instanceof FakePlayer) {
            return;
        }
        PlayerDamageModelProperties props = PlayerDamageModelProperties.get(player);
        if (props == null) {
            props = new PlayerDamageModelProperties(damageModel);
            player.registerExtendedProperties(PlayerDamageModelProperties.IDENTIFIER, props);
        } else {
            props.setDamageModel(damageModel);
        }
    }
}
