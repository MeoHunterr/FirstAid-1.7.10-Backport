package ichttt.mods.firstaid.common.damagesystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.World;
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
import ichttt.mods.firstaid.common.DataWatcherWrapper;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.damagesystem.debuff.SharedDebuff;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageApplyAbsorption;
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;
import ichttt.mods.firstaid.common.potion.FirstAidPotion;
import ichttt.mods.firstaid.common.util.CommonUtils;

public class PlayerDamageModel extends AbstractPlayerDamageModel {

    private static final Random RAND = new Random();

    private int morphineTicksLeft = 0;
    private boolean needsMorphineUpdate = false;
    private int sleepBlockTicks = 0;
    private int resyncTimer = -1;
    private float prevHealthCurrent = -1F;
    private float prevAbsorption = 0F;
    private boolean absorptionLoadedFromNbt = false;
    private float prevScaleFactor = 0F;
    private long lastHealApplyTick = Long.MIN_VALUE;
    private long lastRefreshRequestTick = Long.MIN_VALUE;
    private final boolean noCritical;
    private final Set<SharedDebuff> sharedDebuffs = new HashSet<SharedDebuff>();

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
        this.noCritical = !config.causeDeathBody && !config.causeDeathHead;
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
        if (morphineTicksLeft > 0) {
            tagCompound.setInteger("morphineTicks", morphineTicksLeft);
        }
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
            if (morphineTicksLeft > 0 && FirstAid.MORPHINE != null) {
                needsMorphineUpdate = true;
            }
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

        if (sleepBlockTicks > 0) {
            sleepBlockTicks--;
        } else if (sleepBlockTicks < 0) {
            sleepBlockTicks = 0;
        }

