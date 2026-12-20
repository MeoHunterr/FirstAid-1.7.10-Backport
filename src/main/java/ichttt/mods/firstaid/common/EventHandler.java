package ichttt.mods.firstaid.common;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraft.util.FoodStats;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.damagesystem.distribution.HealthDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.PreferredDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDamageModelProperties;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageReceiveConfiguration;
import ichttt.mods.firstaid.common.network.MessageResync;
import ichttt.mods.firstaid.common.util.ArmorUtils;
import ichttt.mods.firstaid.common.util.CommonUtils;
import ichttt.mods.firstaid.common.util.ProjectileHelper;

public class EventHandler {

    public static final EventHandler INSTANCE = new EventHandler();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onLivingHurt(LivingHurtEvent event) {
        EntityLivingBase entity = event.entityLiving;
        if (entity == null || entity.worldObj.isRemote
            || !(entity instanceof EntityPlayer)
            || entity instanceof FakePlayer) {
            return;
        }
        EntityPlayer player = (EntityPlayer) entity;
        DamageSource source = event.source != null ? event.source : DamageSource.generic;
        boolean invulnerable = player.capabilities.isCreativeMode || player.capabilities.disableDamage
            || player.isEntityInvulnerable();
        if (invulnerable && !source.canHarmInCreative()) {
            return;
        }

        float amountToDamage = event.ammount;
        if (amountToDamage <= 0F) {
            return;
        }

        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return;
        }

        boolean isKillCommand = amountToDamage >= 3.4028235E37F;
        if (isKillCommand) {
            for (AbstractDamageablePart part : damageModel) {
                part.currentHealth = 0F;
                part.setAbsorption(0F);
            }
            if (player instanceof EntityPlayerMP) {
                FirstAid.NETWORKING.sendTo(new MessageResync(damageModel), (EntityPlayerMP) player);
            }
            event.setCanceled(true);
            CommonUtils.killPlayer(player, source);
            return;
        }

        amountToDamage = ArmorUtils.applyGlobalPotionModifiers(player, source, amountToDamage);
        if (amountToDamage != 0.0F) {
            player.addExhaustion(source.getHungerDamage());
            float currentHealth = player.getHealth();
            player.func_110142_aN()
                .func_94547_a(source, currentHealth, amountToDamage);
        }

        boolean addStat = amountToDamage < 3.4028235E37F;
        IDamageDistribution damageDistribution = FirstAidRegistryImpl.INSTANCE.getExplicitDamageDistribution(source);
        if (damageDistribution == null && source.isProjectile() && source.getSourceOfDamage() != null) {
            Integer hitSlot = ProjectileHelper.getPartByPosition(source.getSourceOfDamage(), player);
            if (hitSlot != null) {
                damageDistribution = new PreferredDamageDistribution(hitSlot.intValue());
            }
        }
        if (damageDistribution == null) {
            damageDistribution = FirstAidRegistryImpl.INSTANCE.getDamageDistribution(source);
        }

        float left = damageDistribution.distributeDamage(amountToDamage, player, source, addStat);
        if (left > 0F) {
            RandomDamageDistribution.NEAREST_KILL.distributeDamage(left, player, source, addStat);
        }

