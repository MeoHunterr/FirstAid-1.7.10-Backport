package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.ISpecialArmor;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.client.ClientEventHandler;
import ichttt.mods.firstaid.client.gui.FirstaidIngameGui;
import ichttt.mods.firstaid.common.DataWatcherWrapper;
import ichttt.mods.firstaid.common.DebugDamageCommand;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDamageModelProperties;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.network.MessageAddHealth;
import ichttt.mods.firstaid.common.network.MessageApplyAbsorption;
import ichttt.mods.firstaid.common.network.MessageApplyHealingItem;
import ichttt.mods.firstaid.common.network.MessageClientRequest;
import ichttt.mods.firstaid.common.network.MessageConfiguration;
import ichttt.mods.firstaid.common.network.MessagePlayHurtSound;
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;
import ichttt.mods.firstaid.common.network.MessageUpdatePart;
import ichttt.mods.firstaid.common.potion.FirstAidPotion;
import ichttt.mods.firstaid.common.potion.PotionPoisonPatched;
import ichttt.mods.firstaid.common.util.ArmorUtils;
import io.netty.buffer.Unpooled;

/**
 * End-to-end behavioral regression suite locking all Phase 9A-9D deep audit fixes.
 * Every assertion executes live mod logic (no source-text grepping).
 */
public class DeepAuditRegressionTest {

    private static final Pattern STRING_FORMAT_ARG = Pattern.compile("%[0-9.$]*[sdfoxeg]");
    private static final String[] LANG_FILES = new String[] { "en_US.lang", "de_DE.lang", "zh_CN.lang", "fr_FR.lang",
        "ru_RU.lang" };

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private World serverWorld;

    @Before
    public void setUp() {
        TestHarness.resetState();
        serverWorld = TestHarness.createWorld(false);
        if (FirstAid.MORPHINE == null) {
            int id = FirstAidPotion.allocateMorphinePotionId();
            if (id >= 0) {
                FirstAid.MORPHINE = new FirstAidPotion(id, false, 0xDDDDDD, "morphine");
            }
        }
        PotionPoisonPatched.install();
    }

    @Test
    public void testKillPlayerSingleOnDeathForDataWatcherAndDebugCommandNeverDoubleOnLivingHurt() {
        // 1. DataWatcherWrapper lethal setHealth -> exactly 1 onDeath(DamageSource.magic)
        TestHarness.TestPlayerMP dwPlayer = TestHarness.createServerPlayer(serverWorld, "DeepDW");
        DataWatcherWrapper.attachIfEnabled(dwPlayer);
        AbstractPlayerDamageModel dwModel = PlayerDataManager.getDamageModel(dwPlayer);
        assertNotNull(dwModel);
        for (AbstractDamageablePart part : dwModel) {
            part.currentHealth = 0.5F;
        }
        dwPlayer.setHealth(1.0F);
        assertEquals(0.0F, dwPlayer.getHealth(), 0.001F);
        assertEquals(1, dwPlayer.deathCalls);
        assertSame(DamageSource.magic, dwPlayer.lastDeathSource);

        // 2. DebugDamageCommand single & ALL -> exactly 1 onDeath(DamageSource.outOfWorld)
        DebugDamageCommand cmd = new DebugDamageCommand();
        TestHarness.TestPlayerMP cmdHead = TestHarness.createServerPlayer(serverWorld, "DeepCmdHead");
        cmd.processCommand(cmdHead, new String[] { "HEAD", "20", "false" });
        assertEquals(0.0F, cmdHead.getHealth(), 0.001F);
        assertEquals(1, cmdHead.deathCalls);
        assertSame(DamageSource.outOfWorld, cmdHead.lastDeathSource);

        TestHarness.TestPlayerMP cmdAll = TestHarness.createServerPlayer(serverWorld, "DeepCmdAll");
        cmd.processCommand(cmdAll, new String[] { "ALL", "20", "false" });
        assertEquals(0.0F, cmdAll.getHealth(), 0.001F);
        assertEquals(1, cmdAll.deathCalls);

        // 3. EventHandler.onLivingHurt lethal & /kill -> 0 direct onDeath calls (left to attackEntityFrom)
        TestHarness.TestPlayerMP hurtPlayer = TestHarness.createServerPlayer(serverWorld, "DeepHurt");
        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(hurtPlayer, DamageSource.anvil, 25.0F));
        assertEquals(0.0F, hurtPlayer.getHealth(), 0.001F);
        assertEquals(0, hurtPlayer.deathCalls);

