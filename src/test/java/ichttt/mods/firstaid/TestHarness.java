package ichttt.mods.firstaid;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.BaseAttributeMap;
import net.minecraft.entity.ai.attributes.ServersideAttributeMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.potion.PotionEffect;
import net.minecraft.profiler.Profiler;
import net.minecraft.stats.StatBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.CombatTracker;
import net.minecraft.util.DamageSource;
import net.minecraft.util.FoodStats;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.IExtendedEntityProperties;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.oredict.OreDictionary;

import org.apache.logging.log4j.LogManager;

import com.google.common.collect.Multimap;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.FMLInjectionData;
import cpw.mods.fml.relauncher.FMLRelaunchLog;
import cpw.mods.fml.relauncher.Side;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.apiimpl.RegistryManager;
import ichttt.mods.firstaid.common.damagesystem.PartHealer;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.DefaultItemHealing;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.items.ItemMorphine;
import sun.misc.Unsafe;

public final class TestHarness {

    private static final Unsafe UNSAFE = initUnsafe();
    private static boolean bootstrapped = false;
    public static RecordingNetworkWrapper NETWORK;

    private TestHarness() {}

    private static Unsafe initUnsafe() {
        try {
            Field f = Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            return (Unsafe) f.get(null);
        } catch (Exception e) {
            throw new RuntimeException("Unable to access sun.misc.Unsafe for headless MC test harness", e);
        }
    }

    @SuppressWarnings("unchecked")
    public static <T> T allocate(Class<T> clazz) {
        try {
            return (T) UNSAFE.allocateInstance(clazz);
        } catch (InstantiationException e) {
            throw new RuntimeException("Failed to allocate " + clazz.getName(), e);
        }
    }

    public static void setField(Class<?> owner, Object target, String fieldName, Object value) {
        try {
            Field f = owner.getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to set field " + owner.getName() + "." + fieldName, e);
        }
    }

    public static Object getField(Class<?> owner, Object target, String fieldName) {
        try {
            Field f = owner.getDeclaredField(fieldName);
            f.setAccessible(true);
            return f.get(target);
        } catch (Exception e) {
            throw new RuntimeException("Failed to get field " + owner.getName() + "." + fieldName, e);
        }
    }

    public static synchronized void bootstrap() {
        if (bootstrapped) {
            return;
        }
        installHeadlessLoader();
        Bootstrap.func_151354_b();
        OreDictionary.getOreNames();

        if (FirstAidItems.BANDAGE == null) {
            RegistryManager.setupRegistries();
            FirstAidItems.BANDAGE = new DefaultItemHealing(
                "bandage",
                stack -> new PartHealer(
                    FirstAidConfig.internalHealing.bandage.secondsPerHeal * 20,
                    FirstAidConfig.internalHealing.bandage.totalHeals,
                    stack),
                stack -> Integer.valueOf(FirstAidConfig.internalHealing.bandage.applyTime));
            FirstAidItems.PLASTER = new DefaultItemHealing(
                "plaster",
                stack -> new PartHealer(
                    FirstAidConfig.internalHealing.plaster.secondsPerHeal * 20,
                    FirstAidConfig.internalHealing.plaster.totalHeals,
                    stack),
                stack -> Integer.valueOf(FirstAidConfig.internalHealing.plaster.applyTime));
            FirstAidItems.MORPHINE = new ItemMorphine();
            registerItemHeadless(4100, "firstaid:bandage", FirstAidItems.BANDAGE);
            registerItemHeadless(4101, "firstaid:plaster", FirstAidItems.PLASTER);
            registerItemHeadless(4102, "firstaid:morphine", FirstAidItems.MORPHINE);
            FirstAidItems.registerRecipes();
        }

        NETWORK = allocate(RecordingNetworkWrapper.class);
        NETWORK.init();
        FirstAid.NETWORKING = NETWORK;

        bootstrapped = true;
    }

