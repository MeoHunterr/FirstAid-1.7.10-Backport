package ichttt.mods.firstaid.common.damagesystem;

import java.util.HashSet;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.Constants;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.FirstAidRegistry;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.debuff.IDebuff;
import ichttt.mods.firstaid.api.enums.EnumDebuffSlot;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.damagesystem.debuff.SharedDebuff;
import ichttt.mods.firstaid.common.damagesystem.distribution.HealthDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageApplyAbsorption;

public class PlayerDamageModel extends AbstractPlayerDamageModel {

    private static final Random RAND = new Random();

    private int morphineTicksLeft = 0;
    private float prevHealthCurrent = -1F;
    private float prevAbsorption = 0F;
    private boolean absorptionLoadedFromNbt = false;
    private float prevScaleFactor = 0F;
    private final Set<SharedDebuff> sharedDebuffs = new HashSet<>();

    public static PlayerDamageModel create() {
        return createImpl(Objects.requireNonNull(FirstAid.activeDamageConfig, "activeDamageConfig is null"), false);
    }

    public static PlayerDamageModel createTemp() {
        return createImpl(FirstAidConfig.damageSystem, true);
    }

    private static PlayerDamageModel createImpl(FirstAidConfig.DamageSystem config, boolean temp) {
        FirstAidRegistry registry = FirstAidRegistryImpl.INSTANCE;
        IDebuff[] headDebuffs = registry.getDebuffs(EnumDebuffSlot.HEAD);
        IDebuff[] bodyDebuffs = registry.getDebuffs(EnumDebuffSlot.BODY);
        IDebuff[] armsDebuffs = registry.getDebuffs(EnumDebuffSlot.ARMS);
        IDebuff[] legFootDebuffs = registry.getDebuffs(EnumDebuffSlot.LEGS_AND_FEET);
        return new PlayerDamageModel(config, headDebuffs, bodyDebuffs, armsDebuffs, legFootDebuffs, temp);
    }

