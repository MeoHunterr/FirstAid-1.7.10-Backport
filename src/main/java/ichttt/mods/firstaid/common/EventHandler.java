package ichttt.mods.firstaid.common;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraft.util.FoodStats;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.WorldEvent;

import org.apache.commons.lang3.tuple.Pair;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.distribution.DamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.HealthDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.StandardDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDamageModelProperties;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageConfiguration;
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;
import ichttt.mods.firstaid.common.util.CommonUtils;
import ichttt.mods.firstaid.common.util.PlayerSizeHelper;

public class EventHandler {

    public static final EventHandler INSTANCE = new EventHandler();
    public static final int MAX_SERVER_TASKS = 4096;

    private final Set<String> pendingDeathRespawns = Collections
        .newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private final ConcurrentLinkedQueue<Runnable> serverTaskQueue = new ConcurrentLinkedQueue<Runnable>();
    private final AtomicInteger serverTaskCount = new AtomicInteger(0);

    public boolean scheduleServerTask(Runnable task) {
        if (task == null) {
            return false;
        }
        int current;
        do {
            current = serverTaskCount.get();
            if (current >= MAX_SERVER_TASKS) {
                FirstAid.LOG.debug("Server task queue full ({}), dropping network task", MAX_SERVER_TASKS);
                return false;
            }
        } while (!serverTaskCount.compareAndSet(current, current + 1));
        serverTaskQueue.add(task);
        return true;
    }

    public void drainServerTasks() {
        int processed = 0;
        Runnable task;
        while (processed < MAX_SERVER_TASKS && (task = serverTaskQueue.poll()) != null) {
            serverTaskCount.decrementAndGet();
            processed++;
            try {
                task.run();
            } catch (Exception e) {
                FirstAid.LOG.error("Error executing scheduled server network task", e);
            }
        }
    }

    public void clearServerTasks() {
        while (serverTaskQueue.poll() != null) {
            serverTaskCount.decrementAndGet();
        }
        if (serverTaskQueue.isEmpty()) {
            serverTaskCount.set(0);
        }
    }

