package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Collections;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntitySpider;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.Before;
import org.junit.Test;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventBus;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.IEventListener;
import cpw.mods.fml.common.eventhandler.ListenerList;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.event.FirstAidLivingDamageEvent;
import ichttt.mods.firstaid.client.gui.FlashStateManager;
import ichttt.mods.firstaid.client.tutorial.TextWrapper;
import ichttt.mods.firstaid.client.util.PlayerModelRenderer;
import ichttt.mods.firstaid.common.DataWatcherWrapper;
import ichttt.mods.firstaid.common.DebugDamageCommand;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.damagesystem.DamageablePart;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.distribution.DamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.DirectDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.EqualDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.StandardDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;
import ichttt.mods.firstaid.common.potion.FirstAidPotion;
import ichttt.mods.firstaid.common.potion.PotionPoisonPatched;
import ichttt.mods.firstaid.common.util.ArmorUtils;
import ichttt.mods.firstaid.common.util.PlayerSizeHelper;

public class Upgrade1122FeaturesTest {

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
    public void testFirstAidLivingDamageEventFiresAndCancelRollsBack() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "EventTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        float startHead = model.HEAD.currentHealth;

        final boolean[] eventFired = new boolean[] { false };
        final float[] capturedBeforeHead = new float[] { -1F };
        final float[] capturedAfterHead = new float[] { -1F };
        int busID = ((Integer) TestHarness.getField(EventBus.class, MinecraftForge.EVENT_BUS, "busID")).intValue();
        ListenerList listeners = new FirstAidLivingDamageEvent(player, model, model, DamageSource.anvil, 0F)
            .getListenerList();
        IEventListener listener = new IEventListener() {

            @Override
            public void invoke(Event rawEvent) {
                if (rawEvent instanceof FirstAidLivingDamageEvent) {
                    FirstAidLivingDamageEvent event = (FirstAidLivingDamageEvent) rawEvent;
                    eventFired[0] = true;
                    capturedBeforeHead[0] = event.getBeforeDamage().HEAD.currentHealth;
                    capturedAfterHead[0] = event.getAfterDamage().HEAD.currentHealth;
                    event.setCanceled(true);
                }
            }
        };
        listeners.register(busID, EventPriority.NORMAL, listener);
        try {
            TestHarness.NETWORK.clear();
            DamageDistribution.handleDamageTaken(
                new DirectDamageDistribution(EnumPlayerPart.HEAD, false),
                model,
                2.5F,
                player,
                DamageSource.anvil,
                false,
                false);
        } finally {
            listeners.unregister(busID, listener);
        }

