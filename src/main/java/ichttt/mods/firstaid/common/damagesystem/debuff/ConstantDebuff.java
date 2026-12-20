package ichttt.mods.firstaid.common.damagesystem.debuff;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import ichttt.mods.firstaid.api.debuff.IDebuff;

public class ConstantDebuff extends AbstractDebuff {

    private int ticks = 0;
    private int activeMultiplier = 0;

    public ConstantDebuff(@Nonnull String potionName, @Nonnull LinkedHashMap<Float, Integer> map,
        @Nonnull BooleanSupplier isEnabled) {
        super(potionName, map, isEnabled);
    }

    private ConstantDebuff(@Nonnull Potion effect, @Nonnull LinkedHashMap<Float, Integer> map,
        @Nonnull BooleanSupplier isEnabled) {
        super(effect, map, isEnabled);
    }

    @Override
    public IDebuff copy() {
        return new ConstantDebuff(this.effect, this.map, this.isEnabled);
    }

    private void syncMultiplier(float healthPerMax) {
        if (!isEnabled()) {
            activeMultiplier = 0;
            return;
        }
        boolean found = false;
        for (Map.Entry<Float, Integer> entry : map.entrySet()) {
            if (healthPerMax < entry.getKey()) {
                ticks = 0;
                activeMultiplier = entry.getValue();
                found = true;
                break;
            }
        }
        if (!found) {
            activeMultiplier = 0;
        }
    }

    @Override
    public void handleDamageTaken(float damage, float healthPerMax, EntityPlayerMP player) {
        syncMultiplier(healthPerMax);
    }

    @Override
    public void handleHealing(float healingDone, float healthPerMax, EntityPlayerMP player) {
        syncMultiplier(healthPerMax);
    }

    @Override
    public void update(EntityPlayer player) {
        this.update(player, -1F);
    }

    @Override
    public void update(EntityPlayer player, float healthPerMax) {
        if (!isEnabled()) {
            return;
        }
        if (activeMultiplier == 0) {
            ticks = 0;
            if (healthPerMax >= 0F) {
                syncMultiplier(healthPerMax);
            }
        }
        if (activeMultiplier != 0) {
            if (ticks == 0) {
                if (healthPerMax >= 0F) {
                    syncMultiplier(healthPerMax);
                }
                if (activeMultiplier != 0) {
                    player.addPotionEffect(new PotionEffect(effect.id, 240, activeMultiplier - 1, false));
                }
            }
            ticks++;
            if (ticks >= 200) {
                ticks = 0;
            }
        }
    }
}
