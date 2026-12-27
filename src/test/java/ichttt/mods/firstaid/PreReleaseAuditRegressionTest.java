package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerEvent;

import org.junit.Before;
import org.junit.Test;

import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageApplyHealingItem;
import ichttt.mods.firstaid.common.network.MessageClientRequest;
import ichttt.mods.firstaid.common.network.MessageUpdatePart;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PreReleaseAuditRegressionTest {

    private World serverWorld;

    @Before
    public void setUp() {
        TestHarness.resetState();
        serverWorld = TestHarness.createWorld(false);
    }

    @Test
    public void testMessageUpdatePartRejectsNonFiniteValues() throws IOException {
        CommonProxy previousProxy = FirstAid.proxy;
        final List<float[]> calls = new ArrayList<float[]>();
        FirstAid.proxy = new CommonProxy() {

            @Override
            public void handleUpdatePart(EnumPlayerPart part, int maxHealth, float absorption, float currentHealth) {
                calls.add(new float[] { part.id, maxHealth, absorption, currentHealth });
            }
        };
        try {
            MessageUpdatePart.Handler handler = new MessageUpdatePart.Handler();
            MessageContext ctx = TestHarness.createServerContext(TestHarness.createServerPlayer(serverWorld, "Update"));

            assertNull(
                handler.onMessage(new MessageUpdatePart(EnumPlayerPart.HEAD.id, 4, 0F, Float.POSITIVE_INFINITY), ctx));
            assertNull(
                handler.onMessage(new MessageUpdatePart(EnumPlayerPart.HEAD.id, 4, Float.POSITIVE_INFINITY, 2F), ctx));
            assertNull(handler.onMessage(new MessageUpdatePart(EnumPlayerPart.HEAD.id, 4, 0F, Float.NaN), ctx));
            assertNull(handler.onMessage(new MessageUpdatePart(EnumPlayerPart.HEAD.id, 4, Float.NaN, 2F), ctx));
            assertNull(handler.onMessage(new MessageUpdatePart(EnumPlayerPart.HEAD.id, 4, 0F, -1F), ctx));
            assertNull(handler.onMessage(new MessageUpdatePart(EnumPlayerPart.HEAD.id, 4, -1F, 2F), ctx));
            assertNull(handler.onMessage(new MessageUpdatePart(EnumPlayerPart.HEAD.id, 0, 0F, 2F), ctx));
            assertNull(handler.onMessage(new MessageUpdatePart((byte) 0, 4, 0F, 2F), ctx));
            assertNull(handler.onMessage(new MessageUpdatePart((byte) 9, 4, 0F, 2F), ctx));
            assertTrue("Invalid non-finite/invalid MessageUpdatePart packets must be ignored", calls.isEmpty());

            assertNull(handler.onMessage(new MessageUpdatePart(EnumPlayerPart.HEAD.id, 4, 1.5F, 2.5F), ctx));
            assertEquals(1, calls.size());
            assertEquals((float) EnumPlayerPart.HEAD.id, calls.get(0)[0], 0F);
            assertEquals(4F, calls.get(0)[1], 0F);
            assertEquals(1.5F, calls.get(0)[2], 0F);
            assertEquals(2.5F, calls.get(0)[3], 0F);
        } finally {
            FirstAid.proxy = previousProxy;
        }

        // Execute real part-update validation and clamping helper used by ClientProxy.handleUpdatePart
        AbstractPlayerDamageModel model = PlayerDamageModel.create();
        assertFalse(MessageUpdatePart.applyPartUpdate(model, EnumPlayerPart.HEAD, 4, 0F, Float.POSITIVE_INFINITY));
        assertFalse(MessageUpdatePart.applyPartUpdate(model, EnumPlayerPart.HEAD, 4, Float.POSITIVE_INFINITY, 2F));
        assertFalse(MessageUpdatePart.applyPartUpdate(model, EnumPlayerPart.HEAD, 4, 0F, Float.NaN));
        assertFalse(MessageUpdatePart.applyPartUpdate(model, EnumPlayerPart.HEAD, 4, Float.NaN, 2F));
        assertFalse(MessageUpdatePart.applyPartUpdate(model, EnumPlayerPart.HEAD, 4, -1F, 2F));
        assertFalse(MessageUpdatePart.applyPartUpdate(model, EnumPlayerPart.HEAD, 4, 0F, -1F));
        assertFalse(MessageUpdatePart.applyPartUpdate(model, EnumPlayerPart.HEAD, 0, 0F, 2F));
        assertFalse(MessageUpdatePart.applyPartUpdate(model, null, 4, 0F, 2F));
        assertEquals(4.0F, model.HEAD.currentHealth, 0.0001F);

        assertTrue(MessageUpdatePart.applyPartUpdate(model, EnumPlayerPart.HEAD, 6, 1.5F, 99.0F));
        assertEquals(6, model.HEAD.getMaxHealth());
        assertEquals(1.5F, model.HEAD.getAbsorption(), 0.0001F);
        assertEquals(
            "applyPartUpdate must clamp synced currentHealth to applied maxHealth",
            6.0F,
            model.HEAD.currentHealth,
            0.0001F);
    }

    @Test
    public void testMessageClientRequestInvalidBytesAndNullType() {
        MessageContext ctx = TestHarness.createServerContext(TestHarness.createServerPlayer(serverWorld, "Request"));
        MessageClientRequest.Handler handler = new MessageClientRequest.Handler();
        for (int invalid : new int[] { -1, 2, 127 }) {
            ByteBuf buf = Unpooled.buffer();
            buf.writeByte(invalid);
            MessageClientRequest decoded = new MessageClientRequest();
            decoded.fromBytes(buf);
            assertNull("Invalid MessageClientRequest byte " + invalid + " must decode to null", decoded.getType());
            assertNull(handler.onMessage(decoded, ctx));
        }

        ByteBuf nullTypeBuf = Unpooled.buffer();
        new MessageClientRequest(null).toBytes(nullTypeBuf);
        assertEquals(1, nullTypeBuf.readableBytes());
        MessageClientRequest decodedNull = new MessageClientRequest();
        decodedNull.fromBytes(nullTypeBuf);
        assertNull(decodedNull.getType());
    }

    @Test
    public void testMessageApplyHealingItemInvalidPartAndNullPart() {
        MessageContext ctx = TestHarness
            .createServerContext(TestHarness.createServerPlayer(serverWorld, "HealingPart"));
        MessageApplyHealingItem.Handler handler = new MessageApplyHealingItem.Handler();
        for (int invalid : new int[] { -1, 0, 9, 127 }) {
            ByteBuf buf = Unpooled.buffer();
            buf.writeByte(invalid);
            MessageApplyHealingItem decoded = new MessageApplyHealingItem();
            decoded.fromBytes(buf);
            assertNull(
                "Invalid MessageApplyHealingItem part id " + invalid + " must decode to null",
                TestHarness.getField(MessageApplyHealingItem.class, decoded, "part"));
            assertNull(handler.onMessage(decoded, ctx));
        }

        ByteBuf nullPartBuf = Unpooled.buffer();
        new MessageApplyHealingItem(null).toBytes(nullPartBuf);
        assertEquals(1, nullPartBuf.readableBytes());
        MessageApplyHealingItem decodedNull = new MessageApplyHealingItem();
        decodedNull.fromBytes(nullPartBuf);
        assertNull(TestHarness.getField(MessageApplyHealingItem.class, decodedNull, "part"));
    }

    @Test
    public void testBundledLicenseMatchesRootGplAndReleaseWording() throws IOException {
        Path rootLicense = Paths.get("LICENSE");
        Path bundledLicense = Paths.get("src/main/resources/LICENSE");
        byte[] rootBytes = Files.readAllBytes(rootLicense);
        byte[] bundledBytes = Files.readAllBytes(bundledLicense);
        assertTrue(
            "Bundled src/main/resources/LICENSE must match root GPL-3.0 LICENSE",
            Arrays.equals(rootBytes, bundledBytes));
        String licenseText = new String(bundledBytes, StandardCharsets.UTF_8);
        assertTrue(licenseText.contains("GNU GENERAL PUBLIC LICENSE"));
        assertTrue(licenseText.contains("Version 3, 29 June 2007"));
        assertFalse(licenseText.contains("Copyright (c) [year] [fullname]"));

        String readme = new String(Files.readAllBytes(Paths.get("README.md")), StandardCharsets.UTF_8);
        assertTrue("README release disclaimer must mention the 1.12.2 parity update", readme.contains("1.12.2"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testPendingDeathRespawnsClearedOnLogoutAndServerStop() {
        Set<String> pending = (Set<String>) TestHarness
            .getField(EventHandler.class, EventHandler.INSTANCE, "pendingDeathRespawns");

        TestHarness.TestPlayerMP oldPlayer = TestHarness.createServerPlayer(serverWorld, "LogoutLeak");
        AbstractPlayerDamageModel oldModel = PlayerDataManager.getDamageModel(oldPlayer);
        assertNotNull(oldModel);
        TestHarness.TestPlayerMP newPlayer = TestHarness.createServerPlayer(serverWorld, "LogoutLeak");
        EventHandler.INSTANCE.onPlayerClone(new PlayerEvent.Clone(newPlayer, oldPlayer, true));
        assertTrue(pending.contains("LogoutLeak"));
        EventHandler.INSTANCE.onPlayerLoggedOut(new PlayerLoggedOutEvent(newPlayer));
        assertFalse("Logging out must clear pendingDeathRespawns for that player", pending.contains("LogoutLeak"));

        TestHarness.TestPlayerMP oldPlayer2 = TestHarness.createServerPlayer(serverWorld, "StopLeak");
        AbstractPlayerDamageModel oldModel2 = PlayerDataManager.getDamageModel(oldPlayer2);
        assertNotNull(oldModel2);
        TestHarness.TestPlayerMP newPlayer2 = TestHarness.createServerPlayer(serverWorld, "StopLeak");
        EventHandler.INSTANCE.onPlayerClone(new PlayerEvent.Clone(newPlayer2, oldPlayer2, true));
        assertTrue(pending.contains("StopLeak"));
        new FirstAid().serverStopped(new FMLServerStoppedEvent());
        assertFalse("Server stop must clear pendingDeathRespawns", pending.contains("StopLeak"));
    }
}