    public int getPendingServerTaskCount() {
        return Math.max(0, serverTaskCount.get());
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            drainServerTasks();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onLivingHurt(LivingHurtEvent event) {
        EntityLivingBase entity = event.entityLiving;
        if (entity == null || entity.worldObj == null
            || entity.worldObj.isRemote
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
        if (Float.isNaN(amountToDamage)) {
            FirstAid.LOG
                .warn("Received NaN damage from source {}; canceling to protect player health", source.damageType);
            event.setCanceled(true);
            return;
        }
        if (amountToDamage <= 0F) {
            return;
        }

        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return;
        }

        boolean isKillCommand = Float.isInfinite(amountToDamage) || amountToDamage >= 3.4028235E37F;
        if (isKillCommand) {
            for (AbstractDamageablePart part : damageModel) {
                part.currentHealth = 0F;
                part.setAbsorption(0F);
            }
            if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).playerNetServerHandler != null) {
                FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(damageModel, false), (EntityPlayerMP) player);
            }
            event.setCanceled(true);
            CommonUtils.killPlayer(player, source, false);
            return;
        }

        if (!source.isUnblockable() && player.isBlocking() && amountToDamage > 0.0F) {
            amountToDamage = (1.0F + amountToDamage) * 0.5F;
        }

        // 1. Check explicit static/dynamic registry binding FIRST (preserves Bug #11)
        IDamageDistribution damageDistribution = FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(source);

        // 2. Projectile ray-trace locational hit detection (PlayerSizeHelper)
        if (damageDistribution == null && source.isProjectile() && source.getSourceOfDamage() != null) {
            Integer hitSlot = PlayerSizeHelper.getSlotTypeForProjectileHit(source.getSourceOfDamage(), player);
            if (hitSlot != null) {
                damageDistribution = new StandardDamageDistribution(
                    Collections.singletonList(Pair.of(hitSlot, CommonUtils.getPartArrayForSlot(hitSlot.intValue()))),
                    false,
                    true);
            }
        }

        // 3. Mob melee height-based locational distribution
        if (damageDistribution == null) {
            damageDistribution = PlayerSizeHelper.getMeleeDistribution(player, source);
        }

        // 4. Default random fallback
        if (damageDistribution == null) {
            damageDistribution = RandomDamageDistribution.getDefault();
        }

        DamageDistribution
            .handleDamageTaken(damageDistribution, damageModel, amountToDamage, player, source, false, true, false);

        event.setCanceled(true);
        if (!damageModel.isDead(player)) {
            float scaledHealth = damageModel instanceof PlayerDamageModel
                ? ((PlayerDamageModel) damageModel).calculateNewCurrentHealth(player)
                : (damageModel.getCurrentHealth() / Math.max(1F, (float) damageModel.getCurrentMaxHealth()))
                    * player.getMaxHealth();
            if (!Float.isNaN(scaledHealth) && !Float.isInfinite(scaledHealth)) {
                float minAlive = Math.min(0.01F, player.getMaxHealth());
                PlayerDamageModel
                    .setVanillaHealth(player, Math.max(minAlive, Math.min(player.getMaxHealth(), scaledHealth)));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onLivingHeal(LivingHealEvent event) {
        EntityLivingBase entity = event.entityLiving;
        if (entity == null || entity.worldObj == null
            || !(entity instanceof EntityPlayer)
            || entity instanceof FakePlayer) {
            return;
        }
        event.setCanceled(true);
        if (entity.worldObj.isRemote) {
            return;
        }
        EntityPlayer player = (EntityPlayer) entity;
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return;
        }

        if (FirstAid.activeHealingConfig == null || !FirstAid.activeHealingConfig.allowOtherHealingItems) {
            return;
        }

        float amount = event.amount;
        if (Float.isNaN(amount) || Float.isInfinite(amount) || amount <= 0F) {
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

    @SubscribeEvent
    public void onEntityConstructing(EntityEvent.EntityConstructing event) {
        if (event.entity instanceof EntityPlayer && !(event.entity instanceof FakePlayer)) {
            EntityPlayer player = (EntityPlayer) event.entity;
            if (PlayerDamageModelProperties.get(player) == null) {
                PlayerDamageModelProperties.register(player);
            }
            DataWatcherWrapper.attachIfEnabled(player);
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
        String playerName = event.entityPlayer.getCommandSenderName();
        if (event.wasDeath) {
            pendingDeathRespawns.add(playerName);
        } else {
            pendingDeathRespawns.remove(playerName);
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && CommonUtils.isSurvivalOrAdventure(event.player)
            && !(event.player instanceof FakePlayer)) {
            PlayerDataManager.tickPlayer(event.player);
        }
    }

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase == TickEvent.Phase.START && event.world instanceof WorldServer && !event.world.isRemote) {
            WorldServer world = (WorldServer) event.world;
            if (world.areAllPlayersAsleep()) {
                for (Object obj : world.playerEntities) {
                    if (obj instanceof EntityPlayer && !(obj instanceof FakePlayer)) {
                        EntityPlayer player = (EntityPlayer) obj;
                        if (player.isPlayerFullyAsleep()) {
                            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
                            if (damageModel != null) {
                                damageModel.sleepHeal(player);
                            }
                        }
                    }
                }
            }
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
            FirstAid.NETWORKING.sendTo(MessageConfiguration.createFromActiveConfig(damageModel), playerMP);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerLoggedOutEvent event) {
        if (event.player != null) {
            String name = event.player.getCommandSenderName();
            if (name != null) {
                pendingDeathRespawns.remove(name);
                PlayerDataManager.tutorialDone.remove(name);
            }
        }
    }

    public void clearPendingDeathRespawns() {
        pendingDeathRespawns.clear();
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        if (event.player != null && !event.player.worldObj.isRemote && event.player instanceof EntityPlayerMP) {
            EntityPlayerMP playerMP = (EntityPlayerMP) event.player;
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(playerMP);
            if (damageModel != null) {
                damageModel.runScaleLogic(playerMP);
                boolean wasDeath = pendingDeathRespawns.remove(playerMP.getCommandSenderName());
                if (wasDeath) {
                    for (AbstractDamageablePart part : damageModel) {
                        part.heal(part.getMaxHealth(), playerMP, false);
                    }
                }
                damageModel.scheduleResync();
                if (playerMP.playerNetServerHandler != null) {
                    FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(damageModel, true), playerMP);
                }
            }
        }
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerChangedDimensionEvent event) {
        if (event.player != null && !event.player.worldObj.isRemote && event.player instanceof EntityPlayerMP) {
            EntityPlayerMP playerMP = (EntityPlayerMP) event.player;
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(playerMP);
            if (damageModel != null && playerMP.playerNetServerHandler != null) {
                FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(damageModel, true), playerMP);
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
