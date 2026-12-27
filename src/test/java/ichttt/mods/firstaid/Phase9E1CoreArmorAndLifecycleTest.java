package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.stats.StatList;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.common.ISpecialArmor;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import org.junit.Before;
import org.junit.Test;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.DataWatcherWrapper;
import ichttt.mods.firstaid.common.DebugDamageCommand;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.StandardDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;
import ichttt.mods.firstaid.common.potion.FirstAidPotion;
import ichttt.mods.firstaid.common.potion.PotionPoisonPatched;
import ichttt.mods.firstaid.common.util.ArmorUtils;
import ichttt.mods.firstaid.common.util.CommonUtils;

/**
 * Behavioral regression tests for Phase 9E-1 (Core Mechanics, Armor & Server Lifecycle).
 */
public class Phase9E1CoreArmorAndLifecycleTest {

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

    // 1. CommonUtils.killPlayer: triggerOnDeath true for DataWatcherWrapper & DebugDamageCommand, false for
    // EventHandler.onLivingHurt; never double-calls onDeath.
    @Test
    public void test01_killPlayerTriggersOnDeathOutsideAttackEntityFromOnceOnly() {
        // (a) DataWatcherWrapper lethal setHealth decrease triggers onDeath exactly once
        TestHarness.TestPlayerMP dwPlayer = TestHarness.createServerPlayer(serverWorld, "DWLethal");
        DataWatcherWrapper.attachIfEnabled(dwPlayer);
        AbstractPlayerDamageModel dwModel = PlayerDataManager.getDamageModel(dwPlayer);
        assertNotNull(dwModel);
        for (AbstractDamageablePart part : dwModel) {
            part.currentHealth = 0.5F;
        }
        dwPlayer.setHealth(1.0F); // -19F damage -> lethal via DataWatcherWrapper
        assertEquals(0.0F, dwPlayer.getHealth(), 0.001F);
        assertEquals("DataWatcherWrapper lethal damage must trigger onDeath once", 1, dwPlayer.deathCalls);
        assertSame(DamageSource.magic, dwPlayer.lastDeathSource);

        // (b) DebugDamageCommand single-part lethal kill triggers onDeath once
        TestHarness.TestPlayerMP cmdSingle = TestHarness.createServerPlayer(serverWorld, "CmdSingle");
        DebugDamageCommand cmd = new DebugDamageCommand();
        cmd.processCommand(cmdSingle, new String[] { "HEAD", "10", "false" });
        assertEquals(0.0F, cmdSingle.getHealth(), 0.001F);
        assertEquals("DebugDamageCommand HEAD lethal damage must trigger onDeath once", 1, cmdSingle.deathCalls);
        assertSame(DamageSource.outOfWorld, cmdSingle.lastDeathSource);

        // (c) DebugDamageCommand ALL lethal kill must trigger onDeath ONCE (never 8x item dupe!)
        TestHarness.TestPlayerMP cmdAll = TestHarness.createServerPlayer(serverWorld, "CmdAll");
        cmd.processCommand(cmdAll, new String[] { "ALL", "10", "false" });
        assertEquals(0.0F, cmdAll.getHealth(), 0.001F);
        assertEquals("DebugDamageCommand ALL lethal damage must trigger onDeath only ONCE", 1, cmdAll.deathCalls);

        // (d) EventHandler.onLivingHurt (both normal lethal & /kill) must NOT directly call onDeath
        TestHarness.TestPlayerMP hurtLethal = TestHarness.createServerPlayer(serverWorld, "HurtLethal");
        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(hurtLethal, DamageSource.anvil, 20.0F));
        assertEquals(0.0F, hurtLethal.getHealth(), 0.001F);
        assertEquals("onLivingHurt must leave onDeath to EntityLivingBase.attackEntityFrom", 0, hurtLethal.deathCalls);

