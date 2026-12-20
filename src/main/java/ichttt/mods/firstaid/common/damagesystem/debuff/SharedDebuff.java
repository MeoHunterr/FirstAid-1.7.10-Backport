package ichttt.mods.firstaid.common.damagesystem.debuff;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.debuff.IDebuff;
import ichttt.mods.firstaid.api.enums.EnumDebuffSlot;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;

public class SharedDebuff implements IDebuff {

    private final IDebuff debuff;
    private final EnumPlayerPart[] parts;
    private float damage;
    private float healingDone;
    private int damageCount;
    private int healingCount;

    public SharedDebuff(IDebuff debuff, EnumDebuffSlot slot) {
        if (slot.playerParts.length <= 1) {
            throw new IllegalArgumentException("Only slots with more than one part can be wrapped by SharedDebuff!");
        }
        this.debuff = debuff;
        this.parts = slot.playerParts;
    }

    private SharedDebuff(IDebuff debuff, EnumPlayerPart[] parts) {
        this.debuff = debuff;
        this.parts = parts;
    }

    @Override
    public IDebuff copy() {
        return new SharedDebuff(this.debuff.copy(), this.parts);
    }

    @Override
    public void handleDamageTaken(float damage, float healthPerMax, EntityPlayerMP player) {
        if (debuff.isEnabled()) {
            this.damage += damage;
            this.damageCount++;
        }
    }

    @Override
    public void handleHealing(float healingDone, float healthPerMax, EntityPlayerMP player) {
        if (debuff.isEnabled()) {
            this.healingDone += healingDone;
            this.healingCount++;
        }
    }

    public void tick(EntityPlayer player) {
        if (!debuff.isEnabled() || player.worldObj.isRemote || !(player instanceof EntityPlayerMP)) {
            return;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return;
        }
        float healthPerMax = 0F;
        for (EnumPlayerPart part : parts) {
            AbstractDamageablePart damageablePart = damageModel.getFromEnum(part);
            healthPerMax += damageablePart.currentHealth / damageablePart.getMaxHealth();
        }
        healthPerMax /= parts.length;

        if (healingCount > 0) {
            this.healingDone /= healingCount;
            debuff.handleHealing(this.healingDone, healthPerMax, (EntityPlayerMP) player);
        }
        if (damageCount > 0) {
            this.damage /= damageCount;
            debuff.handleDamageTaken(this.damage, healthPerMax, (EntityPlayerMP) player);
        }
        this.healingDone = 0F;
        this.damage = 0F;
        this.damageCount = 0;
        this.healingCount = 0;

        debuff.update(player, healthPerMax);
    }
}
