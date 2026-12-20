package ichttt.mods.firstaid;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerEvent;

import org.junit.Before;
import org.junit.Test;

import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.client.ClientConfigurationHandler;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.PartHealer;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.network.MessageAddHealth;
import ichttt.mods.firstaid.common.network.MessageApplyAbsorption;
import ichttt.mods.firstaid.common.network.MessageApplyHealingItem;
import ichttt.mods.firstaid.common.network.MessageClientUpdate;
import ichttt.mods.firstaid.common.network.MessagePlayHurtSound;
import ichttt.mods.firstaid.common.network.MessageReceiveConfiguration;
import ichttt.mods.firstaid.common.network.MessageReceiveDamage;
import ichttt.mods.firstaid.common.network.MessageResync;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class NetworkAndClientQueueTest {

    private World serverWorld;

    @Before
    public void setUp() {
        TestHarness.resetState();
        ClientConfigurationHandler.clearPendingConfiguration();
        serverWorld = TestHarness.createWorld(false);
    }

    // --- Round-trip ByteBuf serialization tests for ALL 8 IMessage packets ---

    @Test
    public void testMessageAddHealthRoundTrip() {
        float[] input = new float[] { 0.5F, 1.0F, 1.5F, 2.0F, 2.5F, 3.0F, 3.5F, 4.0F };
        MessageAddHealth msg = new MessageAddHealth(input);
        ByteBuf buf = Unpooled.buffer();
        msg.toBytes(buf);

        MessageAddHealth decoded = new MessageAddHealth();
        decoded.fromBytes(buf);
        assertEquals("MessageAddHealth must consume all bytes cleanly", 0, buf.readableBytes());
        float[] output = (float[]) TestHarness.getField(MessageAddHealth.class, decoded, "table");
        assertArrayEquals(input, output, 0.0001F);
    }

    @Test
    public void testMessageApplyAbsorptionRoundTrip() {
        MessageApplyAbsorption msg = new MessageApplyAbsorption(12.5F);
        ByteBuf buf = Unpooled.buffer();
        msg.toBytes(buf);

        MessageApplyAbsorption decoded = new MessageApplyAbsorption();
        decoded.fromBytes(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals(
            12.5F,
            ((Float) TestHarness.getField(MessageApplyAbsorption.class, decoded, "amount")).floatValue(),
            0.0001F);
    }

    @Test
    public void testMessageApplyHealingItemRoundTripAllParts() {
        for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
            MessageApplyHealingItem msg = new MessageApplyHealingItem(part);
            ByteBuf buf = Unpooled.buffer();
            msg.toBytes(buf);

            MessageApplyHealingItem decoded = new MessageApplyHealingItem();
            decoded.fromBytes(buf);
            assertEquals(0, buf.readableBytes());
            assertEquals(part, TestHarness.getField(MessageApplyHealingItem.class, decoded, "part"));
        }
    }

    @Test
    public void testMessageClientUpdateRoundTripAllTypes() {
        for (MessageClientUpdate.Type type : MessageClientUpdate.Type.values()) {
            MessageClientUpdate msg = new MessageClientUpdate(type);
            ByteBuf buf = Unpooled.buffer();
            msg.toBytes(buf);

            MessageClientUpdate decoded = new MessageClientUpdate();
            decoded.fromBytes(buf);
            assertEquals(0, buf.readableBytes());
            assertEquals(type, TestHarness.getField(MessageClientUpdate.class, decoded, "type"));
        }
    }

    @Test
    public void testMessagePlayHurtSoundRoundTrip() {
        MessagePlayHurtSound msg = new MessagePlayHurtSound("firstaid:debuff.heartbeat", 160);
        ByteBuf buf = Unpooled.buffer();
        msg.toBytes(buf);

        MessagePlayHurtSound decoded = new MessagePlayHurtSound();
        decoded.fromBytes(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals(
            "firstaid:debuff.heartbeat",
            TestHarness.getField(MessagePlayHurtSound.class, decoded, "soundName"));
        assertEquals(Integer.valueOf(160), TestHarness.getField(MessagePlayHurtSound.class, decoded, "duration"));
    }

    @Test
    public void testMessageReceiveDamageRoundTrip() {
        MessageReceiveDamage msg = new MessageReceiveDamage(EnumPlayerPart.BODY, 3.5F, 1.0F);
        ByteBuf buf = Unpooled.buffer();
        msg.toBytes(buf);

        MessageReceiveDamage decoded = new MessageReceiveDamage();
        decoded.fromBytes(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals(EnumPlayerPart.BODY, TestHarness.getField(MessageReceiveDamage.class, decoded, "part"));
        assertEquals(
            3.5F,
            ((Float) TestHarness.getField(MessageReceiveDamage.class, decoded, "damageAmount")).floatValue(),
            0.0001F);
        assertEquals(
            1.0F,
            ((Float) TestHarness.getField(MessageReceiveDamage.class, decoded, "minHealth")).floatValue(),
            0.0001F);
    }

    @Test
    public void testMessageResyncRoundTrip() {
        PlayerDamageModel model = PlayerDamageModel.create();
        model.HEAD.damage(1.5F, null, false);
        model.BODY.activeHealer = new PartHealer(18 * 20, 4, new ItemStack(FirstAidItems.BANDAGE, 1));
        model.setAbsorption(8.0F);
        model.applyMorphine();
        model.hasTutorial = true;

        MessageResync msg = new MessageResync(model);
        ByteBuf buf = Unpooled.buffer();
        msg.toBytes(buf);

        MessageResync decoded = new MessageResync();
        decoded.fromBytes(buf);
        assertEquals(0, buf.readableBytes());

        NBTTagCompound tag = (NBTTagCompound) TestHarness.getField(MessageResync.class, decoded, "playerDamageModel");
        PlayerDamageModel restored = PlayerDamageModel.create();
        restored.deserializeNBT(tag);
        assertEquals(2.5F, restored.HEAD.currentHealth, 0.001F);
        assertEquals(8.0F, restored.getAbsorption(), 0.001F);
        assertEquals(model.getMorphineTicks(), restored.getMorphineTicks());
        assertTrue(restored.hasTutorial);
        assertNotNull(restored.BODY.activeHealer);
    }

    @Test
    public void testMessageReceiveConfigurationRoundTripAndValidate() {
        MessageReceiveConfiguration.validate();

        FirstAidConfig.ExternalHealing healCfg = new FirstAidConfig.ExternalHealing();
        healCfg.allowNaturalRegeneration = true;
        healCfg.allowOtherHealingItems = false;
        healCfg.sleepHealing = 3.5F;
        healCfg.otherRegenMultiplier = 1.25D;
        healCfg.naturalRegenMultiplier = 0.25D;

        FirstAidConfig.DamageSystem dmgCfg = new FirstAidConfig.DamageSystem();
        dmgCfg.maxHealthHead = 6;
        dmgCfg.maxHealthLeftArm = 4;
        dmgCfg.maxHealthLeftLeg = 6;
        dmgCfg.maxHealthLeftFoot = 4;
        dmgCfg.maxHealthBody = 8;
        dmgCfg.maxHealthRightArm = 4;
        dmgCfg.maxHealthRightLeg = 6;
        dmgCfg.maxHealthRightFoot = 4;
        dmgCfg.causeDeathHead = true;
        dmgCfg.causeDeathBody = false;

        PlayerDamageModel model = PlayerDamageModel.create();
        model.HEAD.damage(1.0F, null, false);
        model.hasTutorial = true;

        MessageReceiveConfiguration msg = new MessageReceiveConfiguration(model, healCfg, dmgCfg, true, false);
        ByteBuf buf = Unpooled.buffer();
        msg.toBytes(buf);

        MessageReceiveConfiguration decoded = new MessageReceiveConfiguration();
        decoded.fromBytes(buf);
        assertEquals(0, buf.readableBytes());

        FirstAidConfig.ExternalHealing outHeal = (FirstAidConfig.ExternalHealing) TestHarness
            .getField(MessageReceiveConfiguration.class, decoded, "healingCfg");
        FirstAidConfig.DamageSystem outDmg = (FirstAidConfig.DamageSystem) TestHarness
            .getField(MessageReceiveConfiguration.class, decoded, "damageCfg");
        assertEquals(true, outHeal.allowNaturalRegeneration);
        assertEquals(false, outHeal.allowOtherHealingItems);
        assertEquals(3.5F, outHeal.sleepHealing, 0.0001F);
        assertEquals(1.25D, outHeal.otherRegenMultiplier, 0.0001D);
        assertEquals(0.25D, outHeal.naturalRegenMultiplier, 0.0001D);

        assertEquals(6, outDmg.maxHealthHead);
        assertEquals(8, outDmg.maxHealthBody);
        assertEquals(true, outDmg.causeDeathHead);
        assertEquals(false, outDmg.causeDeathBody);
        assertEquals(Boolean.TRUE, TestHarness.getField(MessageReceiveConfiguration.class, decoded, "scaleMaxHealth"));
        assertEquals(Boolean.FALSE, TestHarness.getField(MessageReceiveConfiguration.class, decoded, "capMaxHealth"));

        NBTTagCompound outNbt = (NBTTagCompound) TestHarness
            .getField(MessageReceiveConfiguration.class, decoded, "playerDamageModel");
        assertNotNull(outNbt);
        assertTrue(outNbt.getBoolean("hasTutorial"));
    }

    // --- PlayerEvent.Clone: wasDeath=true vs wasDeath=false ---

    @Test
    public void testPlayerCloneOnDeathResetsHealthHealerMorphineAndPreservesTutorial() {
        TestHarness.TestPlayerMP oldPlayer = TestHarness.createServerPlayer(serverWorld, "CloneDeath");
        AbstractPlayerDamageModel oldModel = PlayerDataManager.getDamageModel(oldPlayer);
        assertNotNull(oldModel);
        oldModel.HEAD.damage(2.0F, oldPlayer, false);
        oldModel.BODY.damage(3.0F, oldPlayer, false);
        oldModel.BODY.activeHealer = new PartHealer(18 * 20, 4, new ItemStack(FirstAidItems.BANDAGE, 1));
        oldModel.setAbsorption(6.0F);
        oldModel.applyMorphine();
        oldModel.hasTutorial = true;

        TestHarness.TestPlayerMP newPlayer = TestHarness.createServerPlayer(serverWorld, "CloneDeath");
        EventHandler.INSTANCE.onPlayerClone(new PlayerEvent.Clone(newPlayer, oldPlayer, true));

        AbstractPlayerDamageModel newModel = PlayerDataManager.getDamageModel(newPlayer);
        assertNotNull(newModel);
        for (AbstractDamageablePart part : newModel) {
            assertEquals(
                "Part " + part.part + " must reset to full maxHealth on death",
                part.getMaxHealth(),
                part.currentHealth,
                0.001F);
            assertNull("Part " + part.part + " activeHealer must be cleared on death", part.activeHealer);
            assertEquals("Part " + part.part + " absorption must be 0 on death", 0.0F, part.getAbsorption(), 0.001F);
        }
        assertEquals("Morphine ticks must reset to 0 on death", 0, newModel.getMorphineTicks());
        assertTrue("hasTutorial must be preserved across death", newModel.hasTutorial);
    }

    @Test
    public void testPlayerCloneOnDimensionChangePreservesHealthAbsorptionHealerAndMorphine() {
        TestHarness.TestPlayerMP oldPlayer = TestHarness.createServerPlayer(serverWorld, "CloneDim");
        AbstractPlayerDamageModel oldModel = PlayerDataManager.getDamageModel(oldPlayer);
        assertNotNull(oldModel);
        oldModel.HEAD.damage(1.5F, oldPlayer, false);
        oldModel.BODY.damage(2.5F, oldPlayer, false);
        oldModel.LEFT_ARM.damage(2.0F, oldPlayer, false);
        oldModel.BODY.activeHealer = new PartHealer(18 * 20, 4, new ItemStack(FirstAidItems.BANDAGE, 1));
        oldModel.setAbsorption(8.0F);
        oldModel.applyMorphine();
        int expectedMorphine = oldModel.getMorphineTicks();
        oldModel.hasTutorial = true;

        TestHarness.TestPlayerMP newPlayer = TestHarness.createServerPlayer(serverWorld, "CloneDim");
        EventHandler.INSTANCE.onPlayerClone(new PlayerEvent.Clone(newPlayer, oldPlayer, false));

        AbstractPlayerDamageModel newModel = PlayerDataManager.getDamageModel(newPlayer);
        assertNotNull(newModel);
        assertEquals(2.5F, newModel.HEAD.currentHealth, 0.001F);
        assertEquals(3.5F, newModel.BODY.currentHealth, 0.001F);
        assertEquals(2.0F, newModel.LEFT_ARM.currentHealth, 0.001F);
        assertEquals(8.0F, newModel.getAbsorption(), 0.001F);
        assertEquals(expectedMorphine, newModel.getMorphineTicks());
        assertTrue(newModel.hasTutorial);
        assertNotNull("Active healer must be preserved on dimension change", newModel.BODY.activeHealer);
    }

    // --- Bug #9: Client queues MessageReceiveConfiguration model when mc.thePlayer == null ---

    @Test
    public void testBug09_receiveConfigurationBeforeClientPlayerExistsIsQueuedAndApplied() {
        // Build server payload: damaged HEAD (2.5F), damaged BODY (3.0F), hasTutorial = true
        PlayerDamageModel serverModel = PlayerDamageModel.create();
        serverModel.HEAD.damage(1.5F, null, false);
        serverModel.BODY.damage(3.0F, null, false);
        serverModel.hasTutorial = true;
        NBTTagCompound payload = serverModel.serializeNBT();

        FirstAidConfig.DamageSystem serverDmgCfg = new FirstAidConfig.DamageSystem();
        FirstAidConfig.ExternalHealing serverHealCfg = new FirstAidConfig.ExternalHealing();

        FirstAid.activeDamageConfig = null;
        FirstAid.activeHealingConfig = null;

        // Packet arrives BEFORE mc.thePlayer is constructed (player == null)!
        ClientConfigurationHandler.handleReceiveConfiguration(payload, serverHealCfg, serverDmgCfg, false, true, null);

        assertNotNull("activeDamageConfig must be stored when packet arrives", FirstAid.activeDamageConfig);

        // Now mc.thePlayer spawns on the client world and client ticks / flushes pending config
        World clientWorld = TestHarness.createWorld(true);
        TestHarness.TestClientPlayer clientPlayer = TestHarness.createClientPlayer(clientWorld, "EarlyPacketClient");

        ClientConfigurationHandler.flushPendingConfiguration(clientPlayer);

        AbstractPlayerDamageModel applied = PlayerDataManager.getDamageModel(clientPlayer);
        assertNotNull(applied);
        assertFalse("Queued server model must replace temp model", applied.isTemp);
        assertEquals(
            "Queued HEAD health from early MessageReceiveConfiguration must be applied once mc.thePlayer appears",
            2.5F,
            applied.HEAD.currentHealth,
            0.001F);
        assertEquals(
            "Queued BODY health from early MessageReceiveConfiguration must be applied once mc.thePlayer appears",
            3.0F,
            applied.BODY.currentHealth,
            0.001F);
        assertTrue("Queued hasTutorial flag must be applied once mc.thePlayer appears", applied.hasTutorial);
    }
}
