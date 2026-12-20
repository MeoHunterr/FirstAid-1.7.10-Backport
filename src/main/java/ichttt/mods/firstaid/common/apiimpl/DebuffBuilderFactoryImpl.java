package ichttt.mods.firstaid.common.apiimpl;

import javax.annotation.Nonnull;

import ichttt.mods.firstaid.api.debuff.builder.DebuffBuilderFactory;
import ichttt.mods.firstaid.api.debuff.builder.IDebuffBuilder;

public class DebuffBuilderFactoryImpl extends DebuffBuilderFactory {

    public static final DebuffBuilderFactoryImpl INSTANCE = new DebuffBuilderFactoryImpl();

    public static void verify() {
        DebuffBuilderFactory factory = DebuffBuilderFactory.getInstance();
        if (factory == null) {
            throw new IllegalStateException("DebuffBuilderFactory has not been set!");
        }
        if (factory != INSTANCE) {
            throw new IllegalStateException(
                "Unexpected DebuffBuilderFactory implementation: " + factory.getClass()
                    .getName());
        }
    }

    @Override
    @Nonnull
    public IDebuffBuilder newOnHitDebuffBuilder(@Nonnull String potionName) {
        return new DebuffBuilder(potionName, true);
    }

    @Override
    @Nonnull
    public IDebuffBuilder newConstantDebuffBuilder(@Nonnull String potionName) {
        return new DebuffBuilder(potionName, false);
    }
}
