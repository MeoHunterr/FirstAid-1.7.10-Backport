package ichttt.mods.firstaid.common.damagesystem;

import javax.annotation.Nullable;

import net.minecraft.item.ItemStack;

import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;

public class PartHealer extends AbstractPartHealer {

    private int ticksPassed = 0;
    private int heals = 0;

    public PartHealer(int ticksPerHeal, int maxHeal, @Nullable ItemStack stack) {
        super(maxHeal, copySingleStack(stack), ticksPerHeal);
    }

    @Nullable
    private static ItemStack copySingleStack(@Nullable ItemStack stack) {
        if (stack == null) {
            return null;
        }
        ItemStack copy = stack.copy();
        copy.stackSize = Math.max(1, copy.stackSize);
        return copy;
    }

    @Override
    public AbstractPartHealer loadNBT(int ticksPassed, int heals) {
        this.ticksPassed = ticksPassed;
        this.heals = heals;
        return this;
    }

    @Override
    public boolean hasFinished() {
        return heals >= maxHeal;
    }

    @Override
    public boolean tick() {
        if (hasFinished()) {
            return false;
        }
        ticksPassed++;
        boolean nextHeal = ticksPassed >= ticksPerHeal;
        if (nextHeal) {
            ticksPassed = 0;
            heals++;
        }
        return nextHeal;
    }

    @Override
    public int getTicksPassed() {
        return ticksPassed;
    }

    @Override
    public int getHealsDone() {
        return heals;
    }
}