    protected PlayerDamageModel(FirstAidConfig.DamageSystem config, IDebuff[] headDebuffs, IDebuff[] bodyDebuffs,
        IDebuff[] armDebuffs, IDebuff[] legFootDebuffs, boolean isTemp) {
        super(
            new DamageablePart(config.maxHealthHead, config.causeDeathHead, EnumPlayerPart.HEAD, headDebuffs),
            new DamageablePart(config.maxHealthLeftArm, false, EnumPlayerPart.LEFT_ARM, armDebuffs),
            new DamageablePart(config.maxHealthLeftLeg, false, EnumPlayerPart.LEFT_LEG, legFootDebuffs),
            new DamageablePart(config.maxHealthLeftFoot, false, EnumPlayerPart.LEFT_FOOT, legFootDebuffs),
            new DamageablePart(config.maxHealthBody, config.causeDeathBody, EnumPlayerPart.BODY, bodyDebuffs),
            new DamageablePart(config.maxHealthRightArm, false, EnumPlayerPart.RIGHT_ARM, armDebuffs),
            new DamageablePart(config.maxHealthRightLeg, false, EnumPlayerPart.RIGHT_LEG, legFootDebuffs),
            new DamageablePart(config.maxHealthRightFoot, false, EnumPlayerPart.RIGHT_FOOT, legFootDebuffs),
            isTemp);
        for (IDebuff debuff : armDebuffs) {
            if (debuff instanceof SharedDebuff) {
                this.sharedDebuffs.add((SharedDebuff) debuff);
            }
        }
        for (IDebuff debuff : legFootDebuffs) {
            if (debuff instanceof SharedDebuff) {
                this.sharedDebuffs.add((SharedDebuff) debuff);
            }
        }
    }

    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound tagCompound = new NBTTagCompound();
        tagCompound.setTag("head", HEAD.serializeNBT());
        tagCompound.setTag("leftArm", LEFT_ARM.serializeNBT());
        tagCompound.setTag("leftLeg", LEFT_LEG.serializeNBT());
        tagCompound.setTag("leftFoot", LEFT_FOOT.serializeNBT());
        tagCompound.setTag("body", BODY.serializeNBT());
        tagCompound.setTag("rightArm", RIGHT_ARM.serializeNBT());
        tagCompound.setTag("rightLeg", RIGHT_LEG.serializeNBT());
        tagCompound.setTag("rightFoot", RIGHT_FOOT.serializeNBT());
        tagCompound.setInteger("morphineTicks", morphineTicksLeft);
        tagCompound.setBoolean("hasTutorial", hasTutorial);
        return tagCompound;
    }

    @Override
    public void deserializeNBT(@Nullable NBTTagCompound nbt) {
        if (nbt == null) {
            return;
        }
        if (nbt.hasKey("head", Constants.NBT.TAG_COMPOUND)) {
            HEAD.deserializeNBT(nbt.getCompoundTag("head"));
        }
        if (nbt.hasKey("leftArm", Constants.NBT.TAG_COMPOUND)) {
            LEFT_ARM.deserializeNBT(nbt.getCompoundTag("leftArm"));
        }
        if (nbt.hasKey("leftLeg", Constants.NBT.TAG_COMPOUND)) {
            LEFT_LEG.deserializeNBT(nbt.getCompoundTag("leftLeg"));
        }
        if (nbt.hasKey("leftFoot", Constants.NBT.TAG_COMPOUND)) {
            LEFT_FOOT.deserializeNBT(nbt.getCompoundTag("leftFoot"));
        }
        if (nbt.hasKey("body", Constants.NBT.TAG_COMPOUND)) {
            BODY.deserializeNBT(nbt.getCompoundTag("body"));
        }
        if (nbt.hasKey("rightArm", Constants.NBT.TAG_COMPOUND)) {
            RIGHT_ARM.deserializeNBT(nbt.getCompoundTag("rightArm"));
        }
        if (nbt.hasKey("rightLeg", Constants.NBT.TAG_COMPOUND)) {
            RIGHT_LEG.deserializeNBT(nbt.getCompoundTag("rightLeg"));
        }
        if (nbt.hasKey("rightFoot", Constants.NBT.TAG_COMPOUND)) {
            RIGHT_FOOT.deserializeNBT(nbt.getCompoundTag("rightFoot"));
        }
        if (nbt.hasKey("morphineTicks")) {
            morphineTicksLeft = nbt.getInteger("morphineTicks");
        }
        if (nbt.hasKey("hasTutorial")) {
            hasTutorial = nbt.getBoolean("hasTutorial");
        }
        prevAbsorption = getAbsorption();
        absorptionLoadedFromNbt = true;
    }

    @Override
    public void tick(World world, EntityPlayer player) {
        if (isDead(player)) {
            return;
        }

        float currentHealth = getCurrentHealth();
        if (currentHealth <= 0F) {
            FirstAid.LOG.error("Got {} health left, but player isn't marked as dead!", currentHealth);
            return;
        }

        if (!this.isTemp) {
            float maxModelHealth = getCurrentMaxHealth();
            float newCurrentHealth = (currentHealth / maxModelHealth) * player.getMaxHealth();
            if (Float.isInfinite(newCurrentHealth) || Float.isNaN(newCurrentHealth)) {
                FirstAid.LOG.error("Error calculating current health: value was {}", newCurrentHealth);
            } else {
                float clamped = Math
                    .max(Math.min(0.01F, player.getMaxHealth()), Math.min(player.getMaxHealth(), newCurrentHealth));
                if (clamped != prevHealthCurrent) {
                    player.setHealth(clamped);
                }
                prevHealthCurrent = clamped;
            }
        }

        if (!world.isRemote) {
            syncAbsorption(player);
        }

        if (!this.hasTutorial && PlayerDataManager.tutorialDone.contains(player.getCommandSenderName())) {
            this.hasTutorial = true;
        }

        if (FirstAid.scaleMaxHealth) {
            float globalFactor = player.getMaxHealth() / 20F;
            if (prevScaleFactor != globalFactor) {
                int reduced = 0;
                int added = 0;
                for (AbstractDamageablePart part : this) {
                    int result = Math.round(part.initialMaxHealth * globalFactor);
                    if (result % 2 == 1) {
                        int partMaxHealth = part.getMaxHealth();
                        if (part.currentHealth < partMaxHealth && reduced < 4) {
                            result--;
                            reduced++;
                        } else if (part.currentHealth > partMaxHealth && added < 4) {
                            result++;
                            added++;
                        } else if (reduced > added) {
                            result++;
                            added++;
                        } else {
                            result--;
                            reduced++;
                        }
                    }
                    part.setMaxHealth(result);
                }
                prevScaleFactor = globalFactor;
            }
        }

        if (!world.isRemote && world instanceof WorldServer
            && FirstAid.activeHealingConfig != null
            && FirstAid.activeHealingConfig.sleepHealing > 0F) {
            WorldServer worldServer = (WorldServer) world;
            if (worldServer.areAllPlayersAsleep()) {
                HealthDistribution.distributeHealth(FirstAid.activeHealingConfig.sleepHealing, player, true);
            }
        }

        boolean tickDebuffs = morphineTicksLeft == 0 && FirstAidConfig.debuffs.enableDebuffs;
        for (AbstractDamageablePart part : this) {
            part.tick(world, player, tickDebuffs);
        }
        if (morphineTicksLeft <= 0) {
            if (FirstAidConfig.debuffs.enableDebuffs) {
                for (SharedDebuff sharedDebuff : sharedDebuffs) {
                    sharedDebuff.tick(player);
                }
            }
        } else {
            morphineTicksLeft--;
        }
    }

    private void syncAbsorption(EntityPlayer player) {
        float vanillaAbsorption = player.getAbsorptionAmount();
        float modelAbsorption = getAbsorption();
        if (absorptionLoadedFromNbt) {
            absorptionLoadedFromNbt = false;
            if (modelAbsorption > 0.001F && Math.abs(vanillaAbsorption - modelAbsorption) > 0.001F) {
                player.setAbsorptionAmount(modelAbsorption);
                prevAbsorption = modelAbsorption;
                return;
            }
            prevAbsorption = vanillaAbsorption;
        }
        if (Math.abs(vanillaAbsorption - prevAbsorption) > 0.001F) {
            setAbsorption(vanillaAbsorption);
            float clampedAbsorption = getAbsorption();
            if (Math.abs(vanillaAbsorption - clampedAbsorption) > 0.001F) {
                player.setAbsorptionAmount(clampedAbsorption);
            }
            if (player instanceof EntityPlayerMP) {
                EntityPlayerMP playerMP = (EntityPlayerMP) player;
                if (playerMP.playerNetServerHandler != null) {
                    FirstAid.NETWORKING.sendTo(new MessageApplyAbsorption(clampedAbsorption), playerMP);
                }
            }
            prevAbsorption = clampedAbsorption;
        } else if (Math.abs(modelAbsorption - vanillaAbsorption) > 0.001F) {
            player.setAbsorptionAmount(modelAbsorption);
            prevAbsorption = modelAbsorption;
        }
    }

    @Override
    public void applyMorphine() {
        morphineTicksLeft = (RAND.nextInt(5) * 20 * 15) + (20 * 210);
    }

    @Override
    public int getMorphineTicks() {
        return morphineTicksLeft;
    }

    @Override
    @Nonnull
    public Iterator<AbstractDamageablePart> iterator() {
        return new Iterator<AbstractDamageablePart>() {

            private byte count = 1;

            @Override
            public boolean hasNext() {
                return count <= 8;
            }

            @Override
            public AbstractDamageablePart next() {
                if (count > 8) {
                    throw new NoSuchElementException();
                }
                AbstractDamageablePart part = getFromEnum(EnumPlayerPart.fromID(count));
                count++;
                return part;
            }
        };
    }

    @Override
    public float getCurrentHealth() {
        float currentHealth = 0F;
        for (AbstractDamageablePart part : this) {
            currentHealth += part.currentHealth;
        }
        return currentHealth;
    }

    @Override
    public int getCurrentMaxHealth() {
        int maxHealth = 0;
        for (AbstractDamageablePart part : this) {
            maxHealth += part.getMaxHealth();
        }
        return maxHealth;
    }

    @Override
    public boolean isDead(@Nullable EntityPlayer player) {
        if (player != null && (player.isDead || player.getHealth() <= 0F)) {
            return true;
        }
        if (getCurrentHealth() <= 0F) {
            return true;
        }
        for (AbstractDamageablePart part : this) {
            if (part.canCauseDeath && part.currentHealth <= 0F) {
                return true;
            }
        }
        return false;
    }

    @Override
    public float getAbsorption() {
        float value = 0F;
        for (AbstractDamageablePart part : this) {
            value += part.getAbsorption();
        }
        return value;
    }

    @Override
    public void setAbsorption(float absorption) {
        final float newAbsorption = Math.max(0F, absorption) / 8F;
        for (AbstractDamageablePart part : this) {
            part.setAbsorption(newAbsorption);
        }
        this.prevAbsorption = getAbsorption();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getMaxRenderSize() {
        int max = 0;
        for (AbstractDamageablePart part : this) {
            max = Math.max(max, (int) (part.getMaxHealth() + part.getAbsorption() + 0.9999F));
        }
        return (int) (((max + 1) / 2F) * 9);
    }
}
