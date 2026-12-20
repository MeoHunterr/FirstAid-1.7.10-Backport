package ichttt.mods.firstaid.api.event;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.player.PlayerEvent;

import cpw.mods.fml.common.eventhandler.Cancelable;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;

/**
 * Fired when FirstAid distributes damage to a player.
 * If canceled, the damage model is rolled back to its pre-damage state.
 */
@Cancelable
public class FirstAidLivingDamageEvent extends PlayerEvent {

    private final AbstractPlayerDamageModel afterDamage;
    private final AbstractPlayerDamageModel beforeDamage;
    private final DamageSource source;
    private final float undistributedDamage;

    public FirstAidLivingDamageEvent(EntityPlayer player, AbstractPlayerDamageModel afterDamage,
        AbstractPlayerDamageModel beforeDamage, DamageSource source, float undistributedDamage) {
        super(player);
        this.afterDamage = afterDamage;
        this.beforeDamage = beforeDamage;
        this.source = source;
        this.undistributedDamage = undistributedDamage;
    }

    @Override
    public boolean isCancelable() {
        return true;
    }

    public AbstractPlayerDamageModel getAfterDamage() {
        return afterDamage;
    }

    public AbstractPlayerDamageModel getBeforeDamage() {
        return beforeDamage;
    }

    public DamageSource getSource() {
        return source;
    }

    public float getUndistributedDamage() {
        return undistributedDamage;
    }
}
