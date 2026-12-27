package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import org.junit.Before;
import org.junit.Test;

import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.damagesystem.PartHealer;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.network.MessageApplyAbsorption;
import ichttt.mods.firstaid.common.network.MessageApplyHealingItem;
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class CriticalAndHighRegressionTest {

    private World serverWorld;

    @Before
    public void setUp() {
        TestHarness.resetState();
        serverWorld = TestHarness.createWorld(false);
    }

    private static InventoryCrafting createGrid() {
        Container dummy = new Container() {

            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return true;
            }
        };
        return new InventoryCrafting(dummy, 3, 3);
    }

    // --- Bug #1: Bandage & Plaster crafting recipes must work with vanilla Items.string ---

    @Test
    public void testBug01_bandageRecipeMatchesVanillaStringAndWool() {
        InventoryCrafting grid = createGrid();
        // S S
        // WWW
        // S S
        grid.setInventorySlotContents(0, new ItemStack(Items.string));
        grid.setInventorySlotContents(2, new ItemStack(Items.string));
        grid.setInventorySlotContents(3, new ItemStack(Blocks.wool, 1, 0));
        grid.setInventorySlotContents(4, new ItemStack(Blocks.wool, 1, 14));
        grid.setInventorySlotContents(5, new ItemStack(Blocks.wool, 1, 0));
        grid.setInventorySlotContents(6, new ItemStack(Items.string));
        grid.setInventorySlotContents(8, new ItemStack(Items.string));

        ItemStack result = CraftingManager.getInstance()
            .findMatchingRecipe(grid, serverWorld);
        assertNotNull("Bandage recipe must match vanilla Items.string + wool on 1.7.10", result);
        assertSame(FirstAidItems.BANDAGE, result.getItem());
    }

    @Test
    public void testBug01_plasterRecipeMatchesVanillaStringAndWool() {
        InventoryCrafting grid = createGrid();
        // SS
        // WW
        grid.setInventorySlotContents(0, new ItemStack(Items.string));
        grid.setInventorySlotContents(1, new ItemStack(Items.string));
        grid.setInventorySlotContents(3, new ItemStack(Blocks.wool, 1, 0));
        grid.setInventorySlotContents(4, new ItemStack(Blocks.wool, 1, 4));

        ItemStack result = CraftingManager.getInstance()
            .findMatchingRecipe(grid, serverWorld);
        assertNotNull("Plaster recipe must match vanilla Items.string + wool on 1.7.10", result);
        assertSame(FirstAidItems.PLASTER, result.getItem());
    }

    @Test
    public void testBug01_morphineRecipeMatchesVanillaIngredients() {
        InventoryCrafting grid = createGrid();
        grid.setInventorySlotContents(0, new ItemStack(Items.glass_bottle));
        grid.setInventorySlotContents(1, new ItemStack(Items.fermented_spider_eye));
        grid.setInventorySlotContents(2, new ItemStack(Items.fermented_spider_eye));

        ItemStack result = CraftingManager.getInstance()
            .findMatchingRecipe(grid, serverWorld);
        assertNotNull("Morphine recipe must match glass_bottle + 2x fermented_spider_eye", result);
        assertSame(FirstAidItems.MORPHINE, result.getItem());
    }

    // --- Bug #2: Last Bandage / Plaster (stackSize == 1 -> 0) must not corrupt PartHealer.stack ---

    @Test
    public void testBug02_lastBandageSurvivesApplyNbtAndResync() {
        assertLastHealingItemSurvives(FirstAidItems.BANDAGE, 18 * 20, 4);
    }

    @Test
    public void testBug02_lastPlasterSurvivesApplyNbtAndResync() {
        assertLastHealingItemSurvives(FirstAidItems.PLASTER, 22 * 20, 2);
    }

    @Test
    public void testBug02_partHealerRetainsIndependentCopyWithPositiveStackSize() {
        ItemStack stack = new ItemStack(FirstAidItems.BANDAGE, 1);
        PartHealer healer = new PartHealer(18 * 20, 4, stack);
        stack.stackSize = 0;

        assertNotNull("PartHealer.stack must not be null", healer.stack);
        assertNotSame("PartHealer must hold a defensive copy, not the live inventory stack", stack, healer.stack);
        assertTrue(
            "PartHealer.stack.stackSize must remain >= 1 when original stack is consumed",
            healer.stack.stackSize >= 1);
    }

    private void assertLastHealingItemSurvives(net.minecraft.item.Item healingItem, int expectedTicks,
        int expectedMaxHeal) {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "HealerTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        model.HEAD.damage(2.0F, player, false);

        ItemStack heldStack = new ItemStack(healingItem, 1);
        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, heldStack);

        MessageContext ctx = TestHarness.createServerContext(player);
        new MessageApplyHealingItem.Handler().onMessage(new MessageApplyHealingItem(EnumPlayerPart.HEAD), ctx);
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));

        AbstractPartHealer active = model.HEAD.activeHealer;
        assertNotNull("activeHealer must be attached to HEAD", active);
        assertNotNull("activeHealer.stack must not be null", active.stack);
        assertTrue(
            "Using the last healing item must NOT reduce activeHealer.stack.stackSize to 0",
            active.stack.stackSize >= 1);

        // Verify NBT round-trip survival
        NBTTagCompound saved = model.serializeNBT();
        PlayerDamageModel reloaded = PlayerDamageModel.create();
        reloaded.deserializeNBT(saved);
        assertNotNull("activeHealer must survive serializeNBT -> deserializeNBT", reloaded.HEAD.activeHealer);
        assertEquals(expectedTicks, reloaded.HEAD.activeHealer.ticksPerHeal);
        assertEquals(expectedMaxHeal, reloaded.HEAD.activeHealer.maxHeal);
        assertSame(healingItem, reloaded.HEAD.activeHealer.stack.getItem());
        assertTrue(reloaded.HEAD.activeHealer.stack.stackSize >= 1);

        // Verify MessageSyncDamageModel wire round-trip survival
        List<MessageSyncDamageModel> resyncPackets = TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class);
        assertFalse("Server must send MessageSyncDamageModel after applying healing item", resyncPackets.isEmpty());
        MessageSyncDamageModel sent = resyncPackets.get(resyncPackets.size() - 1);
        ByteBuf buf = Unpooled.buffer();
        sent.toBytes(buf);
        MessageSyncDamageModel decoded = new MessageSyncDamageModel();
        decoded.fromBytes(buf);
        assertEquals(0, buf.readableBytes());

        NBTTagCompound resyncNbt = decoded.getPlayerDamageModel();
        PlayerDamageModel clientModel = PlayerDamageModel.create();
        clientModel.deserializeNBT(resyncNbt);
        assertNotNull("activeHealer must survive MessageSyncDamageModel round-trip", clientModel.HEAD.activeHealer);
        assertEquals(expectedMaxHeal, clientModel.HEAD.activeHealer.maxHeal);
    }

    // --- Bug #3: "drown", "inWall", "suffocate" must use RandomDamageDistribution.ANY_NOKILL ---

    @Test
    public void testBug03_drownInWallSuffocateUseAnyNoKill() {
        IDamageDistribution drownDist = FirstAidRegistryImpl.INSTANCE.getDamageDistribution(DamageSource.drown);
        IDamageDistribution inWallDist = FirstAidRegistryImpl.INSTANCE.getDamageDistribution(DamageSource.inWall);
        IDamageDistribution suffocateDist = FirstAidRegistryImpl.INSTANCE
            .getDamageDistribution(new DamageSource("suffocate"));

        assertSame(
            "drown must use RandomDamageDistribution.ANY_NOKILL (1.11.2 parity)",
            RandomDamageDistribution.ANY_NOKILL,
            drownDist);
        assertSame(
            "inWall must use RandomDamageDistribution.ANY_NOKILL (1.11.2 parity)",
            RandomDamageDistribution.ANY_NOKILL,
            inWallDist);
        assertSame(
            "suffocate must use RandomDamageDistribution.ANY_NOKILL like inWall",
            RandomDamageDistribution.ANY_NOKILL,
            suffocateDist);
    }

    @Test
    public void testBug03_drowningDoesNotKillInFirstTwoTicksWhileLimbsHaveHealth() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "Diver");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        // 2 ticks of 2.0F drown damage (4.0F total) must NEVER kill a full-health player (34 total HP)
        for (int i = 0; i < 2; i++) {
            LivingHurtEvent event = TestHarness.createHurtEvent(player, DamageSource.drown, 2.0F);
            EventHandler.INSTANCE.onLivingHurt(event);
        }
        assertFalse("Player must not die after 2 drown ticks while limbs still have health", model.isDead(player));
        assertTrue(
            "HEAD must be protected at >= 1F by ANY_NOKILL while limbs have health",
            model.HEAD.currentHealth >= 1.0F);
        assertTrue(
            "BODY must be protected at >= 1F by ANY_NOKILL while limbs have health",
            model.BODY.currentHealth >= 1.0F);

        // Even 8 more ticks (total 20F < 32F non-lethal pool) must not kill
        for (int i = 0; i < 8; i++) {
            LivingHurtEvent event = TestHarness.createHurtEvent(player, DamageSource.drown, 2.0F);
            EventHandler.INSTANCE.onLivingHurt(event);
        }
        assertFalse("Player must survive 20F total drowning damage while limbs absorb damage", model.isDead(player));
    }

    // --- Bug #4: outOfWorld normal Void damage vs /kill (>= 3.4028235E37F) ---

    @Test
    public void testBug04_outOfWorldNormalVoidDamageDistributesNormallyNotInstantKill() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "VoidWalker");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        float initialTotal = model.getCurrentHealth();

        LivingHurtEvent event = TestHarness.createHurtEvent(player, DamageSource.outOfWorld, 4.0F);
        EventHandler.INSTANCE.onLivingHurt(event);

        assertTrue("Event must be handled and canceled by FirstAid", event.isCanceled());
        assertEquals(
            "Normal 4F Void damage must reduce total health by 4F, not wipe all 8 parts to 0F",
            initialTotal - 4.0F,
            model.getCurrentHealth(),
            0.001F);
        int zeroParts = 0;
        for (AbstractDamageablePart part : model) {
            if (part.currentHealth <= 0F) {
                zeroParts++;
            }
        }
        assertTrue("Normal 4F Void damage must NOT zero all 8 parts (found " + zeroParts + " zeroed)", zeroParts < 8);
    }

    @Test
    public void testBug04_killCommandAmountZeroesAllEightPartsAndKillsImmediately() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "KillTarget");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        model.setAbsorption(8.0F);

        LivingHurtEvent event = TestHarness.createHurtEvent(player, DamageSource.outOfWorld, Float.MAX_VALUE);
        EventHandler.INSTANCE.onLivingHurt(event);

        assertTrue(event.isCanceled());
        for (AbstractDamageablePart part : model) {
            assertEquals("Part " + part.part + " must be 0F on /kill", 0.0F, part.currentHealth, 0.0001F);
            assertEquals("Part " + part.part + " absorption must be 0F on /kill", 0.0F, part.getAbsorption(), 0.0001F);
        }
        assertTrue(model.isDead(player));
        assertEquals(0.0F, player.getHealth(), 0.0001F);
    }

    @Test
    public void testBug04_threshold34028235E37ZeroesAllParts() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "KillThresholdTarget");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        LivingHurtEvent event = TestHarness.createHurtEvent(player, DamageSource.outOfWorld, 3.4028235E37F);
        EventHandler.INSTANCE.onLivingHurt(event);

        assertTrue(event.isCanceled());
        assertEquals(0.0F, model.getCurrentHealth(), 0.0001F);
        assertTrue(model.isDead(player));
    }

    // --- Bug #5: syncAbsorption cap loop / packet spam & dimension-change wipe ---

    @Test
    public void testBug05_overCapAbsorptionClampsVanillaPlayerAndDoesNotRefillOrSpamPackets() {
        FirstAid.capMaxHealth = true; // max 4F/part = 32F total
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "AbsorptionTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        // Vanilla absorption exceeds 32F model cap
        player.setAbsorptionAmount(40.0F);
        TestHarness.NETWORK.clear();

        // Tick 1: sync vanilla -> model (clamped to 32F) and clamp player's vanilla absorption back to 32F
        model.tick(serverWorld, player);
        assertEquals("Model absorption must be capped at 32F", 32.0F, model.getAbsorption(), 0.001F);
        assertEquals(
            "Vanilla player absorption must be clamped back to 32F so subsequent ticks do not loop",
            32.0F,
            player.getAbsorptionAmount(),
            0.001F);

        // Damage HEAD absorption by 4F -> model absorption drops to 28F
        model.HEAD.damage(4.0F, player, false);
        assertEquals(28.0F, model.getAbsorption(), 0.001F);
        TestHarness.NETWORK.clear();

        // Tick 2: must NOT refill model back to 32F, and must sync player down to 28F
        model.tick(serverWorld, player);
        assertEquals(
            "Absorption must NOT infinitely refill back to 32F after taking damage",
            28.0F,
            model.getAbsorption(),
            0.001F);
        assertEquals(28.0F, player.getAbsorptionAmount(), 0.001F);

        // Ticks 3..5: steady state must NOT spam MessageApplyAbsorption
        TestHarness.NETWORK.clear();
        for (int i = 0; i < 3; i++) {
            model.tick(serverWorld, player);
        }
        List<MessageApplyAbsorption> spammed = TestHarness.NETWORK.getSentOfType(MessageApplyAbsorption.class);
        assertEquals("Steady-state ticks must not spam MessageApplyAbsorption packets", 0, spammed.size());
    }

    @Test
    public void testBug05_savedAbsorptionSurvivesFirstTickAfterDeserializeOrDimensionChange() {
        TestHarness.TestPlayerMP oldPlayer = TestHarness.createServerPlayer(serverWorld, "DimTraveler");
        AbstractPlayerDamageModel oldModel = PlayerDataManager.getDamageModel(oldPlayer);
        assertNotNull(oldModel);
        oldModel.setAbsorption(8.0F);
        NBTTagCompound saved = oldModel.serializeNBT();

        // New player after dimension clone has vanilla absorption = 0F initially
        TestHarness.TestPlayerMP newPlayer = TestHarness.createServerPlayer(serverWorld, "DimTraveler");
        assertEquals(0.0F, newPlayer.getAbsorptionAmount(), 0.001F);
        AbstractPlayerDamageModel newModel = PlayerDataManager.getDamageModel(newPlayer);
        assertNotNull(newModel);
        newModel.deserializeNBT(saved);
        assertEquals(8.0F, newModel.getAbsorption(), 0.001F);

        // Tick 1 MUST preserve the saved 8F absorption and sync it to vanilla player (NOT wipe to 0F!)
        newModel.tick(serverWorld, newPlayer);
        assertEquals(
            "First tick after deserializeNBT / dimension change must NOT wipe saved absorption to 0F",
            8.0F,
            newModel.getAbsorption(),
            0.001F);
        assertEquals(8.0F, newPlayer.getAbsorptionAmount(), 0.001F);
    }

    // --- Bug #6: deserializeNBT with empty or partial NBT must not zero missing parts ---

    @Test
    public void testBug06_deserializeEmptyNbtDoesNotZeroHealthOrCauseDeathLoop() {
        PlayerDamageModel model = PlayerDamageModel.create();
        float fullHealth = model.getCurrentHealth();

        model.deserializeNBT(new NBTTagCompound());

        assertFalse("Empty NBT must NOT put player into a death state", model.isDead(null));
        assertEquals("Empty NBT must retain default HEAD health", 4.0F, model.HEAD.currentHealth, 0.001F);
        assertEquals("Empty NBT must retain default BODY health", 6.0F, model.BODY.currentHealth, 0.001F);
        assertEquals("Empty NBT must retain full total health", fullHealth, model.getCurrentHealth(), 0.001F);
    }

    @Test
    public void testBug06_deserializePartialNbtPreservesMissingPartsHealth() {
        PlayerDamageModel model = PlayerDamageModel.create();

        NBTTagCompound partial = new NBTTagCompound();
        NBTTagCompound headTag = new NBTTagCompound();
        headTag.setFloat("health", 2.0F);
        partial.setTag("head", headTag);

        model.deserializeNBT(partial);

        assertEquals("Present 'head' key must be loaded", 2.0F, model.HEAD.currentHealth, 0.001F);
        assertEquals("Missing 'body' key must NOT be zeroed", 6.0F, model.BODY.currentHealth, 0.001F);
        assertEquals("Missing 'leftArm' key must NOT be zeroed", 4.0F, model.LEFT_ARM.currentHealth, 0.001F);
        assertEquals("Missing 'rightFoot' key must NOT be zeroed", 4.0F, model.RIGHT_FOOT.currentHealth, 0.001F);
        assertFalse("Partial NBT with alive head and missing body must NOT be dead", model.isDead(null));
    }
}