        if (!world.isRemote && resyncTimer >= 0) {
            if (resyncTimer > 0) {
                resyncTimer--;
            }
            if (resyncTimer == 0 && player instanceof EntityPlayerMP
                && ((EntityPlayerMP) player).playerNetServerHandler != null) {
                FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(this, true), (EntityPlayerMP) player);
                resyncTimer = -1;
            }
        }

        if (needsMorphineUpdate && !world.isRemote) {
            needsMorphineUpdate = false;
            if (morphineTicksLeft > 0 && FirstAid.MORPHINE != null) {
                player.addPotionEffect(FirstAidPotion.createMorphineEffect(morphineTicksLeft));
                morphineTicksLeft = 0;
            }
        }

        float newCurrentHealth = calculateNewCurrentHealth(player);
        if (Float.isInfinite(newCurrentHealth) || Float.isNaN(newCurrentHealth)) {
            FirstAid.LOG.error("Error calculating current health: value was {}", newCurrentHealth);
            return;
        } else if (!this.isTemp) {
            if (newCurrentHealth <= 0F) {
                FirstAid.LOG.error("Got {} health left, but isn't marked as dead!", newCurrentHealth);
                return;
            }
            float clamped = Math
                .max(Math.min(0.01F, player.getMaxHealth()), Math.min(player.getMaxHealth(), newCurrentHealth));
            if (clamped != prevHealthCurrent) {
                setVanillaHealth(player, clamped);
            }
            prevHealthCurrent = clamped;
        }

        if (!world.isRemote) {
            syncAbsorption(player);
        }

        if (!this.hasTutorial && PlayerDataManager.tutorialDone.contains(player.getCommandSenderName())) {
            this.hasTutorial = true;
        }

        if (FirstAid.scaleMaxHealth) {
            runScaleLogic(player);
        }

        if (FirstAid.MORPHINE != null && !needsMorphineUpdate) {
            PotionEffect morphineEffect = player.getActivePotionEffect(FirstAid.MORPHINE);
            if (morphineEffect != null) {
                if (!world.isRemote) {
                    List<ItemStack> curativeItems = morphineEffect.getCurativeItems();
                    if (curativeItems == null || !curativeItems.isEmpty()) {
                        morphineEffect.setCurativeItems(Collections.<ItemStack>emptyList());
                    }
                }
                morphineTicksLeft = morphineEffect.getDuration();
            } else {
                morphineTicksLeft = 0;
            }
        }
        boolean morphineActive = isMorphineActive(player);
        boolean tickDebuffs = !morphineActive && FirstAidConfig.debuffs.enableDebuffs;
        for (AbstractDamageablePart part : this) {
            part.tick(world, player, tickDebuffs);
        }
        if (tickDebuffs) {
            for (SharedDebuff sharedDebuff : sharedDebuffs) {
                sharedDebuff.tick(player);
            }
        }
        if (FirstAid.MORPHINE == null && morphineTicksLeft > 0 && !needsMorphineUpdate) {
            morphineTicksLeft--;
        }
    }

    public float calculateNewCurrentHealth(EntityPlayer player) {
        FirstAidConfig.VanillaHealthCalculationMode mode = FirstAid.vanillaHealthCalculation != null
            ? FirstAid.vanillaHealthCalculation
            : FirstAidConfig.vanillaHealthCalculation;
        if (noCritical) {
            mode = FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_ALL;
        }
        switch (mode) {
            case AVERAGE_CRITICAL: {
                int maxHealth = 0;
                float currentHealth = 0F;
                for (AbstractDamageablePart part : this) {
                    if (part.canCauseDeath) {
                        currentHealth += part.currentHealth;
                        maxHealth += part.getMaxHealth();
                    }
                }
                return maxHealth > 0 ? (currentHealth / (float) maxHealth) * player.getMaxHealth() : 0F;
            }
            case MIN_CRITICAL: {
                AbstractDamageablePart minimal = null;
                for (AbstractDamageablePart part : this) {
                    if (part.canCauseDeath) {
                        if (minimal == null || part.currentHealth < minimal.currentHealth) {
                            minimal = part;
                        }
                    }
                }
                if (minimal == null || minimal.getMaxHealth() <= 0) {
                    return 0F;
                }
                return (minimal.currentHealth / (float) minimal.getMaxHealth()) * player.getMaxHealth();
            }
            case CRITICAL_50_PERCENT_OTHER_50_PERCENT: {
                int maxNormal = 0;
                float currentNormal = 0F;
                int maxCritical = 0;
                float currentCritical = 0F;
                for (AbstractDamageablePart part : this) {
                    if (part.canCauseDeath) {
                        currentCritical += part.currentHealth;
                        maxCritical += part.getMaxHealth();
                    } else {
                        currentNormal += part.currentHealth;
                        maxNormal += part.getMaxHealth();
                    }
                }
                float normalPct = maxNormal > 0 ? (currentNormal / (float) maxNormal) : 0F;
                float critPct = maxCritical > 0 ? (currentCritical / (float) maxCritical) : 0F;
                return ((normalPct + critPct) / 2F) * player.getMaxHealth();
            }
            case AVERAGE_ALL:
            default: {
                int maxHealth = getCurrentMaxHealth();
                return maxHealth > 0 ? (getCurrentHealth() / (float) maxHealth) * player.getMaxHealth() : 0F;
            }
        }
    }

    public static void setVanillaHealth(EntityPlayer player, float health) {
        DataWatcherWrapper wrapper = DataWatcherWrapper.getWrapper(player);
        if (wrapper != null) {
            wrapper.setHealthDirect(health);
        } else {
            player.setHealth(health);
        }
    }

    @Override
    public void runScaleLogic(EntityPlayer player) {
        if (!FirstAid.scaleMaxHealth || player == null) {
            return;
        }
        float maxHealth = player.getMaxHealth();
        if (Float.isNaN(maxHealth) || Float.isInfinite(maxHealth) || maxHealth <= 0F) {
            return;
        }
        float globalFactor = maxHealth / 20F;
        if (prevScaleFactor != globalFactor) {
            if (FirstAidConfig.debug) {
                FirstAid.LOG.info("Starting health scaling factor {} -> {}", prevScaleFactor, globalFactor);
            }
            int reduced = 0;
            int added = 0;
            float expectedNewMaxHealth = 0F;
            int newMaxHealth = 0;
            for (AbstractDamageablePart part : this) {
                float floatResult = part.initialMaxHealth * globalFactor;
                expectedNewMaxHealth += floatResult;
                int result = (int) floatResult;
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
                newMaxHealth += part.getMaxHealth();
            }

            // Stage 2 correcting loop (1.12.2 parity)
            if (Math.abs(expectedNewMaxHealth - newMaxHealth) >= 2F) {
                List<AbstractDamageablePart> parts = new ArrayList<AbstractDamageablePart>(8);
                for (AbstractDamageablePart part : this) {
                    parts.add(part);
                }
                parts.sort(Comparator.comparingInt(AbstractDamageablePart::getMaxHealth));
                boolean add = expectedNewMaxHealth > newMaxHealth;
                int safety = 0;
                while (Math.abs(expectedNewMaxHealth - newMaxHealth) >= 2F && safety < 64) {
                    boolean changed = false;
                    for (AbstractDamageablePart part : parts) {
                        if (Math.abs(expectedNewMaxHealth - newMaxHealth) < 2F) {
                            break;
                        }
                        int before = part.getMaxHealth();
                        int target = add ? before + 2 : before - 2;
                        part.setMaxHealth(target);
                        int after = part.getMaxHealth();
                        if (after != before) {
                            newMaxHealth += (after - before);
                            changed = true;
                        }
                    }
                    if (!changed) {
                        break;
                    }
                    safety++;
                }
            }
            prevScaleFactor = globalFactor;
            if (player.worldObj != null && !player.worldObj.isRemote) {
                scheduleResync();
            }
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
            if (modelAbsorption <= 0.001F && vanillaAbsorption > 0.001F) {
                prevAbsorption = 0F;
            } else {
                prevAbsorption = vanillaAbsorption;
            }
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

    private boolean isMorphineActive(@Nullable EntityPlayer player) {
        if (player != null && FirstAid.MORPHINE != null && player.isPotionActive(FirstAid.MORPHINE)) {
            return true;
        }
        return morphineTicksLeft > 0;
    }

    @Override
    @Deprecated
    public void applyMorphine() {
        morphineTicksLeft = (RAND.nextInt(5) * 20 * 15) + (20 * 210);
        needsMorphineUpdate = true;
    }

    @Override
    public void applyMorphine(EntityPlayer player) {
        int duration = (RAND.nextInt(5) * 20 * 15) + (20 * 210);
        if (player != null && FirstAid.MORPHINE != null) {
            player.addPotionEffect(FirstAidPotion.createMorphineEffect(duration));
        } else {
            morphineTicksLeft = duration;
        }
    }

    @Override
    @Deprecated
    public int getMorphineTicks() {
        return morphineTicksLeft;
    }

    @Override
    public int getMorphineTicks(@Nullable EntityPlayer player) {
        if (player != null && FirstAid.MORPHINE != null) {
            PotionEffect effect = player.getActivePotionEffect(FirstAid.MORPHINE);
            if (effect != null) {
                return effect.getDuration();
            }
        }
        return morphineTicksLeft;
    }

    @Override
    public void sleepHeal(EntityPlayer player) {
        if (sleepBlockTicks > 0) {
            return;
        }
        FirstAidConfig.ExternalHealing healCfg = FirstAid.activeHealingConfig != null ? FirstAid.activeHealingConfig
            : FirstAidConfig.externalHealing;
        if (healCfg.sleepHealPercentage <= 0.0D) {
            return;
        }
        CommonUtils.healPlayerByPercentage(healCfg.sleepHealPercentage, this, player);
        sleepBlockTicks = 20;
    }

    @Override
    public void revivePlayer(EntityPlayer player) {
        if (FirstAidConfig.debug) {
            CommonUtils.debugLogStacktrace("Reviving player");
        }
        player.isDead = false;
        for (AbstractDamageablePart part : this) {
            if ((part.canCauseDeath || noCritical) && part.currentHealth <= 0F) {
                part.currentHealth = 1F;
            }
        }
        if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).playerNetServerHandler != null) {
            FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(this, true), (EntityPlayerMP) player);
        }
    }

    public boolean tryAcquireHealApplyCooldown(long worldTime, long requiredTicks) {
        if (lastHealApplyTick != Long.MIN_VALUE && worldTime >= lastHealApplyTick
            && (worldTime - lastHealApplyTick) < requiredTicks) {
            return false;
        }
        lastHealApplyTick = worldTime;
        return true;
    }

    public boolean tryAcquireRefreshRequestCooldown(long worldTime, long cooldownTicks) {
        if (lastRefreshRequestTick != Long.MIN_VALUE && worldTime >= lastRefreshRequestTick
            && (worldTime - lastRefreshRequestTick) < cooldownTicks) {
            return false;
        }
        lastRefreshRequestTick = worldTime;
        return true;
    }

    @Override
    public void scheduleResync() {
        if (resyncTimer == -1 || resyncTimer > 3) {
            resyncTimer = 3;
        }
    }

    @Override
    public boolean hasNoCritical() {
        return noCritical;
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
        if (noCritical) {
            boolean dead = true;
            for (AbstractDamageablePart part : this) {
                if (part.currentHealth > 0F) {
                    dead = false;
                    break;
                }
            }
            return dead;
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
        return FirstAid.proxy.getMaxRenderSize(this);
    }
}
