package ichttt.mods.firstaid.common.damagesystem.debuff;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.potion.PotionEffect;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.common.network.MessagePlayHurtSound;

public class OnHitDebuff extends AbstractDebuff {

    @Nullable
    private final String soundName;

    public OnHitDebuff(@Nonnull String potionName, @Nonnull LinkedHashMap<Float, Integer> map,
        @Nonnull BooleanSupplier isEnabled, @Nullable String soundName) {
        super(potionName, map, isEnabled);
        this.soundName = soundName;
    }

    @Override
    public void handleDamageTaken(float damage, float healthPerMax, EntityPlayerMP player) {
        if (!isEnabled() || player == null) {
            return;
        }
        int value = -1;
        for (Map.Entry<Float, Integer> entry : map.entrySet()) {
            if (damage >= entry.getKey()) {
                value = Math.max(value, entry.getValue());
                player.addPotionEffect(new PotionEffect(effect.id, entry.getValue(), 0, false));
            }
        }
        if (value != -1 && soundName != null && !soundName.isEmpty()) {
            FirstAid.NETWORKING.sendTo(new MessagePlayHurtSound(soundName, value), player);
        }
    }

    @Override
    public void handleHealing(float healingDone, float healthPerMax, EntityPlayerMP player) {}
}
