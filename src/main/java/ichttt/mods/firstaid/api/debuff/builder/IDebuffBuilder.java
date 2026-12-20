package ichttt.mods.firstaid.api.debuff.builder;

import java.util.function.BooleanSupplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import ichttt.mods.firstaid.api.enums.EnumDebuffSlot;

public interface IDebuffBuilder {

    @Nonnull
    IDebuffBuilder addSoundEffect(@Nullable String soundName);

    @Nonnull
    IDebuffBuilder addBound(float value, int multiplier);

    @Nonnull
    IDebuffBuilder addEnableCondition(@Nullable BooleanSupplier isEnabled);

    void register(@Nonnull EnumDebuffSlot slot);
}
