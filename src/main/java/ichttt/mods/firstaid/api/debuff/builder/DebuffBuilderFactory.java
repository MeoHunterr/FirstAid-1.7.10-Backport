package ichttt.mods.firstaid.api.debuff.builder;

import javax.annotation.Nonnull;

public abstract class DebuffBuilderFactory {

    private static DebuffBuilderFactory instance;

    public static void setInstance(DebuffBuilderFactory factory) {
        instance = factory;
    }

    public static DebuffBuilderFactory getInstance() {
        return instance;
    }

    @Nonnull
    public abstract IDebuffBuilder newOnHitDebuffBuilder(@Nonnull String potionName);

    @Nonnull
    public abstract IDebuffBuilder newConstantDebuffBuilder(@Nonnull String potionName);
}