        TestHarness.TestPlayerMP killPlayer = TestHarness.createServerPlayer(serverWorld, "DeepKillCmd");
        EventHandler.INSTANCE
            .onLivingHurt(TestHarness.createHurtEvent(killPlayer, DamageSource.outOfWorld, Float.MAX_VALUE));
        assertEquals(0.0F, killPlayer.getHealth(), 0.001F);
        assertEquals(0, killPlayer.deathCalls);
    }

    @Test
    public void testSpecialArmorUnblockableSwordBlockingAndLocalEnchantmentEpf() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "DeepArmor");

        // ISpecialArmor runs on unblockable damage, caps at 1.0D, divides AbsorbMax by 25.0D, guards NaN/Inf
        ItemStack fullSpecial = new ItemStack(new StubSpecialArmor(1.0D, Integer.MAX_VALUE));
        assertEquals(
            0.0F,
            ArmorUtils.applyArmor(player, fullSpecial, DamageSource.magic, 10.0D, EnumPlayerPart.ARMOR_SLOT_HELMET),
            0.001F);
        assertEquals(
            0.0F,
            ArmorUtils.applyArmor(player, fullSpecial, DamageSource.fall, 14.0D, EnumPlayerPart.ARMOR_SLOT_BOOTS),
            0.001F);

        ItemStack cappedSpecial = new ItemStack(new StubSpecialArmor(1.0D, 125)); // 125 / 25.0 = 5.0 max absorb
        assertEquals(
            5.0F,
            ArmorUtils.applyArmor(
                player,
                cappedSpecial,
                new DamageSource("mob"),
                10.0D,
                EnumPlayerPart.ARMOR_SLOT_CHESTPLATE),
            0.001F);

        ItemStack nanSpecial = new ItemStack(new StubSpecialArmor(Double.NaN, Integer.MAX_VALUE));
        float afterNan = ArmorUtils
            .applyArmor(player, nanSpecial, new DamageSource("mob"), 8.0D, EnumPlayerPart.ARMOR_SLOT_CHESTPLATE);
        assertFalse(Float.isNaN(afterNan));
        assertEquals(8.0F, afterNan, 0.001F);

        // Vanilla 1.7.10 sword blocking: (1 + dmg) * 0.5 on blockable, ignored on unblockable
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        player.setItemInUse(new ItemStack(Items.iron_sword), 72000);
        assertTrue(player.isBlocking());

        float hpBefore = model.getCurrentHealth();
        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(player, new DamageSource("mob"), 7.0F));
        assertEquals(hpBefore - 4.0F, model.getCurrentHealth(), 0.001F);

        float hpBeforeFall = model.getCurrentHealth();
        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(player, DamageSource.fall, 5.0F));
        assertEquals(hpBeforeFall - 5.0F, model.getCurrentHealth(), 0.001F);

        // LOCAL_ENCHANTMENTS applies 1.7.10 [0.5, 1.0] EPF randomization
        FirstAidConfig.enchantmentHandling.armorEnchantmentMode = FirstAidConfig.ArmorEnchantmentMode.LOCAL_ENCHANTMENTS;
        FirstAidConfig.enchantmentHandling.enchantmentMultiplier = 4;
        FirstAid.initServerConfig();
        ItemStack protHelm = new ItemStack(Items.diamond_helmet);
        protHelm.addEnchantment(Enchantment.protection, 4); // raw 5 * 4 = 20 -> k in [10, 20] -> [2.0, 6.0]
        Set<Integer> observed = new HashSet<Integer>();
        for (int i = 0; i < 40; i++) {
            float dmg = ArmorUtils.applyEnchantmentModifiers(player, protHelm, DamageSource.generic, 10.0F);
            assertTrue(dmg >= 2.0F - 0.001F && dmg <= 6.0F + 0.001F);
            observed.add(Integer.valueOf(Math.round(dmg * 100F)));
        }
        assertTrue("LOCAL_ENCHANTMENTS EPF must vary over [0.5, 1.0]", observed.size() > 1);
    }

    @Test
    public void testServerMainThreadPacketQueueAntiExploitAndRefreshRateLimit() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "DeepNetPlayer");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, new ItemStack(FirstAidItems.BANDAGE, 16));
        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(200L);
        MessageContext ctx = TestHarness.createServerContext(player);

        // Enqueue healing packet on Netty thread -> deferred until ServerTickEvent(START)
        new MessageApplyHealingItem.Handler().onMessage(new MessageApplyHealingItem(EnumPlayerPart.HEAD), ctx);
        assertNull(model.HEAD.activeHealer);
        assertEquals(16, player.inventory.getStackInSlot(0).stackSize);

        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        AbstractPartHealer headHealer = model.HEAD.activeHealer;
        assertNotNull(headHealer);
        assertEquals(15, player.inventory.getStackInSlot(0).stackSize);

        // Cooldown prevents instant healing remaining parts on same tick
        new MessageApplyHealingItem.Handler().onMessage(new MessageApplyHealingItem(EnumPlayerPart.BODY), ctx);
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        assertNull(model.BODY.activeHealer);
        assertEquals(15, player.inventory.getStackInSlot(0).stackSize);

        // After cooldown (45 ticks for Bandage 2500ms), BODY succeeds, but HEAD activeHealer overwrite stays blocked
        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(245L);
        new MessageApplyHealingItem.Handler().onMessage(new MessageApplyHealingItem(EnumPlayerPart.HEAD), ctx);
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        assertSame(headHealer, model.HEAD.activeHealer);
        assertEquals(15, player.inventory.getStackInSlot(0).stackSize);

        new MessageApplyHealingItem.Handler().onMessage(new MessageApplyHealingItem(EnumPlayerPart.BODY), ctx);
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        assertNotNull(model.BODY.activeHealer);
        assertEquals(14, player.inventory.getStackInSlot(0).stackSize);

        // Dead player rejected
        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(400L);
        player.setHealth(0F);
        new MessageApplyHealingItem.Handler().onMessage(new MessageApplyHealingItem(EnumPlayerPart.LEFT_ARM), ctx);
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        assertNull(model.LEFT_ARM.activeHealer);
        assertEquals(14, player.inventory.getStackInSlot(0).stackSize);
        player.setHealth(20F);

        // REQUEST_REFRESH rate-limited to 20 ticks
        TestHarness.NETWORK.clear();
        MessageClientRequest.Handler reqHandler = new MessageClientRequest.Handler();
        reqHandler.onMessage(new MessageClientRequest(MessageClientRequest.Type.REQUEST_REFRESH), ctx);
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        assertEquals(
            1,
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .size());

        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(410L);
        reqHandler.onMessage(new MessageClientRequest(MessageClientRequest.Type.REQUEST_REFRESH), ctx);
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        assertEquals(
            1,
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .size());

        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(420L);
        reqHandler.onMessage(new MessageClientRequest(MessageClientRequest.Type.REQUEST_REFRESH), ctx);
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        assertEquals(
            2,
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .size());

        // Server stop drains/clears pending queue
        reqHandler.onMessage(new MessageClientRequest(MessageClientRequest.Type.TUTORIAL_COMPLETE), ctx);
        assertEquals(1, EventHandler.INSTANCE.getPendingServerTaskCount());
        new FirstAid().serverStopped(new FMLServerStoppedEvent());
        assertEquals(0, EventHandler.INSTANCE.getPendingServerTaskCount());
    }

    @Test
    public void testZeroByteBuffersAcrossAllEightPacketsNeverThrowIndexOutOfBounds() {
        CommonProxy prevProxy = FirstAid.proxy;
        final List<String> invocations = new ArrayList<String>();
        FirstAid.proxy = new CommonProxy() {

            @Override
            public void handleSyncDamageModel(NBTTagCompound tag, boolean scale) {
                invocations.add("sync");
            }

            @Override
            public void handleReceiveConfiguration(MessageConfiguration msg) {
                invocations.add("cfg");
            }

            @Override
            public void handleUpdatePart(EnumPlayerPart part, int maxHealth, float absorption, float currentHealth) {
                invocations.add("part");
            }

            @Override
            public void handleAddHealth(float[] table) {
                invocations.add("add");
            }

            @Override
            public void handleApplyAbsorption(float amount) {
                invocations.add("abs");
            }

            @Override
            public void handlePlayHurtSound(String soundName, int duration) {
                invocations.add("sound");
            }
        };
        try {
            MessageContext ctx = TestHarness
                .createServerContext(TestHarness.createServerPlayer(serverWorld, "ZeroBuf"));

            MessageApplyHealingItem m1 = new MessageApplyHealingItem();
            m1.fromBytes(Unpooled.buffer(0));
            new MessageApplyHealingItem.Handler().onMessage(m1, ctx);

            MessageClientRequest m2 = new MessageClientRequest();
            m2.fromBytes(Unpooled.buffer(0));
            new MessageClientRequest.Handler().onMessage(m2, ctx);

            MessageAddHealth m3 = new MessageAddHealth();
            m3.fromBytes(Unpooled.buffer(0));
            new MessageAddHealth.Handler().onMessage(m3, ctx);

            MessageApplyAbsorption m4 = new MessageApplyAbsorption();
            m4.fromBytes(Unpooled.buffer(0));
            new MessageApplyAbsorption.Handler().onMessage(m4, ctx);

            MessageUpdatePart m5 = new MessageUpdatePart();
            m5.fromBytes(Unpooled.buffer(0));
            new MessageUpdatePart.Handler().onMessage(m5, ctx);

            MessagePlayHurtSound m6 = new MessagePlayHurtSound();
            m6.fromBytes(Unpooled.buffer(0));
            new MessagePlayHurtSound.Handler().onMessage(m6, ctx);

            MessageSyncDamageModel m7 = new MessageSyncDamageModel();
            m7.fromBytes(Unpooled.buffer(0));
            new MessageSyncDamageModel.Handler().onMessage(m7, ctx);

            MessageConfiguration m8 = new MessageConfiguration();
            m8.fromBytes(Unpooled.buffer(0));
            assertFalse(m8.isValid());
            new MessageConfiguration.Handler().onMessage(m8, ctx);

            assertEquals(0, EventHandler.INSTANCE.getPendingServerTaskCount());
            assertTrue("0-byte packets must never reach client proxy: " + invocations, invocations.isEmpty());
        } finally {
            FirstAid.proxy = prevProxy;
        }
    }

    @Test
    public void testTutorialLogoutCleanupFakePlayerIsolationAndRunScaleLogicGuards() {
        // 1. tutorialDone removed on logout
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "LogoutUser");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        model.hasTutorial = true;
        EventHandler.INSTANCE.onPlayerLoggedIn(new PlayerLoggedInEvent(player));
        assertTrue(PlayerDataManager.tutorialDone.contains("LogoutUser"));
        EventHandler.INSTANCE.onPlayerLoggedOut(new PlayerLoggedOutEvent(player));
        assertFalse(PlayerDataManager.tutorialDone.contains("LogoutUser"));

        // 2. FakePlayer safely ignored across lifecycle, damage, heal, tick, and poison
        FakePlayer fake = TestHarness.createFakePlayer(serverWorld, "[FakeBot]");
        EventHandler.INSTANCE.onEntityConstructing(new EntityEvent.EntityConstructing(fake));
        assertNull("FakePlayer must not register EEP", PlayerDamageModelProperties.get(fake));
        assertNull("FakePlayer must not get DataWatcherWrapper", DataWatcherWrapper.getWrapper(fake));
        assertNull("FakePlayer must return null damage model", PlayerDataManager.getDamageModel(fake));

        net.minecraftforge.event.entity.living.LivingHurtEvent fakeHurt = TestHarness
            .createHurtEvent(fake, DamageSource.generic, 4.0F);
        EventHandler.INSTANCE.onLivingHurt(fakeHurt);
        assertFalse("FakePlayer LivingHurtEvent must not be canceled by FirstAid", fakeHurt.isCanceled());

        LivingHealEvent fakeHeal = new LivingHealEvent(fake, 4.0F) {

            @Override
            public boolean isCancelable() {
                return true;
            }
        };
        EventHandler.INSTANCE.onLivingHeal(fakeHeal);
        assertFalse("FakePlayer LivingHealEvent must not be canceled by FirstAid", fakeHeal.isCanceled());

        EventHandler.INSTANCE.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, fake));
        Potion.potionTypes[Potion.poison.id].performEffect(fake, 0);

        // 3. runScaleLogic NaN/<=0 guard + server resync
        FirstAidConfig.scaleMaxHealth = true;
        FirstAidConfig.capMaxHealth = false;
        FirstAid.initServerConfig();
        PlayerDamageModel pModel = (PlayerDamageModel) model;
        player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(Double.NaN);
        pModel.runScaleLogic(player);
        assertEquals(34, pModel.getCurrentMaxHealth());
        assertEquals(Integer.valueOf(-1), TestHarness.getField(PlayerDamageModel.class, pModel, "resyncTimer"));

        player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(30.0D);
        TestHarness.NETWORK.clear();
        pModel.runScaleLogic(player);
        assertEquals(50, pModel.getCurrentMaxHealth());
        assertEquals(Integer.valueOf(3), TestHarness.getField(PlayerDamageModel.class, pModel, "resyncTimer"));
        for (int i = 0; i < 3; i++) {
            pModel.tick(serverWorld, player);
        }
        assertFalse(
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .isEmpty());
    }

    @Test
    public void testAllFiveLangFilesPassStringFormatWithoutIllegalFormatException() throws IOException {
        Path langRoot = Paths.get("src/main/resources/assets/firstaid/lang");
        for (String fileName : LANG_FILES) {
            Path path = langRoot.resolve(fileName);
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            int checkedEntries = 0;
            for (int lineIdx = 0; lineIdx < lines.size(); lineIdx++) {
                String line = lines.get(lineIdx)
                    .trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                assertTrue("Malformed line in " + fileName + ":" + (lineIdx + 1), eq > 0);
                String key = line.substring(0, eq)
                    .trim();
                String value = line.substring(eq + 1)
                    .trim();
                checkedEntries++;

                // Count real format arguments after removing escaped %%
                int argCount = 0;
                Matcher m = STRING_FORMAT_ARG.matcher(value.replace("%%", ""));
                while (m.find()) {
                    argCount++;
                }
                Object[] args = new Object[argCount];
                Arrays.fill(args, "1");
                String formatted = String.format(value, args);
                assertNotNull("String.format returned null for " + fileName + " key " + key, formatted);
                assertFalse("Empty formatted result for " + fileName + " key " + key, formatted.isEmpty());
            }
            assertTrue(
                "Expected at least 121 entries in " + fileName + ", got " + checkedEntries,
                checkedEntries >= 121);
        }
    }

    @Test
    public void testClientOverlayDecisionsFirstaidGuiResetAndConfigMetadata() throws IOException {
        // 1. Vanilla health bar cancellation rules (9C §1 HIGH)
        assertTrue(
            ClientEventHandler.shouldCancelVanillaHealth(
                FirstAidConfig.Overlay.VanillaHealthbarMode.HIDE,
                FirstAidConfig.VanillaHealthCalculationMode.MIN_CRITICAL));
        assertFalse(
            ClientEventHandler.shouldCancelVanillaHealth(
                FirstAidConfig.Overlay.VanillaHealthbarMode.NORMAL,
                FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_ALL));
        assertTrue(
            ClientEventHandler.shouldCancelVanillaHealth(
                FirstAidConfig.Overlay.VanillaHealthbarMode.HIGHLIGHT_CRITICAL_PATH,
                FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_ALL));
        assertFalse(
            ClientEventHandler.shouldCancelVanillaHealth(
                FirstAidConfig.Overlay.VanillaHealthbarMode.HIGHLIGHT_CRITICAL_PATH,
                FirstAidConfig.VanillaHealthCalculationMode.MIN_CRITICAL));
        assertFalse(
            ClientEventHandler.shouldCancelVanillaHealth(
                FirstAidConfig.Overlay.VanillaHealthbarMode.HIGHLIGHT_CRITICAL_PATH,
                FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_CRITICAL));
        assertFalse(
            ClientEventHandler.shouldCancelVanillaHealth(
                FirstAidConfig.Overlay.VanillaHealthbarMode.HIGHLIGHT_CRITICAL_PATH,
                FirstAidConfig.VanillaHealthCalculationMode.CRITICAL_50_PERCENT_OTHER_50_PERCENT));

        // 2. BOTTOM_LEFT overlay renders strictly ONCE per frame (TEXT only, not ALL) (9C §1 MEDIUM)
        assertTrue(
            ClientEventHandler.shouldRenderOverlayPass(
                RenderGameOverlayEvent.ElementType.TEXT,
                FirstAidConfig.Overlay.OverlayMode.PLAYER_MODEL,
                FirstAidConfig.Overlay.Position.BOTTOM_LEFT));
        assertFalse(
            ClientEventHandler.shouldRenderOverlayPass(
                RenderGameOverlayEvent.ElementType.ALL,
                FirstAidConfig.Overlay.OverlayMode.PLAYER_MODEL,
                FirstAidConfig.Overlay.Position.BOTTOM_LEFT));
        assertTrue(
            ClientEventHandler.shouldRenderOverlayPass(
                RenderGameOverlayEvent.ElementType.ALL,
                FirstAidConfig.Overlay.OverlayMode.PLAYER_MODEL,
                FirstAidConfig.Overlay.Position.TOP_LEFT));
        assertFalse(
            ClientEventHandler.shouldRenderOverlayPass(
                RenderGameOverlayEvent.ElementType.TEXT,
                FirstAidConfig.Overlay.OverlayMode.PLAYER_MODEL,
                FirstAidConfig.Overlay.Position.TOP_LEFT));

        // 3. FirstaidIngameGui.resetState resets internal flash/health counters (9C §4 MEDIUM)
        TestHarness.setField(FirstaidIngameGui.class, FirstaidIngameGui.INSTANCE, "playerHealth", Integer.valueOf(12));
        TestHarness
            .setField(FirstaidIngameGui.class, FirstaidIngameGui.INSTANCE, "lastPlayerHealth", Integer.valueOf(18));
        TestHarness
            .setField(FirstaidIngameGui.class, FirstaidIngameGui.INSTANCE, "lastSystemTime", Long.valueOf(99999L));
        TestHarness
            .setField(FirstaidIngameGui.class, FirstaidIngameGui.INSTANCE, "healthUpdateCounter", Long.valueOf(42L));
        FirstaidIngameGui.INSTANCE.resetState();
        assertEquals(
            Integer.valueOf(0),
            TestHarness.getField(FirstaidIngameGui.class, FirstaidIngameGui.INSTANCE, "playerHealth"));
        assertEquals(
            Integer.valueOf(0),
            TestHarness.getField(FirstaidIngameGui.class, FirstaidIngameGui.INSTANCE, "lastPlayerHealth"));
        assertEquals(
            Long.valueOf(0L),
            TestHarness.getField(FirstaidIngameGui.class, FirstaidIngameGui.INSTANCE, "lastSystemTime"));
        assertEquals(
            Long.valueOf(0L),
            TestHarness.getField(FirstaidIngameGui.class, FirstaidIngameGui.INSTANCE, "healthUpdateCounter"));

        // 4. FirstAidConfig: morphinePotionId requiresMcRestart AND all config properties have firstaid.config.* keys
        File cfgFile = tempFolder.newFile("deep_audit_config.cfg");
        FirstAidConfig.synchronizeConfiguration(cfgFile);
        Property morphineIdProp = FirstAidConfig.configuration.getCategory(FirstAidConfig.CATEGORY_GENERAL)
            .get("morphinePotionId");
        assertNotNull(morphineIdProp);
        assertTrue("morphinePotionId must set requiresMcRestart(true)", morphineIdProp.requiresMcRestart());
        assertEquals("firstaid.config.morphinepotionid", morphineIdProp.getLanguageKey());

        List<String> missingLangKeys = new ArrayList<String>();
        for (String catName : FirstAidConfig.configuration.getCategoryNames()) {
            ConfigCategory cat = FirstAidConfig.configuration.getCategory(catName);
            if (!FirstAidConfig.CATEGORY_GENERAL.equals(catName)) {
                String catKey = cat.getLanguagekey();
                if (catKey == null || !catKey.startsWith("firstaid.config.")) {
                    missingLangKeys.add("category:" + catName);
                }
            }
            for (Map.Entry<String, Property> entry : cat.entrySet()) {
                String lk = entry.getValue()
                    .getLanguageKey();
                if (lk == null || !lk.startsWith("firstaid.config.")) {
                    missingLangKeys.add(catName + "." + entry.getKey());
                }
            }
        }
        assertTrue(
            "Every config category & property must define a firstaid.config.* langKey: " + missingLangKeys,
            missingLangKeys.isEmpty());
    }

    private static class StubSpecialArmor extends Item implements ISpecialArmor {

        private final double ratio;
        private final int absorbMax;

        private StubSpecialArmor(double ratio, int absorbMax) {
            this.ratio = ratio;
            this.absorbMax = absorbMax;
        }

        @Override
        public ArmorProperties getProperties(EntityLivingBase player, ItemStack armor, DamageSource source,
            double damage, int slot) {
            return new ArmorProperties(0, ratio, absorbMax);
        }

        @Override
        public int getArmorDisplay(EntityPlayer player, ItemStack armor, int slot) {
            return 0;
        }

        @Override
        public void damageArmor(EntityLivingBase entity, ItemStack stack, DamageSource source, int damage, int slot) {}
    }
}
