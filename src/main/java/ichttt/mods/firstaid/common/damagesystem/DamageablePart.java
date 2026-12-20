package ichttt.mods.firstaid.common.damagesystem;

import java.util.Objects;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.debuff.IDebuff;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;

public class DamageablePart extends AbstractDamageablePart {

    private int maxHealth;
    @Nonnull
    private final IDebuff[] debuffs;
    private float absorption;

    public DamageablePart(int maxHealth, boolean canCauseDeath, @Nonnull EnumPlayerPart playerPart,
        @Nonnull IDebuff... debuffs) {
        super(maxHealth, canCauseDeath, playerPart);
        this.maxHealth = maxHealth;
        this.currentHealth = maxHealth;
        this.debuffs = debuffs;
    }

    @Override
    public float heal(float amount, @Nullable EntityPlayer player, boolean applyDebuff) {
        if (Float.isNaN(amount) || amount <= 0F) {
            return 0F;
        }
        float notFitting = Math.abs(Math.min(0F, maxHealth - (currentHealth + amount)));
        currentHealth = Math.min(maxHealth, currentHealth + amount);
        if (applyDebuff && player instanceof EntityPlayerMP) {
            float healed = amount - notFitting;
            float healthPerMax = currentHealth / maxHealth;
            EntityPlayerMP playerMP = (EntityPlayerMP) player;
            for (IDebuff debuff : debuffs) {
                debuff.handleHealing(healed, healthPerMax, playerMP);
            }
        }
        return notFitting;
    }

    @Override
    public float damage(float amount, @Nullable EntityPlayer player, boolean applyDebuff) {
        return damage(amount, player, applyDebuff, 0F);
    }

    @Override
    public float damage(float amount, @Nullable EntityPlayer player, boolean applyDebuff, float minHealth) {
        if (minHealth > maxHealth) {
            throw new IllegalArgumentException(
                "Cannot damage part with minHealth " + minHealth + " while max health is " + maxHealth);
        }
        if (Float.isNaN(amount) || amount <= 0F) {
            return 0F;
        }
        float origAmount = amount;
        if (absorption > 0F) {
            amount = Math.abs(Math.min(0F, absorption - origAmount));
            absorption = Math.max(0F, absorption - origAmount);
        }
        float notFitting = Math.abs(Math.min(minHealth, currentHealth - amount) - minHealth);
        currentHealth = Math.max(minHealth, currentHealth - amount);
        if (applyDebuff) {
            Objects.requireNonNull(player, "Got null player with applyDebuff = true");
            if (player instanceof EntityPlayerMP) {
                float damageDone = origAmount - notFitting;
                float healthPerMax = currentHealth / maxHealth;
                EntityPlayerMP playerMP = (EntityPlayerMP) player;
                for (IDebuff debuff : debuffs) {
                    debuff.handleDamageTaken(damageDone, healthPerMax, playerMP);
                }
            }
        }
        return notFitting;
    }

    @Override
    public void tick(World world, EntityPlayer player, boolean tickDebuffs) {
        if (activeHealer != null) {
            if (activeHealer.tick()) {
                heal(1F, player, !world.isRemote);
            }
            if (activeHealer.hasFinished()) {
                activeHealer = null;
            }
        }
        if (!world.isRemote && tickDebuffs) {
            float healthPerMax = currentHealth / maxHealth;
            for (IDebuff debuff : debuffs) {
                debuff.update(player, healthPerMax);
            }
        }
    }

    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound compound = new NBTTagCompound();
        compound.setFloat("health", currentHealth);
        if (FirstAid.scaleMaxHealth) {
            compound.setInteger("maxHealth", maxHealth);
        }
        if (absorption > 0F) {
            compound.setFloat("absorption", absorption);
        }
        if (activeHealer != null && activeHealer.stack != null) {
            NBTTagCompound stackTag = new NBTTagCompound();
            activeHealer.stack.writeToNBT(stackTag);
            compound.setTag("healer", stackTag);
            compound.setInteger("itemTicks", activeHealer.getTicksPassed());
            compound.setInteger("itemHeals", activeHealer.getHealsDone());
        }
        return compound;
    }

    @Override
    public void deserializeNBT(@Nullable NBTTagCompound nbt) {
        if (nbt == null) {
            return;
        }
        if (nbt.hasKey("maxHealth") && FirstAid.scaleMaxHealth) {
            setMaxHealth(nbt.getInteger("maxHealth"));
        }
        float loadedHealth = nbt.getFloat("health");
        if (!Float.isNaN(loadedHealth) && !Float.isInfinite(loadedHealth)) {
            currentHealth = Math.max(0F, Math.min(maxHealth, loadedHealth));
        } else {
            currentHealth = maxHealth;
        }

        activeHealer = null;
        if (nbt.hasKey("healer")) {
            ItemStack stack = ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("healer"));
            if (stack != null && stack.getItem() != null) {
                AbstractPartHealer healer = FirstAidRegistryImpl.INSTANCE.getPartHealer(stack);
                if (healer == null) {
                    FirstAid.LOG.warn("Failed to lookup healer for item {}", stack.getUnlocalizedName());
                } else {
                    activeHealer = healer.loadNBT(nbt.getInteger("itemTicks"), nbt.getInteger("itemHeals"));
                }
            }
        }

        if (nbt.hasKey("absorption")) {
            setAbsorption(nbt.getFloat("absorption"));
        } else {
            absorption = 0F;
        }

        float healthPerMax = currentHealth / maxHealth;
        for (IDebuff debuff : debuffs) {
            debuff.handleHealing(0F, healthPerMax, null);
        }
    }

    @Override
    public void setAbsorption(float absorption) {
        if (Float.isNaN(absorption) || absorption < 0F) {
            absorption = 0F;
        }
        if (absorption > 4F && FirstAid.capMaxHealth) {
            absorption = 4F;
        }
        if (absorption > 32F) {
            absorption = 32F;
        }
        this.absorption = absorption;
        currentHealth = Math.min(maxHealth + absorption, currentHealth);
    }

    @Override
    public float getAbsorption() {
        return absorption;
    }

    @Override
    public void setMaxHealth(int maxHealth) {
        if (maxHealth > 12 && FirstAid.capMaxHealth) {
            maxHealth = 12;
        }
        if (maxHealth > 128) {
            maxHealth = 128;
        }
        this.maxHealth = Math.max(2, maxHealth);
        this.currentHealth = Math.min(currentHealth, this.maxHealth);
    }

    @Override
    public int getMaxHealth() {
        return maxHealth;
    }
}
