package ichttt.mods.firstaid.common.damagesystem.debuff;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;

import javax.annotation.Nonnull;

import net.minecraft.potion.Potion;

import ichttt.mods.firstaid.api.debuff.IDebuff;
import ichttt.mods.firstaid.common.FirstAidConfig;

public abstract class AbstractDebuff implements IDebuff {

    @Nonnull
    public final Potion effect;
    @Nonnull
    public final BooleanSupplier isEnabled;
    @Nonnull
    protected final LinkedHashMap<Float, Integer> map;

    public AbstractDebuff(@Nonnull String potionName, @Nonnull LinkedHashMap<Float, Integer> map,
        @Nonnull BooleanSupplier isEnabled) {
        this(resolvePotion(potionName), map, isEnabled);
    }

    protected AbstractDebuff(@Nonnull Potion effect, @Nonnull LinkedHashMap<Float, Integer> map,
        @Nonnull BooleanSupplier isEnabled) {
        this.effect = Objects.requireNonNull(effect);
        this.isEnabled = Objects.requireNonNull(isEnabled);
        this.map = Objects.requireNonNull(map);
    }

    @Override
    public boolean isEnabled() {
        return FirstAidConfig.debuffs.enableDebuffs && isEnabled.getAsBoolean();
    }

    @Nonnull
    private static Potion resolvePotion(@Nonnull String potionName) {
        String key = potionName.toLowerCase(Locale.ROOT);
        if (key.startsWith("minecraft:")) {
            key = key.substring("minecraft:".length());
        }
        switch (key) {
            case "blindness":
                return Potion.blindness;
            case "nausea":
            case "confusion":
                return Potion.confusion;
            case "weakness":
                return Potion.weakness;
            case "mining_fatigue":
            case "dig_slowdown":
                return Potion.digSlowdown;
            case "slowness":
            case "move_slowdown":
                return Potion.moveSlowdown;
            case "poison":
                return Potion.poison;
            case "wither":
                return Potion.wither;
            case "hunger":
                return Potion.hunger;
            default:
                for (Potion potion : Potion.potionTypes) {
                    if (potion != null && potion.getName() != null
                        && (potion.getName()
                            .equalsIgnoreCase(potionName)
                            || potion.getName()
                                .equalsIgnoreCase("potion." + key))) {
                        return potion;
                    }
                }
                throw new IllegalArgumentException("Unknown 1.7.10 potion name for debuff: " + potionName);
        }
    }
}
