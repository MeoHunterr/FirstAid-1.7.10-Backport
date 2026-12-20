package ichttt.mods.firstaid.api.damagesystem;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;

public abstract class AbstractDamageablePart {

    public final int initialMaxHealth;
    public final boolean canCauseDeath;
    @Nonnull
    public final EnumPlayerPart part;
    @Nullable
    public AbstractPartHealer activeHealer;
    public float currentHealth;

    public AbstractDamageablePart(int maxHealth, boolean canCauseDeath, @Nonnull EnumPlayerPart playerPart) {
        this.initialMaxHealth = maxHealth;
        this.canCauseDeath = canCauseDeath;
        this.part = playerPart;
    }

    public abstract float heal(float amount, @Nullable EntityPlayer player, boolean applyDebuff);

    public abstract float damage(float amount, @Nullable EntityPlayer player, boolean applyDebuff);

    public abstract float damage(float amount, @Nullable EntityPlayer player, boolean applyDebuff, float minHealth);

    public abstract void tick(World world, EntityPlayer player, boolean tickDebuffs);

    public abstract void setAbsorption(float absorption);

    public abstract float getAbsorption();

    public abstract void setMaxHealth(int maxHealth);

    public abstract int getMaxHealth();

    public abstract NBTTagCompound serializeNBT();

    public abstract void deserializeNBT(@Nullable NBTTagCompound nbt);
}