    private static void installHeadlessLoader() {
        File cwd = new File(".").getAbsoluteFile();
        if (getField(FMLInjectionData.class, null, "minecraftHome") == null) {
            setField(FMLInjectionData.class, null, "minecraftHome", cwd);
        }
        setField(FMLRelaunchLog.class, null, "configured", Boolean.TRUE);
        setField(FMLRelaunchLog.class, FMLRelaunchLog.log, "myLog", LogManager.getLogger("FML"));

        if (getField(Loader.class, null, "instance") == null) {
            Loader headlessLoader = allocate(Loader.class);
            setField(Loader.class, headlessLoader, "mods", Collections.<ModContainer>emptyList());
            setField(Loader.class, headlessLoader, "namedMods", Collections.<String, ModContainer>emptyMap());
            setField(Loader.class, headlessLoader, "modController", null);
            setField(Loader.class, null, "instance", headlessLoader);
        }
    }

    private static void registerItemHeadless(int id, String name, Item item) {
        if (Item.itemRegistry.getObject(name) == null) {
            Item.itemRegistry.addObject(id, name, item);
        }
    }

    @SuppressWarnings("unchecked")
    public static void resetState() {
        bootstrap();

        // Reset config defaults
        FirstAidConfig.configuration = null;
        FirstAidConfig.enableSoundSystem = true;
        FirstAidConfig.enableLowHealthHeartbeat = false;
        FirstAidConfig.scaleMaxHealth = false;
        FirstAidConfig.capMaxHealth = true;
        FirstAidConfig.watchSetHealth = true;
        FirstAidConfig.hardMode = false;
        FirstAidConfig.vanillaHealthCalculation = FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_ALL;
        FirstAidConfig.useFriendlyRandomDistribution = false;
        FirstAidConfig.debug = false;
        FirstAidConfig.morphinePotionId = -1;

        FirstAidConfig.internalHealing.bandage.totalHeals = 4;
        FirstAidConfig.internalHealing.bandage.secondsPerHeal = 18;
        FirstAidConfig.internalHealing.bandage.applyTime = 2500;
        FirstAidConfig.internalHealing.plaster.totalHeals = 2;
        FirstAidConfig.internalHealing.plaster.secondsPerHeal = 22;
        FirstAidConfig.internalHealing.plaster.applyTime = 3000;

        FirstAidConfig.locationalArmor.headArmorMultiplier = 6.0D;
        FirstAidConfig.locationalArmor.headArmorOffset = 1.0D;
        FirstAidConfig.locationalArmor.chestArmorMultiplier = 2.5D;
        FirstAidConfig.locationalArmor.chestArmorOffset = 0.0D;
        FirstAidConfig.locationalArmor.legsArmorMultiplier = 3.0D;
        FirstAidConfig.locationalArmor.legsArmorOffset = 0.0D;
        FirstAidConfig.locationalArmor.feetArmorMultiplier = 6.0D;
        FirstAidConfig.locationalArmor.feetArmorOffset = 0.0D;

        FirstAidConfig.enchantmentHandling.armorEnchantmentMode = FirstAidConfig.ArmorEnchantmentMode.LOCAL_ENCHANTMENTS;
        FirstAidConfig.enchantmentHandling.enchantmentMultiplier = 4;
        FirstAidConfig.enchantmentHandling.overrideEntries.resourceLocation = new String[] {
            "minecraft:feather_falling" };
        FirstAidConfig.enchantmentHandling.overrideEntries.multiplierOverride = new int[] { 1 };

        FirstAidConfig.damageSystem.maxHealthHead = 4;
        FirstAidConfig.damageSystem.maxHealthLeftArm = 4;
        FirstAidConfig.damageSystem.maxHealthLeftLeg = 4;
        FirstAidConfig.damageSystem.maxHealthLeftFoot = 4;
        FirstAidConfig.damageSystem.maxHealthBody = 6;
        FirstAidConfig.damageSystem.maxHealthRightArm = 4;
        FirstAidConfig.damageSystem.maxHealthRightLeg = 4;
        FirstAidConfig.damageSystem.maxHealthRightFoot = 4;
        FirstAidConfig.damageSystem.causeDeathHead = true;
        FirstAidConfig.damageSystem.causeDeathBody = true;

        FirstAidConfig.externalHealing.allowNaturalRegeneration = false;
        FirstAidConfig.externalHealing.allowOtherHealingItems = true;
        FirstAidConfig.externalHealing.sleepHealPercentage = 0.07D;
        FirstAidConfig.externalHealing.otherRegenMultiplier = 0.75D;
        FirstAidConfig.externalHealing.naturalRegenMultiplier = 0.5D;
        FirstAidConfig.externalHealing.resistanceReductionPercentPerLevel = 20;

        FirstAidConfig.debuffs.enableDebuffs = true;
        FirstAidConfig.debuffs.head.blindness = true;
        FirstAidConfig.debuffs.head.blindnessConditions.damageTaken = new float[] { 2F, 1F };
        FirstAidConfig.debuffs.head.blindnessConditions.debuffLength = new int[] { 8 * 20, 4 * 20 };
        FirstAidConfig.debuffs.head.nausea = true;
        FirstAidConfig.debuffs.head.nauseaConditions.damageTaken = new float[] { 3F, 2F };
        FirstAidConfig.debuffs.head.nauseaConditions.debuffLength = new int[] { 16 * 20, 12 * 20 };
        FirstAidConfig.debuffs.body.nausea = true;
        FirstAidConfig.debuffs.body.nauseaConditions.damageTaken = new float[] { 4F, 2F };
        FirstAidConfig.debuffs.body.nauseaConditions.debuffLength = new int[] { 16 * 20, 8 * 20 };
        FirstAidConfig.debuffs.body.weakness = true;
        FirstAidConfig.debuffs.body.weaknessConditions.healthPercentageLeft = new float[] { 0.25F, 0.50F };
        FirstAidConfig.debuffs.body.weaknessConditions.debuffStrength = new int[] { 2, 1 };
        FirstAidConfig.debuffs.arms.miningFatigue = true;
        FirstAidConfig.debuffs.arms.miningFatigueConditions.healthPercentageLeft = new float[] { 0.25F, 0.50F, 0.75F };
        FirstAidConfig.debuffs.arms.miningFatigueConditions.debuffStrength = new int[] { 3, 2, 1 };
        FirstAidConfig.debuffs.legsAndFeet.slowness = true;
        FirstAidConfig.debuffs.legsAndFeet.slownessConditions.healthPercentageLeft = new float[] { 0.35F, 0.6F, 0.8F };
        FirstAidConfig.debuffs.legsAndFeet.slownessConditions.debuffStrength = new int[] { 3, 2, 1 };

        FirstAidConfig.overlay.vanillaHealthBarMode = FirstAidConfig.Overlay.VanillaHealthbarMode.HIDE;
        FirstAidConfig.overlay.overlayMode = FirstAidConfig.Overlay.OverlayMode.PLAYER_MODEL;
        FirstAidConfig.overlay.pos = FirstAidConfig.Overlay.Position.TOP_LEFT;
        FirstAidConfig.overlay.displayMode.visibleDurationTicks = -1;
        FirstAidConfig.overlay.displayMode.flash = true;
        FirstAidConfig.overlay.alpha = 50;
        FirstAidConfig.overlay.xOffset = 0;
        FirstAidConfig.overlay.yOffset = 1;
        FirstAidConfig.overlay.armorTooltipMode = FirstAidConfig.Overlay.TooltipMode.REPLACE;
        FirstAidConfig.overlay.enableEasterEggs = true;

        FirstAid.initServerConfig();

        // Reset registry
        FirstAidRegistryImpl reg = FirstAidRegistryImpl.INSTANCE;
        ((Map<?, ?>) getField(FirstAidRegistryImpl.class, reg, "distributionMap")).clear();
        ((List<?>) getField(FirstAidRegistryImpl.class, reg, "dynamicDistributions")).clear();
        ((Map<?, ?>) getField(FirstAidRegistryImpl.class, reg, "healerMap")).clear();
        ((Multimap<?, ?>) getField(FirstAidRegistryImpl.class, reg, "rawDebuffMap")).clear();
        setField(FirstAidRegistryImpl.class, reg, "bakedDebuffMap", null);
        setField(FirstAidRegistryImpl.class, reg, "registrationAllowed", Boolean.TRUE);
        RegistryManager.debuffConfigErrors.clear();

        RegistryManager.setupRegistries();
        RegistryManager.registerDefaults();

        PlayerDataManager.tutorialDone.clear();
        EventHandler.INSTANCE.clearPendingDeathRespawns();
        EventHandler.INSTANCE.clearServerTasks();
        FirstAid.NETWORKING = NETWORK;
        NETWORK.clear();
    }