        assertTrue("FirstAidLivingDamageEvent must fire", eventFired[0]);
        assertEquals(startHead, capturedBeforeHead[0], 0.001F);
        assertEquals(startHead - 2.5F, capturedAfterHead[0], 0.001F);
        assertEquals(
            "Canceling FirstAidLivingDamageEvent must roll back HEAD health",
            startHead,
            model.HEAD.currentHealth,
            0.001F);
        assertFalse(
            "Canceling event must resync rolled-back model to client",
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .isEmpty());
    }

    @Test
    public void testExplosionDynamicEqualDamageDistribution() {
        DamageSource explosion = new DamageSource("explosion.player").setExplosion();
        IDamageDistribution dist = FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(explosion);
        assertTrue("Explosion source must resolve to EqualDamageDistribution", dist instanceof EqualDamageDistribution);

        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "BoomTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        float left = dist.distributeDamage(8.0F, player, explosion, false);
        assertEquals(0.0F, left, 0.001F);
        // 8.0F split evenly across 8 parts = 1.0F each
        assertEquals(3.0F, model.HEAD.currentHealth, 0.001F);
        assertEquals(5.0F, model.BODY.currentHealth, 0.001F);
        assertEquals(3.0F, model.LEFT_ARM.currentHealth, 0.001F);
        assertEquals(3.0F, model.RIGHT_FOOT.currentHealth, 0.001F);
    }

    @Test
    public void testDebugDamageCommandAllAndNegativeHeal() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "CmdTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        DebugDamageCommand cmd = new DebugDamageCommand();
        cmd.processCommand(player, new String[] { "ALL", "2.0", "false" });
        for (AbstractDamageablePart part : model) {
            assertEquals(part.getMaxHealth() - 2.0F, part.currentHealth, 0.001F);
        }

        // Negative damage heals all parts
        cmd.processCommand(player, new String[] { "ALL", "-1.5", "false" });
        for (AbstractDamageablePart part : model) {
            assertEquals(part.getMaxHealth() - 0.5F, part.currentHealth, 0.001F);
        }
    }

    @Test
    public void testStandardDistributionDisableNeighboursStopsOverflow() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "NoNeighbourTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        StandardDamageDistribution noNeighbours = new StandardDamageDistribution(
            Collections.singletonList(
                Pair.of(
                    Integer.valueOf(EnumPlayerPart.ARMOR_SLOT_HELMET),
                    new EnumPlayerPart[] { EnumPlayerPart.HEAD })),
            false,
            false);

        float leftover = noNeighbours.distributeDamage(6.0F, player, DamageSource.anvil, false);
        assertEquals(0.0F, model.HEAD.currentHealth, 0.001F);
        assertEquals("Leftover 2F must be returned when neighbour overflow is disabled", 2.0F, leftover, 0.001F);
        assertEquals(
            "BODY must remain untouched when neighbour overflow is disabled",
            6.0F,
            model.BODY.currentHealth,
            0.001F);
    }

    @Test
    public void testOverflowUnscalingAcrossArmorSlots() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "UnscaleTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        // Iron helmet: damageReduceAmount=2, multiplier=6, offset=1 -> 13 armor -> (25-13)/25 = 0.48 damage factor
        player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_HELMET] = new ItemStack(Items.iron_helmet);
        model.HEAD.currentHealth = 2.0F; // Can only absorb 2.0F post-armor damage (= 2.0 / 0.48 = 4.1667 raw damage)

        StandardDamageDistribution dist = new StandardDamageDistribution(
            Collections.singletonList(
                Pair.of(
                    Integer.valueOf(EnumPlayerPart.ARMOR_SLOT_HELMET),
                    new EnumPlayerPart[] { EnumPlayerPart.HEAD })),
            false,
            false);
        float leftover = dist.distributeDamage(10.0F, player, new DamageSource("mob"), false);
        assertEquals(0.0F, model.HEAD.currentHealth, 0.001F);
        // Raw leftover should be 10.0 - (2.0 / 0.48) = 5.8333 (NOT 4.8 - 2.0 = 2.8!)
        assertEquals(10.0F - (2.0F / 0.48F), leftover, 0.02F);
    }

    @Test
    public void testLocationalArmorEnchantmentHandlingAndResistanceConfig() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "ArmorConfigTester");

        // Custom head multiplier/offset
        FirstAidConfig.locationalArmor.headArmorMultiplier = 5.0D;
        FirstAidConfig.locationalArmor.headArmorOffset = 2.0D;
        assertEquals(12.0D, ArmorUtils.applyArmorModifier(EnumPlayerPart.ARMOR_SLOT_HELMET, 2.0D), 0.001D);

        // Local enchantment: Feather Falling II (1.7.10 calcModifierDamage = floor((6 + 4) * 2.5 / 3) = 8)
        // With override multiplier = 1: total = 8 -> 1.7.10 randomized EPF k in [4, 8] -> damage in [6.8F, 8.4F]
        // (without override: total = 32 -> cap 25 -> k in [13, 20] -> damage in [2.0F, 4.8F])
        ItemStack bootsFF = new ItemStack(Items.iron_boots);
        bootsFF.addEnchantment(Enchantment.featherFalling, 2);
        for (int i = 0; i < 20; i++) {
            float afterFF = ArmorUtils.applyEnchantmentModifiers(player, bootsFF, DamageSource.fall, 10.0F);
            assertTrue(
                "Feather Falling override must use multiplier 1 (expected [6.8, 8.4], got " + afterFF + ")",
                afterFF >= 6.8F - 0.001F && afterFF <= 8.4F + 0.001F);
        }

        // Protection I on helmet (calcModifierDamage = 1) uses default multiplier 4 -> total = 4
        // 1.7.10 randomized EPF k in [2, 4] -> damage in [8.4F, 9.2F] (without 4x multiplier: k = 1 -> 9.6F)
        ItemStack helmProt = new ItemStack(Items.iron_helmet);
        helmProt.addEnchantment(Enchantment.protection, 1);
        for (int i = 0; i < 20; i++) {
            float afterProt = ArmorUtils.applyEnchantmentModifiers(player, helmProt, new DamageSource("mob"), 10.0F);
            assertTrue(
                "Protection must use local multiplier 4 with 1.7.10 EPF range [8.4, 9.2] (got " + afterProt + ")",
                afterProt >= 8.4F - 0.001F && afterProt <= 9.2F + 0.001F);
        }

        // GLOBAL_ENCHANTMENTS mode reads full armorInventory without 4x local multiplier
        FirstAidConfig.enchantmentHandling.armorEnchantmentMode = FirstAidConfig.ArmorEnchantmentMode.GLOBAL_ENCHANTMENTS;
        player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_HELMET] = helmProt;
        float afterGlobal = ArmorUtils.applyEnchantmentModifiers(player, null, new DamageSource("mob"), 10.0F);
        assertTrue("GLOBAL_ENCHANTMENTS must reduce damage using full armor inventory", afterGlobal < 10.0F);

        // Custom resistanceReductionPercentPerLevel = 10 -> Resistance I gives 10% reduction (9.0F)
        FirstAidConfig.externalHealing.resistanceReductionPercentPerLevel = 10;
        player.addPotionEffect(new PotionEffect(Potion.resistance.id, 100, 0));
        float afterRes = ArmorUtils.applyGlobalPotionModifiers(player, new DamageSource("mob"), 10.0F);
        assertEquals(9.0F, afterRes, 0.001F);
    }

    @Test
    public void testAllFourVanillaHealthCalculationModesAndNoCriticalMode() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "CalcModeTester");
        PlayerDamageModel model = (PlayerDamageModel) PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        // HEAD = 2/4 (50%), BODY = 6/6 (100%), all 6 limbs = 4/4 (100%)
        // Total = 32/34, Critical = 8/10 (80%), Normal = 24/24 (100%)
        model.HEAD.currentHealth = 2.0F;

        FirstAid.vanillaHealthCalculation = FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_ALL;
        assertEquals((32.0F / 34.0F) * 20.0F, model.calculateNewCurrentHealth(player), 0.01F);

        FirstAid.vanillaHealthCalculation = FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_CRITICAL;
        assertEquals((8.0F / 10.0F) * 20.0F, model.calculateNewCurrentHealth(player), 0.01F);

        FirstAid.vanillaHealthCalculation = FirstAidConfig.VanillaHealthCalculationMode.MIN_CRITICAL;
        assertEquals((2.0F / 4.0F) * 20.0F, model.calculateNewCurrentHealth(player), 0.01F);

        FirstAid.vanillaHealthCalculation = FirstAidConfig.VanillaHealthCalculationMode.CRITICAL_50_PERCENT_OTHER_50_PERCENT;
        assertEquals(((1.0F + 0.8F) / 2.0F) * 20.0F, model.calculateNewCurrentHealth(player), 0.01F);

        // No-critical mode: player survives HEAD=0 & BODY=0 while arms/legs still have HP
        FirstAidConfig.damageSystem.causeDeathHead = false;
        FirstAidConfig.damageSystem.causeDeathBody = false;
        FirstAid.initServerConfig();
        PlayerDamageModel noCritModel = PlayerDamageModel.create();
        assertTrue(noCritModel.hasNoCritical());
        noCritModel.HEAD.currentHealth = 0.0F;
        noCritModel.BODY.currentHealth = 0.0F;
        assertFalse("Player must not die in noCritical mode while limbs have health", noCritModel.isDead(null));
        for (AbstractDamageablePart part : noCritModel) {
            part.currentHealth = 0.0F;
        }
        assertTrue("Player must die in noCritical mode once all 8 parts hit 0", noCritModel.isDead(null));
    }

    @Test
    public void testTwoStageScaleMaxHealthLogic() {
        FirstAidConfig.scaleMaxHealth = true;
        FirstAidConfig.capMaxHealth = false;
        FirstAid.initServerConfig();
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "ScaleTester");
        player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(40.0D);

        PlayerDamageModel model = (PlayerDamageModel) PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        model.runScaleLogic(player);
        // 34 * (40 / 20) = 68 total max health
        assertEquals(68, model.getCurrentMaxHealth());

        // Fractional factor 26 / 20 = 1.3 -> expected 34 * 1.3 = 44.2 -> Stage 2 correcting lands within < 2F
        player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(26.0D);
        model.runScaleLogic(player);
        assertTrue(
            "Stage 2 correcting must bring total max health within 2F of 44.2 (got " + model.getCurrentMaxHealth()
                + ")",
            Math.abs(44.2F - model.getCurrentMaxHealth()) < 2.0F);
    }

    @Test
    public void testPlayerSizeHelperProjectileAndMeleeDetection() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "HitboxTester");
        // Standing player BB: Y=[0.0 .. 1.8], HEAD=[1.44 .. 1.80], FEET=[0.00 .. 0.27]
        Entity arrowHead = TestHarness.createDummyProjectile(serverWorld, 1.55D, 1.65D);
        arrowHead.posX = -0.5D;
        arrowHead.posY = 1.60D;
        arrowHead.posZ = 0.0D;
        arrowHead.motionX = 1.0D;
        arrowHead.motionY = 0.0D;
        arrowHead.motionZ = 0.0D;
        assertEquals(
            Integer.valueOf(EnumPlayerPart.ARMOR_SLOT_HELMET),
            PlayerSizeHelper.getSlotTypeForProjectileHit(arrowHead, player));

        Entity arrowFeet = TestHarness.createDummyProjectile(serverWorld, 0.05D, 0.15D);
        arrowFeet.posX = -0.5D;
        arrowFeet.posY = 0.10D;
        arrowFeet.posZ = 0.0D;
        arrowFeet.motionX = 1.0D;
        arrowFeet.motionY = 0.0D;
        arrowFeet.motionZ = 0.0D;
        assertEquals(
            Integer.valueOf(EnumPlayerPart.ARMOR_SLOT_BOOTS),
            PlayerSizeHelper.getSlotTypeForProjectileHit(arrowFeet, player));

        // Short spider hitting player's lower body -> melee distribution excludes HEAD
        EntitySpider spider = TestHarness.allocate(EntitySpider.class);
        spider.worldObj = serverWorld;
        spider.width = 1.4F;
        spider.height = 0.9F;
        TestHarness.setField(
            Entity.class,
            spider,
            "boundingBox",
            AxisAlignedBB.getBoundingBox(-0.7D, 0.0D, -0.7D, 0.7D, 0.9D, 0.7D));
        spider.setTarget(player);
        DamageSource spiderDmg = DamageSource.causeMobDamage(spider);
        IDamageDistribution melee = PlayerSizeHelper.getMeleeDistribution(player, spiderDmg);
        assertNotNull("Short mob targeting player must produce locational melee distribution", melee);
        assertTrue(melee instanceof StandardDamageDistribution);
    }

    @Test
    public void testMorphinePotionUncurableAndLegacyNbtMigration() {
        assertNotNull("Morphine potion must be registered", FirstAid.MORPHINE);
        PotionEffect eff = FirstAidPotion.createMorphineEffect(4200);
        assertTrue(
            "Morphine potion must not be curable by milk",
            eff.getCurativeItems()
                .isEmpty());

        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "MorphineMigrator");
        PlayerDamageModel model = (PlayerDamageModel) PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        NBTTagCompound legacyNbt = model.serializeNBT();
        legacyNbt.setInteger("morphineTicks", 1200);
        model.deserializeNBT(legacyNbt);
        model.tick(serverWorld, player);

        PotionEffect migrated = player.getActivePotionEffect(FirstAid.MORPHINE);
        assertNotNull("Legacy morphineTicks NBT must migrate to Morphine PotionEffect on tick", migrated);
        assertEquals(1200, migrated.getDuration());
        assertEquals(1200, model.getMorphineTicks(player));
    }

    @Test
    public void testPotionPoisonPatchedIsNonLethalOnPlayer() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "PoisonTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        model.HEAD.currentHealth = 1.0F;
        model.BODY.currentHealth = 1.0F;

        Potion patched = Potion.potionTypes[Potion.poison.id];
        assertTrue(patched instanceof PotionPoisonPatched);
        for (int i = 0; i < 10; i++) {
            patched.performEffect(player, 0);
        }
        assertFalse("Patched poison must never kill a player", model.isDead(player));
        assertEquals(1.0F, model.HEAD.currentHealth, 0.001F);
        assertEquals(1.0F, model.BODY.currentHealth, 0.001F);
    }

    @Test
    public void testDataWatcherWrapperInterceptsSetHealth() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "WatcherTester");
        DataWatcherWrapper.attachIfEnabled(player);
        assertNotNull(DataWatcherWrapper.getWrapper(player));

        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        float startTotal = model.getCurrentHealth();

        // Use friendly random distribution so 4F damage cannot randomly one-shot the 4-HP head (25% flake)
        FirstAid.useFriendlyRandomDistribution = true;
        // Third-party mod lowers health via setHealth(16F) from 20F -> 4F damage
        player.setHealth(16.0F);
        assertEquals(startTotal - 4.0F, model.getCurrentHealth(), 0.01F);

        // Model tick syncs vanilla health down (~17.65F); calling setHealth(19.65F) adds +2.0F random heal
        model.tick(serverWorld, player);
        float syncedVanilla = player.getHealth();
        player.setHealth(syncedVanilla + 2.0F);
        assertEquals(startTotal - 2.0F, model.getCurrentHealth(), 0.02F);

        // Direct DataWatcher update above maxHealth triggers full heal across all 8 parts
        player.getDataWatcher()
            .updateObject(DataWatcherWrapper.HEALTH_WATCHER_ID, Float.valueOf(22.0F));
        assertEquals((float) model.getCurrentMaxHealth(), model.getCurrentHealth(), 0.01F);
    }

    @Test
    public void testSleepHealPercentageAndCooldown() {
        FirstAidConfig.externalHealing.sleepHealPercentage = 0.25D; // 25% of 34 = 8.5 -> rounds to 9
        FirstAid.initServerConfig();

        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "Sleeper");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        for (AbstractDamageablePart part : model) {
            part.currentHealth = 1.0F; // 8 HP total
        }

        model.sleepHeal(player);
        float afterFirstSleep = model.getCurrentHealth();
        assertEquals(8.0F + 9.0F, afterFirstSleep, 0.01F);

        // Immediate second call within 20-tick cooldown must be blocked
        model.sleepHeal(player);
        assertEquals(afterFirstSleep, model.getCurrentHealth(), 0.01F);
    }

    @Test
    public void testClientHelpersPlayerModelStatesTextWrapperAndFlashStateManager() {
        DamageablePart part = new DamageablePart(4, true, EnumPlayerPart.HEAD);
        assertEquals(0, PlayerModelRenderer.getState(part, false)); // full
        part.currentHealth = 3.5F; // 87.5%
        assertEquals(1, PlayerModelRenderer.getState(part, false));
        assertEquals(2, PlayerModelRenderer.getState(part, true)); // 4-color skips state 1
        part.currentHealth = 2.5F; // 62.5%
        assertEquals(2, PlayerModelRenderer.getState(part, false));
        part.currentHealth = 1.5F; // 37.5%
        assertEquals(3, PlayerModelRenderer.getState(part, false));
        assertEquals(4, PlayerModelRenderer.getState(part, true)); // 4-color skips state 3
        part.currentHealth = 0.5F; // 12.5%
        assertEquals(4, PlayerModelRenderer.getState(part, false));
        part.currentHealth = 0.0F;
        assertEquals(5, PlayerModelRenderer.getState(part, false));

        TextWrapper wrapper = new TextWrapper(
            "Welcome to the FirstAid mod! This tutorial will guide you through this mod and explain the different mechanics.");
        assertTrue("Long tutorial line must wrap into multiple lines", wrapper.getRemainingLines() >= 3);
        while (wrapper.getRemainingLines() > 0) {
            String line = wrapper.nextLine();
            assertNotNull(line);
            assertTrue("Wrapped line length should stay compact: " + line, line.length() <= 37);
        }

        FlashStateManager flash = new FlashStateManager();
        assertTrue(flash.isPaused());
        flash.setActive(1000L);
        assertFalse(flash.isPaused());
        assertFalse(flash.update(1000L)); // state 1 -> odd
        assertTrue(flash.update(1150L)); // state 2 -> even
        assertFalse(flash.update(1300L)); // state 3 -> odd
        assertFalse(flash.update(2200L)); // state >= 8 -> paused
        assertTrue(flash.isPaused());
    }

    @Test
    public void testInternalHealingConfigDrivesBandageAndPlaster() {
        FirstAidConfig.internalHealing.bandage.totalHeals = 6;
        FirstAidConfig.internalHealing.bandage.secondsPerHeal = 10;
        FirstAidConfig.internalHealing.bandage.applyTime = 1234;
        FirstAid.initServerConfig();

        ItemStack bandage = new ItemStack(FirstAidItems.BANDAGE, 1);
        AbstractPartHealer healer = FirstAidRegistryImpl.INSTANCE.getPartHealer(bandage);
        Integer applyTime = FirstAidRegistryImpl.INSTANCE.getPartHealingTime(bandage);
        assertNotNull(healer);
        assertEquals(6, healer.maxHeal);
        assertEquals(10 * 20, healer.ticksPerHeal);
        assertEquals(Integer.valueOf(1234), applyTime);
    }
}
