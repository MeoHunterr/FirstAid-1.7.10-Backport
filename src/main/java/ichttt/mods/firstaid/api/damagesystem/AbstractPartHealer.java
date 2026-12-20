package ichttt.mods.firstaid.api.damagesystem;

import javax.annotation.Nullable;

import net.minecraft.item.ItemStack;

public abstract class AbstractPartHealer {

    public final int maxHeal;
    @Nullable
    public final ItemStack stack;
    public final int ticksPerHeal;

    public AbstractPartHealer(int maxHeal, @Nullable ItemStack stack, int ticksPerHeal) {
        this.maxHeal = maxHeal;
        this.stack = stack;
        this.ticksPerHeal = ticksPerHeal;
    }

    public abstract AbstractPartHealer loadNBT(int ticksPassed, int heals);

    public abstract boolean hasFinished();

    public abstract boolean tick();

    public abstract int getTicksPassed();

    public abstract int getHealsDone();
}