        TestHarness.TestPlayerMP killCmdPlayer = TestHarness.createServerPlayer(serverWorld, "KillCmd");
        EventHandler.INSTANCE
            .onLivingHurt(TestHarness.createHurtEvent(killCmdPlayer, DamageSource.outOfWorld, Float.MAX_VALUE));
        assertEquals(0.0F, killCmdPlayer.getHealth(), 0.001F);
        assertEquals("onLivingHurt /kill must leave onDeath to attackEntityFrom", 0, killCmdPlayer.deathCalls);

        // (e) CommonUtils.killPlayer(player, null, true) falls back to DamageSource.generic and ignores repeat call
        TestHarness.TestPlayerMP directPlayer = TestHarness.createServerPlayer(serverWorld, "DirectKill");
        CommonUtils.killPlayer(directPlayer, null, true);
        assertEquals(0.0F, directPlayer.getHealth(), 0.001F);
        assertEquals(1, directPlayer.deathCalls);
        assertSame(DamageSource.generic, directPlayer.lastDeathSource);
        CommonUtils.killPlayer(directPlayer, DamageSource.magic, true);
        assertEquals(
            "Second killPlayer call on 0-HP player must not double-trigger onDeath",
            1,
            directPlayer.deathCalls);
    }

    // 2. ArmorUtils.applyArmor: ISpecialArmor handles unblockable, 1.0D cap, AbsorbMax / 25.0D, NaN/Inf guards
    @Test
    public void test02_specialArmorUnblockableCapUnitsAndNonFiniteGuards() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "SpecialArmorTester");

        // ISpecialArmor runs for unblockable damage (fall / magic)
        ItemStack quantumBoots = new ItemStack(new TestSpecialArmor(1.0D, Integer.MAX_VALUE));
        float fallRem = ArmorUtils
            .applyArmor(player, quantumBoots, DamageSource.fall, 12.0D, EnumPlayerPart.ARMOR_SLOT_BOOTS);
        assertEquals("ISpecialArmor must absorb unblockable fall damage up to 100%", 0.0F, fallRem, 0.001F);

        float magicRem = ArmorUtils
            .applyArmor(player, quantumBoots, DamageSource.magic, 8.0D, EnumPlayerPart.ARMOR_SLOT_BOOTS);
        assertEquals("ISpecialArmor must absorb unblockable magic damage up to 100%", 0.0F, magicRem, 0.001F);

        // Vanilla ItemArmor must still skip unblockable damage
        ItemStack diamondBoots = new ItemStack(Items.diamond_boots);
        assertEquals(
            12.0F,
            ArmorUtils.applyArmor(player, diamondBoots, DamageSource.fall, 12.0D, EnumPlayerPart.ARMOR_SLOT_BOOTS),
            0.001F);
        assertEquals("Vanilla boots must not take wear on unblockable fall damage", 0, diamondBoots.getItemDamage());

        // AbsorbMax uses 1/25 units: AbsorbMax=75 -> 3.0D max absorb
        ItemStack cappedArmor = new ItemStack(new TestSpecialArmor(1.0D, 75));
        assertEquals(
            7.0F,
            ArmorUtils
                .applyArmor(player, cappedArmor, new DamageSource("mob"), 10.0D, EnumPlayerPart.ARMOR_SLOT_HELMET),
            0.001F);

        // NaN / Infinity AbsorbRatio and non-positive AbsorbMax must never corrupt damage to NaN
        for (double badRatio : new double[] { Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY }) {
            ItemStack badArmor = new ItemStack(new TestSpecialArmor(badRatio, Integer.MAX_VALUE));
            float rem = ArmorUtils
                .applyArmor(player, badArmor, new DamageSource("mob"), 10.0D, EnumPlayerPart.ARMOR_SLOT_CHESTPLATE);
            assertFalse("Damage must never become NaN", Float.isNaN(rem));
            assertEquals(10.0F, rem, 0.001F);
        }
        ItemStack zeroMaxArmor = new ItemStack(new TestSpecialArmor(1.0D, 0));
        assertEquals(
            10.0F,
            ArmorUtils
                .applyArmor(player, zeroMaxArmor, new DamageSource("mob"), 10.0D, EnumPlayerPart.ARMOR_SLOT_CHESTPLATE),
            0.001F);
    }

    // 3. ArmorUtils.calculateEnchantmentModifierLocal: 1.7.10 [0.5, 1.0] EPF randomization & null-player fallback
    @Test
    public void test03_localEnchantmentApplies1710RandomEpfAndNullPlayerFallback() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "EpfTester");
        FirstAidConfig.enchantmentHandling.armorEnchantmentMode = FirstAidConfig.ArmorEnchantmentMode.LOCAL_ENCHANTMENTS;
        FirstAidConfig.enchantmentHandling.enchantmentMultiplier = 4;
        FirstAid.initServerConfig();

        ItemStack protHelm = new ItemStack(Items.diamond_helmet);
        protHelm.addEnchantment(Enchantment.protection, 4); // raw = 5, * 4 = 20 -> k in [10, 20] -> dmg in [2.0, 6.0]
        Set<Integer> distinctScaled = new HashSet<Integer>();
        for (int i = 0; i < 40; i++) {
            float dmg = ArmorUtils.applyEnchantmentModifiers(player, protHelm, DamageSource.generic, 10.0F);
            assertTrue("Expected Prot IV dmg in [2.0, 6.0], got " + dmg, dmg >= 2.0F - 0.001F && dmg <= 6.0F + 0.001F);
            distinctScaled.add(Integer.valueOf(Math.round(dmg * 100F)));
        }
        assertTrue(
            "1.7.10 local EPF randomization must produce multiple distinct values (saw " + distinctScaled + ")",
            distinctScaled.size() > 1);

        // Null player fallback uses FALLBACK_RANDOM cleanly without NPE
        for (int i = 0; i < 20; i++) {
            float dmgNull = ArmorUtils.applyEnchantmentModifiers(null, protHelm, DamageSource.generic, 10.0F);
            assertTrue(
                "Null-player Prot IV dmg must stay in [2.0, 6.0]",
                dmgNull >= 2.0F - 0.001F && dmgNull <= 6.0F + 0.001F);
        }

        // Over-25 EPF cap: Feather Falling IV (18) with override=4 -> 72 -> capped at 25 -> k in [13, 25] -> cap 20
        // So damage must stay in [2.0, 4.8]
        FirstAidConfig.enchantmentHandling.overrideEntries.multiplierOverride = new int[] { 4 };
        FirstAid.initServerConfig();
        ItemStack ffBoots = new ItemStack(Items.diamond_boots);
        ffBoots.addEnchantment(Enchantment.featherFalling, 4);
        for (int i = 0; i < 30; i++) {
            float dmg = ArmorUtils.applyEnchantmentModifiers(player, ffBoots, DamageSource.fall, 10.0F);
            assertTrue(
                "Capped-25 EPF dmg must stay in [2.0, 4.8], got " + dmg,
                dmg >= 2.0F - 0.001F && dmg <= 4.8F + 0.001F);
        }
    }

    // 4. Sword blocking 1.7.10, StatList.damageTakenStat no double-count, and no clearPlayer on LivingDeathEvent
    @Test
    public void test04_swordBlockingStatListNoDoubleCountAndLivingDeathPreservesModel() {
        // (a) Sword blocking halves blockable damage with (1 + dmg) * 0.5
        TestHarness.TestPlayerMP blocker = TestHarness.createServerPlayer(serverWorld, "Blocker");
        AbstractPlayerDamageModel blockModel = PlayerDataManager.getDamageModel(blocker);
        assertNotNull(blockModel);
        blocker.setItemInUse(new ItemStack(Items.diamond_sword), 72000);
        assertTrue("Player using sword must report isBlocking() == true", blocker.isBlocking());

        float beforeBlock = blockModel.getCurrentHealth();
        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(blocker, new DamageSource("mob"), 5.0F));
        assertEquals(
            "Sword blocking 5.0F blockable damage must deal (1 + 5) * 0.5 = 3.0F",
            beforeBlock - 3.0F,
            blockModel.getCurrentHealth(),
            0.001F);

        // Unblockable damage ignores sword blocking
        float beforeUnblock = blockModel.getCurrentHealth();
        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(blocker, DamageSource.fall, 5.0F));
        assertEquals(
            "Sword blocking must NOT reduce unblockable fall damage",
            beforeUnblock - 5.0F,
            blockModel.getCurrentHealth(),
            0.001F);

        // (b) StatList.damageTakenStat: EventHandler.onLivingHurt passes addStat=false (no double count),
        // while PotionPoisonPatched and DataWatcherWrapper keep addStat=true
        assertNull(
            "EventHandler.onLivingHurt must NOT add StatList.damageTakenStat (vanilla attackEntityFrom already adds it)",
            blocker.statsAdded.get(StatList.damageTakenStat));

        TestHarness.TestPlayerMP poisonPlayer = TestHarness.createServerPlayer(serverWorld, "PoisonStat");
        Potion.potionTypes[Potion.poison.id].performEffect(poisonPlayer, 0);
        Integer poisonStat = poisonPlayer.statsAdded.get(StatList.damageTakenStat);
        assertNotNull("PotionPoisonPatched must still add StatList.damageTakenStat", poisonStat);
        assertTrue(poisonStat.intValue() > 0);

        TestHarness.TestPlayerMP dwPlayer = TestHarness.createServerPlayer(serverWorld, "DWStat");
        DataWatcherWrapper.attachIfEnabled(dwPlayer);
        FirstAid.useFriendlyRandomDistribution = true;
        dwPlayer.setHealth(16.0F);
        Integer dwStat = dwPlayer.statsAdded.get(StatList.damageTakenStat);
        assertNotNull("DataWatcherWrapper must still add StatList.damageTakenStat", dwStat);
        assertTrue(dwStat.intValue() > 0);

        // (c) LivingDeathEvent must NOT clear/reset the player's damage model before Clone(wasDeath=true)
        TestHarness.TestPlayerMP dyingPlayer = TestHarness.createServerPlayer(serverWorld, "DyingPlayer");
        AbstractPlayerDamageModel dyingModel = PlayerDataManager.getDamageModel(dyingPlayer);
        assertNotNull(dyingModel);
        dyingModel.HEAD.currentHealth = 0.0F;
        dyingModel.BODY.currentHealth = 2.0F;

        for (Method m : EventHandler.class.getDeclaredMethods()) {
            if (m.isAnnotationPresent(SubscribeEvent.class) && m.getParameterTypes().length == 1) {
                assertFalse(
                    "EventHandler must not subscribe to LivingDeathEvent to prematurely clear damageModel",
                    LivingDeathEvent.class.isAssignableFrom(m.getParameterTypes()[0]));
            }
        }
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(dyingPlayer, DamageSource.generic));

        AbstractPlayerDamageModel afterDeathEvent = PlayerDataManager.getDamageModel(dyingPlayer);
        assertSame(dyingModel, afterDeathEvent);
        assertEquals(
            "LivingDeathEvent must NOT reset HEAD to full HP",
            0.0F,
            afterDeathEvent.HEAD.currentHealth,
            0.001F);
        assertEquals(
            "LivingDeathEvent must NOT reset BODY to full HP",
            2.0F,
            afterDeathEvent.BODY.currentHealth,
            0.001F);

        // Reset occurs only at PlayerEvent.Clone(wasDeath=true)
        TestHarness.TestPlayerMP respawned = TestHarness.createServerPlayer(serverWorld, "DyingPlayer");
        EventHandler.INSTANCE.onPlayerClone(new PlayerEvent.Clone(respawned, dyingPlayer, true));
        AbstractPlayerDamageModel clonedModel = PlayerDataManager.getDamageModel(respawned);
        assertNotNull(clonedModel);
        assertEquals(4.0F, clonedModel.HEAD.currentHealth, 0.001F);
        assertEquals(6.0F, clonedModel.BODY.currentHealth, 0.001F);
    }

    // 5. Static mappings for "hotFloor" and "cramming"
    @Test
    public void test05_hotFloorAndCrammingMappings() {
        IDamageDistribution hotFloor = FirstAidRegistryImpl.INSTANCE
            .getDamageDistributionForSource(new DamageSource("hotFloor"));
        assertTrue("hotFloor must map to StandardDamageDistribution", hotFloor instanceof StandardDamageDistribution);
        TestHarness.TestPlayerMP p = TestHarness.createServerPlayer(serverWorld, "MagmaWalker");
        AbstractPlayerDamageModel m = PlayerDataManager.getDamageModel(p);
        assertNotNull(m);
        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(p, new DamageSource("hotFloor"), 9.0F));
        assertEquals(0.0F, m.LEFT_FOOT.currentHealth, 0.001F);
        assertEquals(0.0F, m.RIGHT_FOOT.currentHealth, 0.001F);
        assertEquals(7.0F, m.LEFT_LEG.currentHealth + m.RIGHT_LEG.currentHealth, 0.001F);

        assertSame(
            "cramming must map to RandomDamageDistribution.ANY_NOKILL",
            RandomDamageDistribution.ANY_NOKILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(new DamageSource("cramming")));
    }

    // 6. PlayerDataManager.tutorialDone removed on logout
    @Test
    public void test06_tutorialDoneRemovedOnPlayerLogout() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "LeakFreePlayer");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        model.hasTutorial = true;

        EventHandler.INSTANCE.onPlayerLoggedIn(new PlayerLoggedInEvent(player));
        assertTrue(PlayerDataManager.tutorialDone.contains("LeakFreePlayer"));

        EventHandler.INSTANCE.onPlayerLoggedOut(new PlayerLoggedOutEvent(player));
        assertFalse(
            "PlayerLoggedOutEvent must remove player from PlayerDataManager.tutorialDone",
            PlayerDataManager.tutorialDone.contains("LeakFreePlayer"));
    }

    // 7. PlayerDamageModel.runScaleLogic NaN/<=0 guard + server resync, and runtime Morphine curative strip
    @Test
    public void test07_runScaleLogicGuardsResyncAndMorphineRuntimeCurativeStrip() {
        FirstAidConfig.scaleMaxHealth = true;
        FirstAidConfig.capMaxHealth = false;
        FirstAid.initServerConfig();

        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "ScaleAndMorphine");
        PlayerDamageModel model = (PlayerDamageModel) PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        // Guard NaN, Infinity, 0, negative maxHealth
        for (double badMax : new double[] { Double.NaN, Double.POSITIVE_INFINITY, 0.0D, -4.0D }) {
            player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
                .setBaseValue(badMax);
            model.runScaleLogic(player);
            assertEquals("Invalid maxHealth " + badMax + " must be ignored", 34, model.getCurrentMaxHealth());
            assertEquals(
                "Invalid maxHealth must not schedule resync",
                Integer.valueOf(-1),
                TestHarness.getField(PlayerDamageModel.class, model, "resyncTimer"));
        }

        // Valid maxHealth change on server schedules resync and sends MessageSyncDamageModel after 3 ticks
        player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(30.0D);
        TestHarness.NETWORK.clear();
        model.runScaleLogic(player);
        assertEquals(50, model.getCurrentMaxHealth());
        assertEquals(Integer.valueOf(3), TestHarness.getField(PlayerDamageModel.class, model, "resyncTimer"));
        for (int i = 0; i < 3; i++) {
            model.tick(serverWorld, player);
        }
        assertFalse(
            "Server runScaleLogic must resync updated max health to client",
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .isEmpty());

        // Client runScaleLogic does NOT schedule server resync
        World clientWorld = TestHarness.createWorld(true);
        TestHarness.TestClientPlayer clientPlayer = TestHarness.createClientPlayer(clientWorld, "ScaleClient");
        PlayerDamageModel clientModel = (PlayerDamageModel) PlayerDataManager.getDamageModel(clientPlayer);
        assertNotNull(clientModel);
        clientPlayer.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(30.0D);
        clientModel.runScaleLogic(clientPlayer);
        assertEquals(50, clientModel.getCurrentMaxHealth());
        assertEquals(
            "Client runScaleLogic must not schedule server resync",
            Integer.valueOf(-1),
            TestHarness.getField(PlayerDamageModel.class, clientModel, "resyncTimer"));

        // Runtime Morphine strip: raw PotionEffect (e.g. via /effect) gets curative items cleared on server tick
        PotionEffect effectViaCommand = new PotionEffect(FirstAid.MORPHINE.id, 600, 0);
        assertFalse(
            "Raw 1.7.10 PotionEffect starts curable by milk",
            effectViaCommand.getCurativeItems()
                .isEmpty());
        player.addPotionEffect(effectViaCommand);
        model.tick(serverWorld, player);
        assertTrue(
            "PlayerDamageModel.tick on server must strip curative items from Morphine effect",
            player.getActivePotionEffect(FirstAid.MORPHINE)
                .getCurativeItems()
                .isEmpty());
    }

    // 8. DataWatcherWrapper full-heal (> maxHealth) schedules resync
    @Test
    public void test08_dataWatcherWrapperFullHealSchedulesResync() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "FullHealSync");
        DataWatcherWrapper.attachIfEnabled(player);
        PlayerDamageModel model = (PlayerDamageModel) PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        model.HEAD.currentHealth = 1.0F;
        model.BODY.currentHealth = 2.0F;

        TestHarness.NETWORK.clear();
        player.getDataWatcher()
            .updateObject(DataWatcherWrapper.HEALTH_WATCHER_ID, Float.valueOf(25.0F));
        assertEquals((float) model.getCurrentMaxHealth(), model.getCurrentHealth(), 0.001F);
        assertEquals(Integer.valueOf(3), TestHarness.getField(PlayerDamageModel.class, model, "resyncTimer"));

        for (int i = 0; i < 3; i++) {
            model.tick(serverWorld, player);
        }
        assertFalse(
            "DataWatcherWrapper full-heal must send MessageSyncDamageModel on resync",
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .isEmpty());
    }

    // 9. ItemMorphine.onEaten null / <=0 guards and returning null on last item consumed
    @Test
    public void test09_itemMorphineOnEatenGuardsAndReturnsNullWhenEmpty() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "MorphineEater");

        // Null stack -> null, no morphine applied
        assertNull(FirstAidItems.MORPHINE.onEaten(null, serverWorld, player));
        assertFalse(player.isPotionActive(FirstAid.MORPHINE));

        // Zero stackSize -> null, no morphine applied
        ItemStack emptyStack = new ItemStack(FirstAidItems.MORPHINE, 0);
        assertNull(FirstAidItems.MORPHINE.onEaten(emptyStack, serverWorld, player));
        assertFalse(player.isPotionActive(FirstAid.MORPHINE));

        // Last item in survival (stackSize == 1 -> 0) returns null (no ghost 0-size stack)
        ItemStack single = new ItemStack(FirstAidItems.MORPHINE, 1);
        ItemStack singleOut = FirstAidItems.MORPHINE.onEaten(single, serverWorld, player);
        assertNull("Consuming last Morphine must return null instead of 0-sized stack", singleOut);
        assertEquals(0, single.stackSize);
        assertTrue(player.isPotionActive(FirstAid.MORPHINE));

        // Multi-stack in survival (stackSize == 2 -> 1) returns decremented stack
        ItemStack pair = new ItemStack(FirstAidItems.MORPHINE, 2);
        ItemStack pairOut = FirstAidItems.MORPHINE.onEaten(pair, serverWorld, player);
        assertSame(pair, pairOut);
        assertEquals(1, pairOut.stackSize);

        // Creative mode preserves stackSize and returns stack
        player.capabilities.isCreativeMode = true;
        ItemStack creativeStack = new ItemStack(FirstAidItems.MORPHINE, 1);
        ItemStack creativeOut = FirstAidItems.MORPHINE.onEaten(creativeStack, serverWorld, player);
        assertSame(creativeStack, creativeOut);
        assertEquals(1, creativeOut.stackSize);
    }

    private static class TestSpecialArmor extends Item implements ISpecialArmor {

        private final double ratio;
        private final int absorbMax;

        private TestSpecialArmor(double ratio, int absorbMax) {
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
