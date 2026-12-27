package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraft.world.World;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import org.junit.Before;
import org.junit.Test;

import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.DataWatcherWrapper;
import ichttt.mods.firstaid.common.DebugDamageCommand;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.DamageablePart;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.network.MessageApplyAbsorption;
import ichttt.mods.firstaid.common.network.MessageApplyHealingItem;
import ichttt.mods.firstaid.common.network.MessageConfiguration;
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;
import ichttt.mods.firstaid.common.potion.FirstAidPotion;
import ichttt.mods.firstaid.common.util.CommonUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * Phase 8B strict parity tests covering:
 * - End portal respawn vs death respawn (Audit #1 High)
 * - In-place ClientProxy.handleSyncDamageModel mutation (Audit #2 High)
 * - Float.isNaN damage event cancellation (Audit #7 Medium)
 * - Dungeon vs Bonus chest loot weights (Audit #8 Medium, v1.0.0 regression)
 * - PlayerDamageModel deprecated applyMorphine(), morphineTicksLeft mirroring, syncAbsorption login preserve (Audit #9
 * Medium)
 * - CommonUtils.killPlayer bypassing DataWatcherWrapper tracking-off (Audit #12 Medium)
 * - DebugDamageCommand name/alias & 0-damage no-op (Audit #24 Low)
 * - MessageConfiguration overrideCount > 256 buffer drain (Audit #25 Low)
 * - resyncTimer when netHandler temporarily null & DamageablePart NaN NBT guard (Audit #26 Low)
 * - Consolidated v1.0.0 regression guard bundle.
 */
public class Parity1122LifecycleNetworkAndRegressionTest {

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
    }

    @Test
    public void testAuditHigh01_endPortalRespawnPreservesInjuriesWhileDeathHealsFull() {
        // 1. End portal return fires PlayerEvent.Clone(wasDeath=false) followed by PlayerRespawnEvent
        TestHarness.TestPlayerMP oldEndPlayer = TestHarness.createServerPlayer(serverWorld, "EndConqueror");
        AbstractPlayerDamageModel oldEndModel = PlayerDataManager.getDamageModel(oldEndPlayer);
        assertNotNull(oldEndModel);
        oldEndModel.HEAD.currentHealth = 2.0F;
        oldEndModel.LEFT_LEG.currentHealth = 1.0F;

        TestHarness.TestPlayerMP newEndPlayer = TestHarness.createServerPlayer(serverWorld, "EndConqueror");
        EventHandler.INSTANCE.onPlayerClone(new PlayerEvent.Clone(newEndPlayer, oldEndPlayer, false));
        EventHandler.INSTANCE.onPlayerRespawn(new PlayerRespawnEvent(newEndPlayer));

        AbstractPlayerDamageModel afterEndModel = PlayerDataManager.getDamageModel(newEndPlayer);
        assertNotNull(afterEndModel);
        assertEquals(
            "Audit #1 (High): Exiting the End portal (wasDeath=false) must NOT heal HEAD back to full",
            2.0F,
            afterEndModel.HEAD.currentHealth,
            0.001F);
        assertEquals(
            "Audit #1 (High): Exiting the End portal (wasDeath=false) must NOT heal LEFT_LEG back to full",
            1.0F,
            afterEndModel.LEFT_LEG.currentHealth,
            0.001F);

        // 2. Real death respawn fires PlayerEvent.Clone(wasDeath=true) followed by PlayerRespawnEvent -> full HP
        TestHarness.TestPlayerMP deadPlayer = TestHarness.createServerPlayer(serverWorld, "RespawnedPlayer");
        AbstractPlayerDamageModel deadModel = PlayerDataManager.getDamageModel(deadPlayer);
        assertNotNull(deadModel);
        deadModel.HEAD.currentHealth = 0.0F;
        deadModel.hasTutorial = true;

        TestHarness.TestPlayerMP rebornPlayer = TestHarness.createServerPlayer(serverWorld, "RespawnedPlayer");
        EventHandler.INSTANCE.onPlayerClone(new PlayerEvent.Clone(rebornPlayer, deadPlayer, true));
        EventHandler.INSTANCE.onPlayerRespawn(new PlayerRespawnEvent(rebornPlayer));

        AbstractPlayerDamageModel rebornModel = PlayerDataManager.getDamageModel(rebornPlayer);
        assertNotNull(rebornModel);
        assertEquals(4.0F, rebornModel.HEAD.currentHealth, 0.001F);
        assertTrue("hasTutorial must survive death respawn", rebornModel.hasTutorial);
    }

    @Test
    public void testAuditHigh02_clientProxyHandleSyncDamageModelUpdatesInPlace() throws IOException {
        Path clientProxy = Paths.get("src/main/java/ichttt/mods/firstaid/ClientProxy.java");
        String src = new String(Files.readAllBytes(clientProxy), StandardCharsets.UTF_8);
        int start = src.indexOf("public void handleSyncDamageModel");
        assertTrue("ClientProxy.handleSyncDamageModel must exist", start >= 0);
        int end = src.indexOf("@Override", start + 1);
        String body = end > start ? src.substring(start, end) : src.substring(start);

        assertFalse(
            "Audit #2 (High): handleSyncDamageModel must update the existing PlayerDamageModel in-place instead of calling PlayerDataManager.setDamageModel(...) (which stales open GuiHealthScreen)",
            body.contains("PlayerDataManager.setDamageModel("));
        assertTrue(
            "Audit #2 (High): handleSyncDamageModel must fetch existing model via PlayerDataManager.getDamageModel(player) and deserializeNBT in-place",
            body.contains("PlayerDataManager.getDamageModel(player)") && body.contains(".deserializeNBT("));
    }

    @Test
    public void testAuditMed07_nanDamageCancelsLivingHurtEvent() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "NaNTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        float before = model.getCurrentHealth();

        LivingHurtEvent nanEvent = TestHarness.createHurtEvent(player, DamageSource.generic, Float.NaN);
        EventHandler.INSTANCE.onLivingHurt(nanEvent);

        assertTrue(
            "Audit #7 (Medium): Float.NaN damage MUST cancel LivingHurtEvent so vanilla never sets player health to NaN",
            nanEvent.isCanceled());
        assertFalse("Model health must never become NaN", Float.isNaN(model.getCurrentHealth()));
        assertTrue(model.getCurrentHealth() <= before);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testAuditMed08_dungeonAndBonusChestLootWeightsMatch1122AndV100() {
        String[] cats = new String[] { ChestGenHooks.BONUS_CHEST, ChestGenHooks.STRONGHOLD_CORRIDOR,
            ChestGenHooks.STRONGHOLD_CROSSING, ChestGenHooks.MINESHAFT_CORRIDOR };
        for (String cat : cats) {
            ArrayList<WeightedRandomChestContent> contents = (ArrayList<WeightedRandomChestContent>) TestHarness
                .getField(ChestGenHooks.class, ChestGenHooks.getInfo(cat), "contents");
            contents.clear();
        }

        FirstAidItems.registerDungeonLoot();

        // 1.12.2 ref1.12.2/EventHandler.java:217-227 & v1.0.0 PARITY_AUDIT.md:152:
        // BONUS_CHEST: bandage=8, plaster=16, morphine=4
        assertEquals(8, findLootWeight(ChestGenHooks.BONUS_CHEST, FirstAidItems.BANDAGE));
        assertEquals(16, findLootWeight(ChestGenHooks.BONUS_CHEST, FirstAidItems.PLASTER));
        assertEquals(4, findLootWeight(ChestGenHooks.BONUS_CHEST, FirstAidItems.MORPHINE));

        // STRONGHOLD_CORRIDOR / STRONGHOLD_CROSSING / MINESHAFT_CORRIDOR: bandage=20, plaster=24, morphine=8
        for (String dungeon : new String[] { ChestGenHooks.STRONGHOLD_CORRIDOR, ChestGenHooks.STRONGHOLD_CROSSING,
            ChestGenHooks.MINESHAFT_CORRIDOR }) {
            assertEquals("Dungeon " + dungeon + " bandage weight", 20, findLootWeight(dungeon, FirstAidItems.BANDAGE));
            assertEquals("Dungeon " + dungeon + " plaster weight", 24, findLootWeight(dungeon, FirstAidItems.PLASTER));
            assertEquals("Dungeon " + dungeon + " morphine weight", 8, findLootWeight(dungeon, FirstAidItems.MORPHINE));
        }
    }

    @SuppressWarnings("unchecked")
    private static int findLootWeight(String category, Item item) {
        ArrayList<WeightedRandomChestContent> contents = (ArrayList<WeightedRandomChestContent>) TestHarness
            .getField(ChestGenHooks.class, ChestGenHooks.getInfo(category), "contents");
        for (WeightedRandomChestContent entry : contents) {
            if (entry.theItemId != null && entry.theItemId.getItem() == item) {
                return entry.itemWeight;
            }
        }
        return -1;
    }

    @Test
    @SuppressWarnings("deprecation")
    public void testAuditMed09_morphineDeprecatedApiMirroringAndSyncAbsorptionLoginPreserve() {
        // (a) Deprecated applyMorphine() must set needsMorphineUpdate so tick() applies FirstAid.MORPHINE potion
        TestHarness.TestPlayerMP p1 = TestHarness.createServerPlayer(serverWorld, "MorphDeprec");
        AbstractPlayerDamageModel m1 = PlayerDataManager.getDamageModel(p1);
        assertNotNull(m1);
        m1.applyMorphine();
        m1.tick(serverWorld, p1);
        assertTrue(
            "Audit #9a (Medium): Deprecated applyMorphine() + tick() must apply FirstAid.MORPHINE potion effect",
            p1.isPotionActive(FirstAid.MORPHINE));

        // (b) applyMorphine(player) + tick() must mirror active potion duration into deprecated getMorphineTicks()
        TestHarness.TestPlayerMP p2 = TestHarness.createServerPlayer(serverWorld, "MorphMirror");
        AbstractPlayerDamageModel m2 = PlayerDataManager.getDamageModel(p2);
        assertNotNull(m2);
        m2.applyMorphine(p2);
        m2.tick(serverWorld, p2);
        assertTrue(
            "Audit #9b (Medium): tick() must mirror active morphine potion duration into getMorphineTicks()",
            m2.getMorphineTicks() > 0);

        // (c) syncAbsorption: fresh NBT (modelAbsorption == 0) onto player with pre-existing vanilla absorption (4F)
        // must NOT wipe player's vanilla absorption to 0F!
        TestHarness.TestPlayerMP p3 = TestHarness.createServerPlayer(serverWorld, "PreAbsorbPlayer");
        p3.setAbsorptionAmount(4.0F);
        AbstractPlayerDamageModel m3 = PlayerDataManager.getDamageModel(p3);
        assertNotNull(m3);
        m3.deserializeNBT(new NBTTagCompound()); // fresh NBT -> modelAbsorption == 0, absorptionLoadedFromNbt = true
        m3.tick(serverWorld, p3);
        assertEquals(
            "Audit #9c (Medium): Pre-existing vanilla absorption must not be wiped to 0 on fresh NBT tick",
            4.0F,
            p3.getAbsorptionAmount(),
            0.001F);
        assertEquals(4.0F, m3.getAbsorption(), 0.001F);
    }

    @Test
    public void testAuditMed12_commonUtilsKillPlayerBypassesDataWatcherTrackingOff() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "KillBypass");
        DataWatcherWrapper.attachIfEnabled(player);
        DataWatcherWrapper wrapper = DataWatcherWrapper.getWrapper(player);
        assertNotNull(wrapper);

        wrapper.toggleTracking(false);
        CommonUtils.killPlayer(player, DamageSource.generic);

        assertEquals(
            "Audit #12 (Medium): CommonUtils.killPlayer must bypass DataWatcherWrapper.toggleTracking(false) via setHealthDirect(0F)",
            0.0F,
            player.getHealth(),
            0.001F);
    }

    @Test
    public void testAuditLow24_debugDamageCommandSupportsDamagePlayerPartAndZeroNoOp() {
        DebugDamageCommand cmd = new DebugDamageCommand();
        List<?> aliases = cmd.getCommandAliases();
        boolean supports1122Name = "damagePlayerPart".equals(cmd.getCommandName())
            || (aliases != null && aliases.contains("damagePlayerPart"));
        assertTrue(
            "Audit #24 (Low): DebugDamageCommand must support 1.12.2/v1.0.0 name 'damagePlayerPart' (either as name or alias)",
            supports1122Name);

        // damage == 0F should be a silent no-op (matching ref1.12.2/DebugDamageCommand.java:111), not throw
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "CmdZero");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        float before = model.HEAD.currentHealth;
        cmd.processCommand(player, new String[] { "HEAD", "0" });
        assertEquals(before, model.HEAD.currentHealth, 0.001F);
    }

    @Test
    public void testAuditLow25_messageConfigurationOverflowCountDrainsBufferCleanly() {
        // Craft a valid MessageConfiguration buffer, then replace overrideCount with 260 (>256 cap) + 260 entries +
        // tail
        PlayerDamageModel model = PlayerDamageModel.create();
        ByteBuf buf = Unpooled.buffer();
        ByteBufUtils.writeTag(buf, model.serializeNBT());
        // 8 maxHealth + 2 causeDeath
        for (int i = 0; i < 8; i++) {
            buf.writeInt(4);
        }
        buf.writeBoolean(true);
        buf.writeBoolean(true);
        // 6 internal healing ints
        for (int i = 0; i < 6; i++) {
            buf.writeInt(10);
        }
        // external healing: 2 bools, 3 doubles, 1 int
        buf.writeBoolean(false);
        buf.writeBoolean(true);
        buf.writeDouble(0.07D);
        buf.writeDouble(0.75D);
        buf.writeDouble(0.5D);
        buf.writeInt(20);
        // 8 locational armor doubles
        for (int i = 0; i < 8; i++) {
            buf.writeDouble(2.0D);
        }
        // enchantment handling: mode byte, mult int, 260 (>256) entries
        buf.writeByte(0);
        buf.writeInt(4);
        buf.writeInt(260);
        for (int i = 0; i < 260; i++) {
            ByteBufUtils.writeUTF8String(buf, "minecraft:feather_falling");
            buf.writeInt(1);
        }
        // tail 6 fields
        buf.writeBoolean(true); // scaleMaxHealth
        buf.writeBoolean(false); // capMaxHealth
        buf.writeByte(FirstAidConfig.VanillaHealthCalculationMode.MIN_CRITICAL.ordinal());
        buf.writeBoolean(true); // useFriendlyRandomDistribution
        buf.writeBoolean(true); // hardMode
        buf.writeBoolean(false); // watchSetHealth

        MessageConfiguration decoded = new MessageConfiguration();
        decoded.fromBytes(buf);

        assertFalse(
            "Phase 9E-2 (Audit 9D 1.4): overrideCount > 256 must be rejected without unbounded wire looping",
            decoded.isValid());
        assertNull(decoded.getDamageSystem());
        assertNull(decoded.getVanillaHealthCalculation());
    }

    @Test
    public void testAuditLow26_resyncTimerAndDamageablePartNaNNbtGuard() {
        // (a) resyncTimer must not silently drop resync if netHandler is null on tick 0
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "NullNetHandler");
        net.minecraft.network.NetHandlerPlayServer savedHandler = player.playerNetServerHandler;
        player.playerNetServerHandler = null;

        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        TestHarness.NETWORK.clear();
        model.scheduleResync();
        for (int i = 0; i < 5; i++) {
            model.tick(serverWorld, player);
        }
        assertTrue(
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .isEmpty());

        player.playerNetServerHandler = savedHandler;
        for (int i = 0; i < 5; i++) {
            model.tick(serverWorld, player);
        }
        assertFalse(
            "Audit #26a (Low): Scheduled resync must still fire once playerNetServerHandler becomes non-null",
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .isEmpty());

        // (b) DamageablePart.deserializeNBT with Float.NaN health must not leave currentHealth as NaN
        DamageablePart part = new DamageablePart(4, true, EnumPlayerPart.HEAD);
        NBTTagCompound corrupt = new NBTTagCompound();
        corrupt.setFloat("health", Float.NaN);
        part.deserializeNBT(corrupt);
        assertFalse(
            "Audit #26b (Low): DamageablePart.deserializeNBT must guard against Float.NaN health",
            Float.isNaN(part.currentHealth));
    }

    // --- Consolidated v1.0.0 Regression Guard Bundle ---

    @Test
    public void testV100RegressionGuardBundle() {
        // 1. Items.string recipes for Bandage & Plaster
        Container dummy = new Container() {

            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return true;
            }
        };
        InventoryCrafting bandageGrid = new InventoryCrafting(dummy, 3, 3);
        bandageGrid.setInventorySlotContents(0, new ItemStack(Items.string));
        bandageGrid.setInventorySlotContents(2, new ItemStack(Items.string));
        bandageGrid.setInventorySlotContents(3, new ItemStack(Blocks.wool, 1, 0));
        bandageGrid.setInventorySlotContents(4, new ItemStack(Blocks.wool, 1, 7));
        bandageGrid.setInventorySlotContents(5, new ItemStack(Blocks.wool, 1, 0));
        bandageGrid.setInventorySlotContents(6, new ItemStack(Items.string));
        bandageGrid.setInventorySlotContents(8, new ItemStack(Items.string));
        ItemStack bandageOut = CraftingManager.getInstance()
            .findMatchingRecipe(bandageGrid, serverWorld);
        assertNotNull(bandageOut);
        assertSame(FirstAidItems.BANDAGE, bandageOut.getItem());

        InventoryCrafting plasterGrid = new InventoryCrafting(dummy, 3, 3);
        plasterGrid.setInventorySlotContents(0, new ItemStack(Items.string));
        plasterGrid.setInventorySlotContents(1, new ItemStack(Items.string));
        plasterGrid.setInventorySlotContents(3, new ItemStack(Blocks.wool, 1, 0));
        plasterGrid.setInventorySlotContents(4, new ItemStack(Blocks.wool, 1, 15));
        ItemStack plasterOut = CraftingManager.getInstance()
            .findMatchingRecipe(plasterGrid, serverWorld);
        assertNotNull(plasterOut);
        assertSame(FirstAidItems.PLASTER, plasterOut.getItem());

        // 2. Last Bandage (stackSize 1 -> 0) survives apply + NBT + MessageSyncDamageModel
        TestHarness.TestPlayerMP healerPlayer = TestHarness.createServerPlayer(serverWorld, "LastBandage");
        AbstractPlayerDamageModel healerModel = PlayerDataManager.getDamageModel(healerPlayer);
        assertNotNull(healerModel);
        healerModel.HEAD.damage(2.0F, healerPlayer, false);
        healerPlayer.inventory.currentItem = 0;
        healerPlayer.inventory.setInventorySlotContents(0, new ItemStack(FirstAidItems.BANDAGE, 1));
        MessageContext ctx = TestHarness.createServerContext(healerPlayer);
        new MessageApplyHealingItem.Handler().onMessage(new MessageApplyHealingItem(EnumPlayerPart.HEAD), ctx);
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        assertNotNull(healerModel.HEAD.activeHealer);
        assertNotNull(healerModel.HEAD.activeHealer.stack);
        assertTrue(healerModel.HEAD.activeHealer.stack.stackSize >= 1);
        PlayerDamageModel restored = PlayerDamageModel.create();
        restored.deserializeNBT(healerModel.serializeNBT());
        assertNotNull(restored.HEAD.activeHealer);
        assertSame(FirstAidItems.BANDAGE, restored.HEAD.activeHealer.stack.getItem());

        // 3. deserializeNBT with empty/missing keys preserves default HP (does not zero)
        PlayerDamageModel safeModel = PlayerDamageModel.create();
        safeModel.deserializeNBT(new NBTTagCompound());
        assertEquals(34.0F, safeModel.getCurrentHealth(), 0.001F);
        assertFalse(safeModel.isDead(healerPlayer));

        // 4. syncAbsorption clamps over-cap absorption without packet spam loop
        TestHarness.TestPlayerMP absPlayer = TestHarness.createServerPlayer(serverWorld, "AbsorbCap");
        AbstractPlayerDamageModel absModel = PlayerDataManager.getDamageModel(absPlayer);
        assertNotNull(absModel);
        TestHarness.NETWORK.clear();
        absPlayer.setAbsorptionAmount(50.0F);
        absModel.tick(serverWorld, absPlayer);
        assertEquals(32.0F, absPlayer.getAbsorptionAmount(), 0.001F);
        assertEquals(
            1,
            TestHarness.NETWORK.getSentOfType(MessageApplyAbsorption.class)
                .size());
        absModel.tick(serverWorld, absPlayer);
        absModel.tick(serverWorld, absPlayer);
        assertEquals(
            1,
            TestHarness.NETWORK.getSentOfType(MessageApplyAbsorption.class)
                .size());

        // 5. Float.NaN guards on DamageablePart heal / damage / setAbsorption
        DamageablePart p = new DamageablePart(4, true, EnumPlayerPart.HEAD);
        p.damage(Float.NaN, null, false);
        p.heal(Float.NaN, null, false);
        p.setAbsorption(Float.NaN);
        assertEquals(4.0F, p.currentHealth, 0.001F);
        assertEquals(0.0F, p.getAbsorption(), 0.001F);
    }
}
