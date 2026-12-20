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
import ichttt.mods.firstaid.common.network.MessageClientRequest;
import ichttt.mods.firstaid.common.network.MessageConfiguration;
import ichttt.mods.firstaid.common.network.MessagePlayHurtSound;
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;
import ichttt.mods.firstaid.common.network.MessageUpdatePart;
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
    public void testMessageClientRequestRoundTripAllTypes() {
        for (MessageClientRequest.Type type : MessageClientRequest.Type.VALUES) {
            MessageClientRequest msg = new MessageClientRequest(type);
            ByteBuf buf = Unpooled.buffer();
            msg.toBytes(buf);

            MessageClientRequest decoded = new MessageClientRequest();
            decoded.fromBytes(buf);
            assertEquals(0, buf.readableBytes());
            assertEquals(type, decoded.getType());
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
    public void testMessageUpdatePartRoundTrip() {
        MessageUpdatePart msg = new MessageUpdatePart(EnumPlayerPart.BODY.id, 6, 2.0F, 3.5F);
        ByteBuf buf = Unpooled.buffer();
        msg.toBytes(buf);

        MessageUpdatePart decoded = new MessageUpdatePart();
        decoded.fromBytes(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals(EnumPlayerPart.BODY.id, decoded.getId());
        assertEquals(6, decoded.getMaxHealth());
        assertEquals(2.0F, decoded.getAbsorption(), 0.0001F);
        assertEquals(3.5F, decoded.getCurrentHealth(), 0.0001F);
    }

    @Test
    public void testMessageSyncDamageModelRoundTrip() {
        PlayerDamageModel model = PlayerDamageModel.create();
        model.HEAD.damage(1.5F, null, false);
        model.BODY.activeHealer = new PartHealer(18 * 20, 4, new ItemStack(FirstAidItems.BANDAGE, 1));
        model.setAbsorption(8.0F);
        model.applyMorphine();
        model.hasTutorial = true;

        MessageSyncDamageModel msg = new MessageSyncDamageModel(model, true);
        ByteBuf buf = Unpooled.buffer();
        msg.toBytes(buf);

        MessageSyncDamageModel decoded = new MessageSyncDamageModel();
        decoded.fromBytes(buf);
        assertEquals(0, buf.readableBytes());
        assertTrue(decoded.isScaleMaxHealth());

        NBTTagCompound tag = decoded.getPlayerDamageModel();
        PlayerDamageModel restored = PlayerDamageModel.create();
        restored.deserializeNBT(tag);
        assertEquals(2.5F, restored.HEAD.currentHealth, 0.001F);
        assertEquals(8.0F, restored.getAbsorption(), 0.001F);
        assertEquals(model.getMorphineTicks(), restored.getMorphineTicks());
        assertTrue(restored.hasTutorial);
        assertNotNull(restored.BODY.activeHealer);
    }

    @Test
    public void testMessageConfigurationRoundTrip() {
        FirstAidConfig.externalHealing.allowNaturalRegeneration = true;
        FirstAidConfig.externalHealing.allowOtherHealingItems = false;
        FirstAidConfig.externalHealing.sleepHealPercentage = 0.25D;
        FirstAidConfig.externalHealing.otherRegenMultiplier = 1.25D;
        FirstAidConfig.externalHealing.naturalRegenMultiplier = 0.25D;
        FirstAidConfig.externalHealing.resistanceReductionPercentPerLevel = 15;

        FirstAidConfig.damageSystem.maxHealthHead = 6;
        FirstAidConfig.damageSystem.maxHealthBody = 8;
        FirstAidConfig.damageSystem.causeDeathBody = false;

        FirstAidConfig.internalHealing.bandage.totalHeals = 6;
        FirstAidConfig.internalHealing.bandage.applyTime = 1500;
        FirstAidConfig.locationalArmor.headArmorMultiplier = 5.0D;
        FirstAidConfig.enchantmentHandling.armorEnchantmentMode = FirstAidConfig.ArmorEnchantmentMode.GLOBAL_ENCHANTMENTS;
        FirstAidConfig.vanillaHealthCalculation = FirstAidConfig.VanillaHealthCalculationMode.MIN_CRITICAL;
        FirstAidConfig.scaleMaxHealth = true;
        FirstAidConfig.capMaxHealth = false;
        FirstAidConfig.useFriendlyRandomDistribution = true;
        FirstAidConfig.hardMode = true;

        PlayerDamageModel model = PlayerDamageModel.create();
        model.HEAD.damage(1.0F, null, false);
        model.hasTutorial = true;

        MessageConfiguration msg = MessageConfiguration.createFromActiveConfig(model);
        ByteBuf buf = Unpooled.buffer();
        msg.toBytes(buf);

        MessageConfiguration decoded = new MessageConfiguration();
        decoded.fromBytes(buf);
        assertEquals(0, buf.readableBytes());

        assertEquals(true, decoded.getExternalHealing().allowNaturalRegeneration);
        assertEquals(false, decoded.getExternalHealing().allowOtherHealingItems);
        assertEquals(0.25D, decoded.getExternalHealing().sleepHealPercentage, 0.0001D);
        assertEquals(1.25D, decoded.getExternalHealing().otherRegenMultiplier, 0.0001D);
        assertEquals(0.25D, decoded.getExternalHealing().naturalRegenMultiplier, 0.0001D);
        assertEquals(15, decoded.getExternalHealing().resistanceReductionPercentPerLevel);

        assertEquals(6, decoded.getDamageSystem().maxHealthHead);
        assertEquals(8, decoded.getDamageSystem().maxHealthBody);
        assertEquals(false, decoded.getDamageSystem().causeDeathBody);
        assertEquals(6, decoded.getInternalHealing().bandage.totalHeals);
        assertEquals(1500, decoded.getInternalHealing().bandage.applyTime);
        assertEquals(5.0D, decoded.getLocationalArmor().headArmorMultiplier, 0.0001D);
        assertEquals(
            FirstAidConfig.ArmorEnchantmentMode.GLOBAL_ENCHANTMENTS,
            decoded.getEnchantmentHandling().armorEnchantmentMode);
        assertEquals(FirstAidConfig.VanillaHealthCalculationMode.MIN_CRITICAL, decoded.getVanillaHealthCalculation());
        assertTrue(decoded.isScaleMaxHealth());
        assertFalse(decoded.isCapMaxHealth());
        assertTrue(decoded.isUseFriendlyRandomDistribution());
        assertTrue(decoded.isHardMode());

        NBTTagCompound outNbt = decoded.getPlayerDamageModel();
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

    // --- Bug #9: Client queues MessageConfiguration model when mc.thePlayer == null ---

    @Test
    public void testBug09_receiveConfigurationBeforeClientPlayerExistsIsQueuedAndApplied() {
        PlayerDamageModel serverModel = PlayerDamageModel.create();
        serverModel.HEAD.damage(1.5F, null, false);
        serverModel.BODY.damage(3.0F, null, false);
        serverModel.hasTutorial = true;

        MessageConfiguration msg = MessageConfiguration.createFromActiveConfig(serverModel);

        FirstAid.activeDamageConfig = null;
        FirstAid.activeHealingConfig = null;

        // Packet arrives BEFORE mc.thePlayer is constructed (player == null)!
        ClientConfigurationHandler.handleReceiveConfiguration(msg, null);

        assertNotNull("activeDamageConfig must be stored when packet arrives", FirstAid.activeDamageConfig);

        World clientWorld = TestHarness.createWorld(true);
        TestHarness.TestClientPlayer clientPlayer = TestHarness.createClientPlayer(clientWorld, "EarlyPacketClient");

        ClientConfigurationHandler.flushPendingConfiguration(clientPlayer);

        AbstractPlayerDamageModel applied = PlayerDataManager.getDamageModel(clientPlayer);
        assertNotNull(applied);
        assertFalse("Queued server model must replace temp model", applied.isTemp);
        assertEquals(2.5F, applied.HEAD.currentHealth, 0.001F);
        assertEquals(3.0F, applied.BODY.currentHealth, 0.001F);
        assertTrue("Queued hasTutorial flag must be applied once mc.thePlayer appears", applied.hasTutorial);
    }
}
