package ichttt.mods.firstaid.api.damagesystem;

import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;

public abstract class AbstractPlayerDamageModel implements Iterable<AbstractDamageablePart> {

    public final AbstractDamageablePart HEAD;
    public final AbstractDamageablePart LEFT_ARM;
    public final AbstractDamageablePart LEFT_LEG;
    public final AbstractDamageablePart LEFT_FOOT;
    public final AbstractDamageablePart BODY;
    public final AbstractDamageablePart RIGHT_ARM;
    public final AbstractDamageablePart RIGHT_LEG;
    public final AbstractDamageablePart RIGHT_FOOT;
    public final boolean isTemp;
    public boolean hasTutorial;

    public AbstractPlayerDamageModel(AbstractDamageablePart head, AbstractDamageablePart leftArm,
        AbstractDamageablePart leftLeg, AbstractDamageablePart leftFoot, AbstractDamageablePart body,
        AbstractDamageablePart rightArm, AbstractDamageablePart rightLeg, AbstractDamageablePart rightFoot,
        boolean isTemp) {
        this.HEAD = head;
        this.LEFT_ARM = leftArm;
        this.LEFT_LEG = leftLeg;
        this.LEFT_FOOT = leftFoot;
        this.BODY = body;
        this.RIGHT_ARM = rightArm;
        this.RIGHT_LEG = rightLeg;
        this.RIGHT_FOOT = rightFoot;
        this.isTemp = isTemp;
    }

    public AbstractDamageablePart getFromEnum(EnumPlayerPart part) {
        switch (part) {
            case HEAD:
                return HEAD;
            case LEFT_ARM:
                return LEFT_ARM;
            case LEFT_LEG:
                return LEFT_LEG;
            case LEFT_FOOT:
                return LEFT_FOOT;
            case BODY:
                return BODY;
            case RIGHT_ARM:
                return RIGHT_ARM;
            case RIGHT_LEG:
                return RIGHT_LEG;
            case RIGHT_FOOT:
                return RIGHT_FOOT;
            default:
                throw new RuntimeException("Unknown enum " + part);
        }
    }

    public abstract void tick(World world, EntityPlayer player);

    @Deprecated
    public abstract void applyMorphine();

    public abstract void applyMorphine(EntityPlayer player);

    @Deprecated
    public abstract int getMorphineTicks();

    public abstract int getMorphineTicks(@Nullable EntityPlayer player);

    public abstract float getCurrentHealth();

    public abstract int getCurrentMaxHealth();

    public abstract boolean isDead(@Nullable EntityPlayer player);

    public abstract float getAbsorption();

    public abstract void setAbsorption(float absorption);

    public abstract void sleepHeal(EntityPlayer player);

    public abstract void revivePlayer(EntityPlayer player);

    public abstract void runScaleLogic(EntityPlayer player);

    public abstract void scheduleResync();

    public abstract boolean hasNoCritical();

    public abstract NBTTagCompound serializeNBT();

    public abstract void deserializeNBT(@Nullable NBTTagCompound nbt);

    @SideOnly(Side.CLIENT)
    public abstract int getMaxRenderSize();
}