    public static TestWorld createWorld(boolean isRemote) {
        TestWorld world = allocate(TestWorld.class);
        world.isRemote = isRemote;
        world.rand = new Random(12345L);
        setField(World.class, world, "worldInfo", new WorldInfo(new NBTTagCompound()));
        setField(World.class, world, "theProfiler", new Profiler());
        setField(World.class, world, "worldAccesses", new ArrayList<Object>());
        return world;
    }

    public static TestPlayerMP createServerPlayer(World world, String name) {
        TestPlayerMP player = allocate(TestPlayerMP.class);
        initCommonPlayerFields(player, world, name);
        NetHandlerPlayServer handler = allocate(NetHandlerPlayServer.class);
        handler.playerEntity = player;
        player.playerNetServerHandler = handler;
        player.chatMessages = new ArrayList<IChatComponent>();
        player.statsAdded = new HashMap<StatBase, Integer>();
        return player;
    }

    public static TestClientPlayer createClientPlayer(World world, String name) {
        TestClientPlayer player = allocate(TestClientPlayer.class);
        initCommonPlayerFields(player, world, name);
        player.chatMessages = new ArrayList<IChatComponent>();
        return player;
    }

    public static FakePlayer createFakePlayer(World world, String name) {
        FakePlayer fake = allocate(FakePlayer.class);
        initCommonPlayerFields(fake, world, name);
        return fake;
    }