        event.setCanceled(true);
        if (damageModel.isDead(player)) {
            CommonUtils.killPlayer(player, source);
        } else {
            float currentTotal = damageModel.getCurrentHealth();
            int maxTotal = damageModel.getCurrentMaxHealth();
            if (maxTotal > 0) {
                float scaledHealth = (currentTotal / (float) maxTotal) * player.getMaxHealth();
                if (!Float.isNaN(scaledHealth) && !Float.isInfinite(scaledHealth)) {
                    float minAlive = Math.min(0.01F, player.getMaxHealth());
                    player.setHealth(Math.max(minAlive, Math.min(player.getMaxHealth(), scaledHealth)));
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onLivingHeal(LivingHealEvent event) {
        EntityLivingBase entity = event.entityLiving;
        if (entity == null || entity.worldObj.isRemote
            || !(entity instanceof EntityPlayer)
            || entity instanceof FakePlayer) {
            return;
        }
        EntityPlayer player = (EntityPlayer) entity;
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return;
        }

        event.setCanceled(true);
        if (FirstAid.activeHealingConfig == null || !FirstAid.activeHealingConfig.allowOtherHealingItems) {
            return;
        }

        float amount = event.amount;
        if (amount <= 0F) {
            return;
        }

        if (isFromFoodStats()) {
            if (!FirstAid.activeHealingConfig.allowNaturalRegeneration || !player.worldObj.getGameRules()
                .getGameRuleBooleanValue("naturalRegeneration")) {
                return;
            }
            amount = amount * (float) FirstAid.activeHealingConfig.naturalRegenMultiplier;
        } else {
            amount = amount * (float) FirstAid.activeHealingConfig.otherRegenMultiplier;
        }

        if (amount > 0F) {
            HealthDistribution.distribute(amount, damageModel, player, true);
        }
    }

    private static boolean isFromFoodStats() {
        String foodStatsName = FoodStats.class.getName();
        for (StackTraceElement element : Thread.currentThread()
            .getStackTrace()) {
            if (foodStatsName.equals(element.getClassName())) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onLivingDeath(LivingDeathEvent event) {
        EntityLivingBase entityLiving = event.entityLiving;
        if (entityLiving instanceof EntityPlayer && !(entityLiving instanceof FakePlayer)
            && !entityLiving.worldObj.isRemote) {
            PlayerDataManager.clearPlayer((EntityPlayer) entityLiving);
        }
    }

    @SubscribeEvent
    public void onEntityConstructing(EntityEvent.EntityConstructing event) {
        if (event.entity instanceof EntityPlayer && !(event.entity instanceof FakePlayer)) {
            EntityPlayer player = (EntityPlayer) event.entity;
            if (PlayerDamageModelProperties.get(player) == null) {
                PlayerDamageModelProperties.register(player);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        if (event.entityPlayer == null || event.entityPlayer instanceof FakePlayer || event.original == null) {
            return;
        }
        PlayerDamageModelProperties oldProps = PlayerDamageModelProperties.get(event.original);
        if (oldProps == null) {
            return;
        }
        PlayerDamageModelProperties newProps = PlayerDamageModelProperties.get(event.entityPlayer);
        if (newProps == null) {
            newProps = PlayerDamageModelProperties.register(event.entityPlayer);
        }
        newProps.copyFrom(oldProps, event.wasDeath);
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && CommonUtils.isSurvivalOrAdventure(event.player)
            && !(event.player instanceof FakePlayer)) {
            PlayerDataManager.tickPlayer(event.player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onPlayerLoggedIn(PlayerLoggedInEvent event) {
        if (event.player != null && !event.player.worldObj.isRemote && event.player instanceof EntityPlayerMP) {
            EntityPlayerMP playerMP = (EntityPlayerMP) event.player;
            FirstAid.initServerConfig();
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(playerMP);
            if (damageModel == null) {
                return;
            }
            if (damageModel.hasTutorial) {
                PlayerDataManager.tutorialDone.add(playerMP.getCommandSenderName());
            }
            FirstAid.LOG
                .debug("Sending FirstAid configuration and damage model to {}", playerMP.getCommandSenderName());
            FirstAid.NETWORKING.sendTo(
                new MessageReceiveConfiguration(
                    damageModel,
                    FirstAidConfig.externalHealing,
                    FirstAidConfig.damageSystem,
                    FirstAidConfig.scaleMaxHealth,
                    FirstAidConfig.capMaxHealth),
                playerMP);
        }
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        if (event.player != null && !event.player.worldObj.isRemote && event.player instanceof EntityPlayerMP) {
            EntityPlayerMP playerMP = (EntityPlayerMP) event.player;
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(playerMP);
            if (damageModel != null) {
                FirstAid.NETWORKING.sendTo(new MessageResync(damageModel), playerMP);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerChangedDimensionEvent event) {
        if (event.player != null && !event.player.worldObj.isRemote && event.player instanceof EntityPlayerMP) {
            EntityPlayerMP playerMP = (EntityPlayerMP) event.player;
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(playerMP);
            if (damageModel != null) {
                FirstAid.NETWORKING.sendTo(new MessageResync(damageModel), playerMP);
            }
        }
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        World world = event.world;
        if (world != null && !world.isRemote) {
            FirstAid.initServerConfig();
            world.getGameRules()
                .setOrCreateGameRule(
                    "naturalRegeneration",
                    Boolean.toString(FirstAidConfig.externalHealing.allowNaturalRegeneration));
        }
    }
}
