package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.junit.Before;
import org.junit.Test;

import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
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
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * Behavioral regression tests for Phase 9E-2 (Network Thread-Safety, Anti-Exploit & Packet Hardening).
 */
public class Phase9E2NetworkAndSecurityTest {

    private World serverWorld;

    @Before
    public void setUp() {
        TestHarness.resetState();
        serverWorld = TestHarness.createWorld(false);
    }

    private static void tickServerStart() {
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
    }

    // 1. Server-side IMessageHandler dispatches onto Main Server Tick Thread with bounded queue & stop cleanup
    @Test
    public void test01_serverPacketHandlersQueueToMainTickThreadAndRespectLimits() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "MainThreadPlayer");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        model.HEAD.damage(2.0F, player, false);

        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, new ItemStack(FirstAidItems.BANDAGE, 4));
        MessageContext ctx = TestHarness.createServerContext(player);

        // Enqueue healing packet on simulated Netty thread -> MUST NOT mutate inventory/model immediately
        new MessageApplyHealingItem.Handler().onMessage(new MessageApplyHealingItem(EnumPlayerPart.HEAD), ctx);
        assertNull("Handler must not mutate activeHealer directly on Netty thread", model.HEAD.activeHealer);
        assertEquals(4, player.inventory.getStackInSlot(0).stackSize);
        assertEquals(1, EventHandler.INSTANCE.getPendingServerTaskCount());

        // Phase.END must NOT drain the queue
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        assertNull("Phase.END must not drain server network queue", model.HEAD.activeHealer);
        assertEquals(1, EventHandler.INSTANCE.getPendingServerTaskCount());

        // Phase.START drains and applies cleanly on Main Server Thread
        tickServerStart();
        assertNotNull("Phase.START must execute queued healing packet", model.HEAD.activeHealer);
        assertEquals(3, player.inventory.getStackInSlot(0).stackSize);
        assertEquals(0, EventHandler.INSTANCE.getPendingServerTaskCount());

        // Enqueued packet skipped if player dies or disconnects before ServerTickEvent(START)
        TestHarness.TestPlayerMP deadBeforeTick = TestHarness.createServerPlayer(serverWorld, "DeadBeforeTick");
        AbstractPlayerDamageModel deadModel = PlayerDataManager.getDamageModel(deadBeforeTick);
        assertNotNull(deadModel);
        deadBeforeTick.inventory.currentItem = 0;
        deadBeforeTick.inventory.setInventorySlotContents(0, new ItemStack(FirstAidItems.BANDAGE, 2));
        MessageContext deadCtx = TestHarness.createServerContext(deadBeforeTick);
        new MessageApplyHealingItem.Handler().onMessage(new MessageApplyHealingItem(EnumPlayerPart.HEAD), deadCtx);
        new MessageClientRequest.Handler()
            .onMessage(new MessageClientRequest(MessageClientRequest.Type.TUTORIAL_COMPLETE), deadCtx);
        deadBeforeTick.setHealth(0F);
        tickServerStart();
        assertNull("Queued heal must be skipped when player dies before tick", deadModel.HEAD.activeHealer);
        assertEquals(2, deadBeforeTick.inventory.getStackInSlot(0).stackSize);
        assertFalse("Queued tutorial complete must be skipped when player dies before tick", deadModel.hasTutorial);

        TestHarness.TestPlayerMP discPlayer = TestHarness.createServerPlayer(serverWorld, "DiscBeforeTick");
        AbstractPlayerDamageModel discModel = PlayerDataManager.getDamageModel(discPlayer);
        assertNotNull(discModel);
        MessageContext discCtx = TestHarness.createServerContext(discPlayer);
        new MessageClientRequest.Handler()
            .onMessage(new MessageClientRequest(MessageClientRequest.Type.REQUEST_REFRESH), discCtx);
        discPlayer.playerNetServerHandler = null;
        TestHarness.NETWORK.clear();
        tickServerStart();
        assertTrue(
            "Queued refresh must be skipped when player disconnects before tick",
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .isEmpty());

        // Capacity bound (4096) & FMLServerStoppedEvent cleanup
        Runnable noop = new Runnable() {

            @Override
            public void run() {}
        };
        for (int i = 0; i < EventHandler.MAX_SERVER_TASKS; i++) {
            assertTrue("Task " + i + " should be accepted", EventHandler.INSTANCE.scheduleServerTask(noop));
        }
        assertFalse("Task beyond MAX_SERVER_TASKS must be dropped", EventHandler.INSTANCE.scheduleServerTask(noop));
        assertEquals(EventHandler.MAX_SERVER_TASKS, EventHandler.INSTANCE.getPendingServerTaskCount());

        new FirstAid().serverStopped(new FMLServerStoppedEvent());
        assertEquals(
            "FMLServerStoppedEvent must clear pending server tasks",
            0,
            EventHandler.INSTANCE.getPendingServerTaskCount());
    }

    // 2. MessageApplyHealingItem anti-exploit: dead player, activeHealer != null, and applyTime cooldown
    @Test
    public void test02_applyHealingItemBlocksDeadActiveHealerAndCooldownSpam() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "HealGuardPlayer");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, new ItemStack(FirstAidItems.BANDAGE, 16));
        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(100L);

        // (a) Reject when player is dead via damageModel (HEAD == 0F) even if vanilla HP > 0F
        model.HEAD.currentHealth = 0F;
        assertFalse(
            "Must reject healing when damageModel.isDead(player) is true",
            MessageApplyHealingItem.applyHeldHealingItem(player, EnumPlayerPart.BODY));
        assertEquals(16, player.inventory.getStackInSlot(0).stackSize);
        model.HEAD.currentHealth = 2.0F;

        // (b) Reject when player.isDead or health <= 0
        player.isDead = true;
        assertFalse(MessageApplyHealingItem.applyHeldHealingItem(player, EnumPlayerPart.HEAD));
        assertEquals(16, player.inventory.getStackInSlot(0).stackSize);
        player.isDead = false;

        // (c) First valid Bandage apply at tick 100 succeeds (applyTime=2500ms -> requiredTicks = 2500/50 - 5 = 45)
        assertTrue(MessageApplyHealingItem.applyHeldHealingItem(player, EnumPlayerPart.HEAD));
        assertEquals(15, player.inventory.getStackInSlot(0).stackSize);
        AbstractPartHealer firstHealer = model.HEAD.activeHealer;
        assertNotNull(firstHealer);

        // (d) Hacked client attempting to bandage all 7 remaining parts in the SAME tick (tick 100) -> ALL blocked!
        for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
            if (part != EnumPlayerPart.HEAD) {
                assertFalse(
                    "Instant multi-part bandage exploit must be blocked on same tick for " + part,
                    MessageApplyHealingItem.applyHeldHealingItem(player, part));
                assertNull("Blocked part " + part + " must not get activeHealer", model.getFromEnum(part).activeHealer);
            }
        }
        assertEquals(
            "Blocked cooldown spam must not consume bandages",
            15,
            player.inventory.getStackInSlot(0).stackSize);

        // (e) Still blocked at tick 144 (44 ticks < 45)
        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(144L);
        assertFalse(MessageApplyHealingItem.applyHeldHealingItem(player, EnumPlayerPart.BODY));
        assertNull(model.BODY.activeHealer);
        assertEquals(15, player.inventory.getStackInSlot(0).stackSize);

        // (f) Allowed at tick 145 (45 ticks == requiredTicks)
        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(145L);
        assertTrue(MessageApplyHealingItem.applyHeldHealingItem(player, EnumPlayerPart.BODY));
        assertNotNull(model.BODY.activeHealer);
        assertEquals(14, player.inventory.getStackInSlot(0).stackSize);

        // (g) Overwrite guard: after cooldown expires (tick 250), applying to HEAD with activeHealer != null is
        // rejected and does NOT consume item or replace existing healer!
        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(250L);
        assertFalse(
            "Must reject overwriting existing activeHealer on HEAD",
            MessageApplyHealingItem.applyHeldHealingItem(player, EnumPlayerPart.HEAD));
        assertSame("Original activeHealer on HEAD must remain intact", firstHealer, model.HEAD.activeHealer);
        assertEquals(
            "Overwriting activeHealer must not consume held item",
            14,
            player.inventory.getStackInSlot(0).stackSize);

        // (h) Invalid item / empty hand rejected cleanly without consuming cooldown
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.stick, 1));
        assertFalse(MessageApplyHealingItem.applyHeldHealingItem(player, EnumPlayerPart.LEFT_ARM));
        player.inventory.setInventorySlotContents(0, null);
        assertFalse(MessageApplyHealingItem.applyHeldHealingItem(player, EnumPlayerPart.LEFT_ARM));

        // Still succeeds immediately once holding a Bandage (failed invalid-hand calls did not burn cooldown)
        player.inventory.setInventorySlotContents(0, new ItemStack(FirstAidItems.BANDAGE, 1));
        assertTrue(MessageApplyHealingItem.applyHeldHealingItem(player, EnumPlayerPart.LEFT_ARM));
        assertNull("Last bandage stack must clear slot to null", player.inventory.getStackInSlot(0));

        // (i) Dimension jump with smaller totalWorldTime does not permanently lock out healing
        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(10L);
        player.inventory.setInventorySlotContents(0, new ItemStack(FirstAidItems.PLASTER, 2));
        assertTrue(MessageApplyHealingItem.applyHeldHealingItem(player, EnumPlayerPart.RIGHT_ARM));
        assertEquals(1, player.inventory.getStackInSlot(0).stackSize);
    }

    // 3. Rate-Limit MessageClientRequest(REQUEST_REFRESH) to 20 ticks per player
    @Test
    public void test03_clientRequestRefreshRateLimitedTo20Ticks() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "RefreshSpammer");
        MessageContext ctx = TestHarness.createServerContext(player);
        MessageClientRequest.Handler handler = new MessageClientRequest.Handler();
        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(500L);
        TestHarness.NETWORK.clear();

        // First request at tick 500 succeeds
        handler.onMessage(new MessageClientRequest(MessageClientRequest.Type.REQUEST_REFRESH), ctx);
        tickServerStart();
        assertEquals(
            1,
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .size());

        // Spam requests at ticks 500..519 are all rate-limited
        for (long t = 500L; t <= 519L; t++) {
            serverWorld.getWorldInfo()
                .incrementTotalWorldTime(t);
            handler.onMessage(new MessageClientRequest(MessageClientRequest.Type.REQUEST_REFRESH), ctx);
            tickServerStart();
        }
        assertEquals(
            "REQUEST_REFRESH spam within 20 ticks must not send additional sync packets",
            1,
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .size());

        // At tick 520 (20 ticks later), request succeeds again
        serverWorld.getWorldInfo()
            .incrementTotalWorldTime(520L);
        handler.onMessage(new MessageClientRequest(MessageClientRequest.Type.REQUEST_REFRESH), ctx);
        tickServerStart();
        assertEquals(
            "REQUEST_REFRESH must be allowed again after 20 ticks",
            2,
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .size());
    }

    // 4. All 8 packets safely guard readableBytes(), null table, NaN/Infinity, and invalid override counts
    @Test
    public void test04_allEightPacketsGuardTruncatedBuffersNonFiniteAndInvalidCounts() {
        CommonProxy previousProxy = FirstAid.proxy;
        final List<String> proxyCalls = new ArrayList<String>();
        FirstAid.proxy = new CommonProxy() {

            @Override
            public void handleSyncDamageModel(NBTTagCompound tag, boolean scale) {
                proxyCalls.add("sync");
            }

            @Override
            public void handleReceiveConfiguration(MessageConfiguration msg) {
                proxyCalls.add("config");
            }

            @Override
            public void handleUpdatePart(EnumPlayerPart part, int maxHealth, float absorption, float currentHealth) {
                proxyCalls.add("part");
            }

            @Override
            public void handleAddHealth(float[] table) {
                proxyCalls.add("addHealth");
            }

            @Override
            public void handleApplyAbsorption(float amount) {
                proxyCalls.add("absorption");
            }

            @Override
            public void handlePlayHurtSound(String soundName, int duration) {
                proxyCalls.add("sound");
            }
        };

        try {
            TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "PacketFuzz");
            MessageContext ctx = TestHarness.createServerContext(player);

            // (a) C2S 0-byte empty buffers never throw IndexOutOfBoundsException and enqueue nothing
            MessageApplyHealingItem emptyHeal = new MessageApplyHealingItem();
            emptyHeal.fromBytes(Unpooled.buffer(0));
            assertNull(TestHarness.getField(MessageApplyHealingItem.class, emptyHeal, "part"));
            new MessageApplyHealingItem.Handler().onMessage(emptyHeal, ctx);

            MessageClientRequest emptyReq = new MessageClientRequest();
            emptyReq.fromBytes(Unpooled.buffer(0));
            assertNull(emptyReq.getType());
            new MessageClientRequest.Handler().onMessage(emptyReq, ctx);
            assertEquals(0, EventHandler.INSTANCE.getPendingServerTaskCount());

            // (b) MessageAddHealth: truncated, null table in toBytes, and NaN/Infinity filtering
            MessageAddHealth truncAdd = new MessageAddHealth();
            truncAdd.fromBytes(Unpooled.buffer(0));
            new MessageAddHealth.Handler().onMessage(truncAdd, ctx);

            ByteBuf shortAddBuf = Unpooled.buffer();
            shortAddBuf.writeFloat(1.0F); // only 4 of 32 bytes
            truncAdd.fromBytes(shortAddBuf);
            new MessageAddHealth.Handler().onMessage(truncAdd, ctx);

            ByteBuf nullTableBuf = Unpooled.buffer();
            new MessageAddHealth(null).toBytes(nullTableBuf);
            assertEquals(
                "Null table in MessageAddHealth.toBytes must still write 32 zero bytes",
                32,
                nullTableBuf.readableBytes());

            for (float bad : new float[] { Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -1.0F }) {
                ByteBuf badAddBuf = Unpooled.buffer();
                for (int i = 0; i < 8; i++) {
                    badAddBuf.writeFloat(i == 3 ? bad : 1.0F);
                }
                MessageAddHealth decodedBadAdd = new MessageAddHealth();
                decodedBadAdd.fromBytes(badAddBuf);
                new MessageAddHealth.Handler().onMessage(decodedBadAdd, ctx);
                // Also direct object bypass
                new MessageAddHealth.Handler()
                    .onMessage(new MessageAddHealth(new float[] { bad, 0F, 0F, 0F, 0F, 0F, 0F, 0F }), ctx);
            }

            // (c) MessageApplyAbsorption: truncated & NaN/Infinity/negative filtering
            MessageApplyAbsorption truncAbs = new MessageApplyAbsorption();
            truncAbs.fromBytes(Unpooled.buffer(0));
            new MessageApplyAbsorption.Handler().onMessage(truncAbs, ctx);

            ByteBuf shortAbsBuf = Unpooled.buffer();
            shortAbsBuf.writeShort(1); // 2 of 4 bytes
            truncAbs.fromBytes(shortAbsBuf);
            new MessageApplyAbsorption.Handler().onMessage(truncAbs, ctx);

            for (float bad : new float[] { Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -2.0F }) {
                ByteBuf badAbsBuf = Unpooled.buffer();
                badAbsBuf.writeFloat(bad);
                MessageApplyAbsorption decodedBadAbs = new MessageApplyAbsorption();
                decodedBadAbs.fromBytes(badAbsBuf);
                new MessageApplyAbsorption.Handler().onMessage(decodedBadAbs, ctx);
                new MessageApplyAbsorption.Handler().onMessage(new MessageApplyAbsorption(bad), ctx);
            }

            // (d) MessageUpdatePart: truncated (< 13 bytes)
            MessageUpdatePart truncPart = new MessageUpdatePart();
            truncPart.fromBytes(Unpooled.buffer(0));
            new MessageUpdatePart.Handler().onMessage(truncPart, ctx);
            ByteBuf partialPartBuf = Unpooled.buffer();
            partialPartBuf.writeByte(1);
            partialPartBuf.writeInt(4);
            truncPart.fromBytes(partialPartBuf);
            new MessageUpdatePart.Handler().onMessage(truncPart, ctx);

            // (e) MessagePlayHurtSound: empty, truncated varint, missing duration int
            MessagePlayHurtSound truncSound = new MessagePlayHurtSound();
            truncSound.fromBytes(Unpooled.buffer(0));
            new MessagePlayHurtSound.Handler().onMessage(truncSound, ctx);

            ByteBuf soundNoDur = Unpooled.buffer();
            ByteBufUtils.writeUTF8String(soundNoDur, "firstaid:debuff.heartbeat");
            truncSound.fromBytes(soundNoDur);
            new MessagePlayHurtSound.Handler().onMessage(truncSound, ctx);

            // (f) MessageSyncDamageModel: empty, truncated NBT, missing trailing boolean
            MessageSyncDamageModel truncSync = new MessageSyncDamageModel();
            truncSync.fromBytes(Unpooled.buffer(0));
            new MessageSyncDamageModel.Handler().onMessage(truncSync, ctx);

            ByteBuf truncatedNbt = Unpooled.buffer();
            truncatedNbt.writeShort(50);
            truncatedNbt.writeByte(1); // claims 50 bytes, only 1 present
            truncSync.fromBytes(truncatedNbt);
            new MessageSyncDamageModel.Handler().onMessage(truncSync, ctx);

            ByteBuf missingBool = Unpooled.buffer();
            ByteBufUtils.writeTag(
                missingBool,
                PlayerDamageModel.create()
                    .serializeNBT());
            truncSync.fromBytes(missingBool);
            new MessageSyncDamageModel.Handler().onMessage(truncSync, ctx);

            // (g) MessageConfiguration: empty, truncated, negative overrideCount, and > 256 overrideCount
            MessageConfiguration truncCfg = new MessageConfiguration();
            truncCfg.fromBytes(Unpooled.buffer(0));
            assertFalse(truncCfg.isValid());
            new MessageConfiguration.Handler().onMessage(truncCfg, ctx);

            for (int badCount : new int[] { -1, 257, Integer.MAX_VALUE }) {
                ByteBuf badCfgBuf = createConfigHeaderWithOverrideCount(badCount);
                MessageConfiguration badCfg = new MessageConfiguration();
                badCfg.fromBytes(badCfgBuf);
                assertFalse("Override count " + badCount + " must be rejected", badCfg.isValid());
                new MessageConfiguration.Handler().onMessage(badCfg, ctx);
            }

            assertTrue(
                "No malformed/truncated packet may invoke client proxy handlers: " + proxyCalls,
                proxyCalls.isEmpty());
        } finally {
            FirstAid.proxy = previousProxy;
        }
    }

    private static ByteBuf createConfigHeaderWithOverrideCount(int overrideCount) {
        ByteBuf buf = Unpooled.buffer();
        ByteBufUtils.writeTag(
            buf,
            PlayerDamageModel.create()
                .serializeNBT());
        for (int i = 0; i < 8; i++) {
            buf.writeInt(4);
        }
        buf.writeBoolean(true);
        buf.writeBoolean(true);
        for (int i = 0; i < 6; i++) {
            buf.writeInt(10);
        }
        buf.writeBoolean(false);
        buf.writeBoolean(true);
        buf.writeDouble(0.07D);
        buf.writeDouble(0.75D);
        buf.writeDouble(0.5D);
        buf.writeInt(20);
        for (int i = 0; i < 8; i++) {
            buf.writeDouble(2.0D);
        }
        buf.writeByte(0);
        buf.writeInt(4);
        buf.writeInt(overrideCount);
        for (int i = 0; i < 6; i++) {
            buf.writeByte(0);
        }
        return buf;
    }
}