    private static void initCommonPlayerFields(EntityPlayer player, World world, String name) {
        player.worldObj = world;
        setField(Entity.class, player, "rand", new Random(54321L));
        setField(
            Entity.class,
            player,
            "boundingBox",
            AxisAlignedBB.getBoundingBox(-0.3D, 0.0D, -0.3D, 0.3D, 1.8D, 0.3D));
        setField(Entity.class, player, "extendedProperties", new HashMap<String, IExtendedEntityProperties>());

        DataWatcher dw = new DataWatcher(player);
        dw.addObject(0, Byte.valueOf((byte) 0));
        dw.addObject(1, Short.valueOf((short) 300));
        dw.addObject(6, Float.valueOf(20.0F));
        dw.addObject(7, Integer.valueOf(0));
        dw.addObject(8, Byte.valueOf((byte) 0));
        dw.addObject(9, Byte.valueOf((byte) 0));
        dw.addObject(10, "");
        dw.addObject(11, Byte.valueOf((byte) 0));
        dw.addObject(16, Byte.valueOf((byte) 0));
        dw.addObject(17, Float.valueOf(0.0F));
        dw.addObject(18, Integer.valueOf(0));
        setField(Entity.class, player, "dataWatcher", dw);

        BaseAttributeMap attrMap = new ServersideAttributeMap();
        attrMap.registerAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(20.0D);
        attrMap.registerAttribute(SharedMonsterAttributes.knockbackResistance)
            .setBaseValue(0.0D);
        attrMap.registerAttribute(SharedMonsterAttributes.movementSpeed)
            .setBaseValue(0.1D);
        setField(EntityLivingBase.class, player, "attributeMap", attrMap);
        setField(EntityLivingBase.class, player, "_combatTracker", new CombatTracker(player));
        setField(EntityLivingBase.class, player, "activePotionsMap", new HashMap<Integer, PotionEffect>());

        player.inventory = new InventoryPlayer(player);
        player.capabilities = new PlayerCapabilities();
        setField(EntityPlayer.class, player, "foodStats", new FoodStats());
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        setField(EntityPlayer.class, player, "field_146106_i", profile);
        player.setHealth(20.0F);
        player.setAbsorptionAmount(0.0F);
    }

    public static Entity createDummyProjectile(World world, double minY, double maxY) {
        DummyEntity entity = allocate(DummyEntity.class);
        entity.worldObj = world;
        setField(Entity.class, entity, "rand", new Random(1L));
        setField(
            Entity.class,
            entity,
            "boundingBox",
            AxisAlignedBB.getBoundingBox(-0.1D, minY, -0.1D, 0.1D, maxY, 0.1D));
        return entity;
    }

    public static LivingHurtEvent createHurtEvent(EntityLivingBase entity, DamageSource source, float amount) {
        return new LivingHurtEvent(entity, source, amount) {

            @Override
            public boolean isCancelable() {
                return true;
            }
        };
    }

    public static MessageContext createServerContext(EntityPlayerMP player) {
        MessageContext ctx = allocate(MessageContext.class);
        setField(MessageContext.class, ctx, "netHandler", player.playerNetServerHandler);
        setField(MessageContext.class, ctx, "side", Side.SERVER);
        return ctx;
    }

    public static class TestWorld extends World {

        private TestWorld() {
            super(null, null, (net.minecraft.world.WorldProvider) null, (net.minecraft.world.WorldSettings) null, null);
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return Blocks.air;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public Entity getEntityByID(int id) {
            return null;
        }
    }

    public static class TestPlayerMP extends EntityPlayerMP {

        public List<IChatComponent> chatMessages;
        public Map<StatBase, Integer> statsAdded;
        public int deathCalls;
        public DamageSource lastDeathSource;

        private TestPlayerMP() {
            super(null, null, null, null);
        }

        @Override
        public void addStat(StatBase stat, int amount) {
            if (statsAdded != null && stat != null) {
                Integer prev = statsAdded.get(stat);
                statsAdded.put(stat, Integer.valueOf((prev == null ? 0 : prev.intValue()) + amount));
            }
        }

        @Override
        public void onDeath(DamageSource source) {
            if (net.minecraftforge.common.ForgeHooks.onLivingDeath(this, source)) {
                return;
            }
            deathCalls++;
            lastDeathSource = source;
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            if (chatMessages != null) {
                chatMessages.add(component);
            }
        }

        @Override
        protected void onNewPotionEffect(PotionEffect effect) {}

        @Override
        protected void onChangedPotionEffect(PotionEffect effect, boolean reApply) {}

        @Override
        protected void onFinishedPotionEffect(PotionEffect effect) {}
    }

    public static class TestClientPlayer extends EntityPlayer {

        public List<IChatComponent> chatMessages;

        private TestClientPlayer() {
            super(null, null);
        }

        @Override
        public void addStat(StatBase stat, int amount) {}

        @Override
        public void addChatMessage(IChatComponent component) {
            if (chatMessages != null) {
                chatMessages.add(component);
            }
        }

        @Override
        public boolean canCommandSenderUseCommand(int permissionLevel, String commandName) {
            return false;
        }

        @Override
        public net.minecraft.util.ChunkCoordinates getPlayerCoordinates() {
            return new net.minecraft.util.ChunkCoordinates(0, 0, 0);
        }

        @Override
        protected void onNewPotionEffect(PotionEffect effect) {}

        @Override
        protected void onChangedPotionEffect(PotionEffect effect, boolean reApply) {}

        @Override
        protected void onFinishedPotionEffect(PotionEffect effect) {}
    }

    public static class DummyEntity extends Entity {

        private DummyEntity() {
            super(null);
        }

        @Override
        protected void entityInit() {}

        @Override
        protected void readEntityFromNBT(NBTTagCompound tagCompund) {}

        @Override
        protected void writeEntityToNBT(NBTTagCompound tagCompound) {}
    }

    public static class RecordingNetworkWrapper extends SimpleNetworkWrapper {

        private List<IMessage> sent;

        private RecordingNetworkWrapper() {
            super(FirstAid.MODID);
        }

        public void init() {
            this.sent = new ArrayList<IMessage>();
        }

        public void clear() {
            if (sent != null) {
                sent.clear();
            }
        }

        public List<IMessage> getSent() {
            return sent == null ? Collections.<IMessage>emptyList() : Collections.unmodifiableList(sent);
        }

        public <T extends IMessage> List<T> getSentOfType(Class<T> type) {
            List<T> result = new ArrayList<T>();
            if (sent != null) {
                for (IMessage msg : sent) {
                    if (type.isInstance(msg)) {
                        result.add(type.cast(msg));
                    }
                }
            }
            return result;
        }

        @Override
        public void sendTo(IMessage message, EntityPlayerMP player) {
            if (sent != null) {
                sent.add(message);
            }
        }

        @Override
        public void sendToServer(IMessage message) {
            if (sent != null) {
                sent.add(message);
            }
        }
    }
}
