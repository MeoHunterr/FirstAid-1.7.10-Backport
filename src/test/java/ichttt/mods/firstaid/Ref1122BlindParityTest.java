package ichttt.mods.firstaid;

import static org.junit.Assert.*;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.init.Items;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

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
import ichttt.mods.firstaid.api.debuff.IDebuff;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.event.FirstAidLivingDamageEvent;
import ichttt.mods.firstaid.client.config.GuiConfigScreen;
import ichttt.mods.firstaid.client.config.GuiFactory;
import ichttt.mods.firstaid.client.gui.FirstaidIngameGui;
import ichttt.mods.firstaid.client.gui.FlashStateManager;
import ichttt.mods.firstaid.client.gui.GuiHealthScreen;
import ichttt.mods.firstaid.client.tutorial.GuiTutorial;
import ichttt.mods.firstaid.client.util.HealthRenderUtils;
import ichttt.mods.firstaid.client.util.PlayerModelRenderer;
import ichttt.mods.firstaid.common.AABBAlignedBoundingBox;
import ichttt.mods.firstaid.common.DebugDamageCommand;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.apiimpl.RegistryManager;
import ichttt.mods.firstaid.common.damagesystem.DamageablePart;
import ichttt.mods.firstaid.common.damagesystem.PartHealer;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.distribution.DamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.EqualDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.HealthDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.StandardDamageDistribution;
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
import ichttt.mods.firstaid.common.util.ArmorUtils;
import ichttt.mods.firstaid.common.util.CommonUtils;
import ichttt.mods.firstaid.common.util.PlayerSizeHelper;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * Blind parity test suite derived strictly from docs/REF_1122_BLIND_SPEC.md (FirstAid 1.12.2 v1.6.22).
 * Only settled 1.7.10 adaptations are excluded:
 * - Linear armor formula: (25 - min(20, armor)) / 25
 * - Items.string
 * - EnviroMine damage mapping
 * - IExtendedEntityProperties (in place of 1.12.2 Capabilities)
 */
public class Ref1122BlindParityTest {

    private TestHarness.TestWorld serverWorld;
    private TestHarness.TestPlayerMP player;

    @Before
    public void setUp() {
        TestHarness.resetState();
        if (FirstAid.MORPHINE == null) {
            int id = FirstAidPotion.allocateMorphinePotionId();
            FirstAid.MORPHINE = new FirstAidPotion(id >= 0 ? id : 28, false, 0xDDDDDD, "morphine");
        }
        serverWorld = TestHarness.createWorld(false);
        player = TestHarness.createServerPlayer(serverWorld, "BlindParityPlayer");
    }

    // =========================================================================
    // SECTION 1: 8 Parts, Caps, scaleMaxHealth, vanillaHealthCalculation, Death
    // =========================================================================

    @Test
    public void test01_PartIdsSlotsDefaultsAndNeighbours() {
        assertEquals(8, EnumPlayerPart.VALUES.length);

        assertEquals(1, EnumPlayerPart.HEAD.id);
        assertEquals(2, EnumPlayerPart.LEFT_ARM.id);
        assertEquals(3, EnumPlayerPart.LEFT_LEG.id);
        assertEquals(4, EnumPlayerPart.LEFT_FOOT.id);
        assertEquals(5, EnumPlayerPart.BODY.id);
        assertEquals(6, EnumPlayerPart.RIGHT_ARM.id);
        assertEquals(7, EnumPlayerPart.RIGHT_LEG.id);
        assertEquals(8, EnumPlayerPart.RIGHT_FOOT.id);

        assertEquals(EnumPlayerPart.ARMOR_SLOT_HELMET, EnumPlayerPart.HEAD.armorSlot);
        assertEquals(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, EnumPlayerPart.LEFT_ARM.armorSlot);
        assertEquals(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, EnumPlayerPart.BODY.armorSlot);
        assertEquals(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, EnumPlayerPart.RIGHT_ARM.armorSlot);
        assertEquals(EnumPlayerPart.ARMOR_SLOT_LEGGINGS, EnumPlayerPart.LEFT_LEG.armorSlot);
        assertEquals(EnumPlayerPart.ARMOR_SLOT_LEGGINGS, EnumPlayerPart.RIGHT_LEG.armorSlot);
        assertEquals(EnumPlayerPart.ARMOR_SLOT_BOOTS, EnumPlayerPart.LEFT_FOOT.armorSlot);
        assertEquals(EnumPlayerPart.ARMOR_SLOT_BOOTS, EnumPlayerPart.RIGHT_FOOT.armorSlot);

        // Exact neighbour lists in Down -> Up -> Left -> Right order
        assertEquals(Collections.singletonList(EnumPlayerPart.BODY), EnumPlayerPart.HEAD.getNeighbours());
        assertEquals(Collections.singletonList(EnumPlayerPart.BODY), EnumPlayerPart.LEFT_ARM.getNeighbours());
        assertEquals(
            Arrays.asList(EnumPlayerPart.LEFT_FOOT, EnumPlayerPart.BODY, EnumPlayerPart.RIGHT_LEG),
            EnumPlayerPart.LEFT_LEG.getNeighbours());
        assertEquals(
            Arrays.asList(EnumPlayerPart.LEFT_LEG, EnumPlayerPart.RIGHT_FOOT),
            EnumPlayerPart.LEFT_FOOT.getNeighbours());
        assertEquals(
            Arrays.asList(
                EnumPlayerPart.LEFT_LEG,
                EnumPlayerPart.RIGHT_LEG,
                EnumPlayerPart.HEAD,
                EnumPlayerPart.LEFT_ARM,
                EnumPlayerPart.RIGHT_ARM),
            EnumPlayerPart.BODY.getNeighbours());
        assertEquals(Collections.singletonList(EnumPlayerPart.BODY), EnumPlayerPart.RIGHT_ARM.getNeighbours());
        assertEquals(
            Arrays.asList(EnumPlayerPart.RIGHT_FOOT, EnumPlayerPart.BODY, EnumPlayerPart.LEFT_LEG),
            EnumPlayerPart.RIGHT_LEG.getNeighbours());
        assertEquals(
            Arrays.asList(EnumPlayerPart.RIGHT_LEG, EnumPlayerPart.LEFT_FOOT),
            EnumPlayerPart.RIGHT_FOOT.getNeighbours());

        // CommonUtils ARMOR_SLOTS and slotToParts
        assertArrayEquals(
            new int[] { EnumPlayerPart.ARMOR_SLOT_BOOTS, EnumPlayerPart.ARMOR_SLOT_LEGGINGS,
                EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, EnumPlayerPart.ARMOR_SLOT_HELMET },
            CommonUtils.ARMOR_SLOTS);
        assertArrayEquals(
            new EnumPlayerPart[] { EnumPlayerPart.HEAD },
            CommonUtils.getPartArrayForSlot(EnumPlayerPart.ARMOR_SLOT_HELMET));
        assertArrayEquals(
            new EnumPlayerPart[] { EnumPlayerPart.LEFT_ARM, EnumPlayerPart.RIGHT_ARM, EnumPlayerPart.BODY },
            CommonUtils.getPartArrayForSlot(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE));
        assertArrayEquals(
            new EnumPlayerPart[] { EnumPlayerPart.LEFT_LEG, EnumPlayerPart.RIGHT_LEG },
            CommonUtils.getPartArrayForSlot(EnumPlayerPart.ARMOR_SLOT_LEGGINGS));
        assertArrayEquals(
            new EnumPlayerPart[] { EnumPlayerPart.LEFT_FOOT, EnumPlayerPart.RIGHT_FOOT },
            CommonUtils.getPartArrayForSlot(EnumPlayerPart.ARMOR_SLOT_BOOTS));

        // Default health constants and lethality
        PlayerDamageModel model = PlayerDamageModel.create();
        assertEquals(4, model.HEAD.getMaxHealth());
        assertEquals(4, model.LEFT_ARM.getMaxHealth());
        assertEquals(4, model.LEFT_LEG.getMaxHealth());
        assertEquals(4, model.LEFT_FOOT.getMaxHealth());
        assertEquals(6, model.BODY.getMaxHealth());
        assertEquals(4, model.RIGHT_ARM.getMaxHealth());
        assertEquals(4, model.RIGHT_LEG.getMaxHealth());
        assertEquals(4, model.RIGHT_FOOT.getMaxHealth());
        assertEquals(34, model.getCurrentMaxHealth());

        assertTrue(model.HEAD.canCauseDeath);
        assertTrue(model.BODY.canCauseDeath);
        assertFalse(model.LEFT_ARM.canCauseDeath);
        assertFalse(model.RIGHT_ARM.canCauseDeath);
        assertFalse(model.LEFT_LEG.canCauseDeath);
        assertFalse(model.RIGHT_LEG.canCauseDeath);
        assertFalse(model.LEFT_FOOT.canCauseDeath);
        assertFalse(model.RIGHT_FOOT.canCauseDeath);
    }

    @Test
    public void test02_MaxHealthAndAbsorptionCapsAndPartDamageSemantics() {
        // capMaxHealth = true -> maxHealth cap 12, min 2; absorption cap 4F
        FirstAidConfig.capMaxHealth = true;
        FirstAid.initServerConfig();
        DamageablePart part = new DamageablePart(4, true, EnumPlayerPart.HEAD);
        part.setMaxHealth(50);
        assertEquals(12, part.getMaxHealth());
        part.setMaxHealth(1);
        assertEquals(2, part.getMaxHealth());
        part.setAbsorption(10F);
        assertEquals(4F, part.getAbsorption(), 0.0001F);

        // capMaxHealth = false -> maxHealth cap 128, min 2; absorption cap 32F
        FirstAidConfig.capMaxHealth = false;
        FirstAid.initServerConfig();
        part.setMaxHealth(200);
        assertEquals(128, part.getMaxHealth());
        part.setMaxHealth(64);
        assertEquals(64, part.getMaxHealth());
        part.setAbsorption(100F);
        assertEquals(32F, part.getAbsorption(), 0.0001F);

        // PlayerDamageModel.setAbsorption divides by 8F
        FirstAidConfig.capMaxHealth = true;
        FirstAid.initServerConfig();
        PlayerDamageModel model = PlayerDamageModel.create();
        model.setAbsorption(16F);
        for (AbstractDamageablePart p : model) {
            assertEquals(2F, p.getAbsorption(), 0.0001F);
        }
        assertEquals(16F, model.getAbsorption(), 0.0001F);

        // DamageablePart.damage: absorption absorbed first, debuff gets origAmount - notFitting
        final float[] debuffDamageSeen = new float[] { -1F };
        IDebuff spyDebuff = new IDebuff() {

            @Override
            public void handleDamageTaken(float damage, float healthPerMax,
                net.minecraft.entity.player.EntityPlayerMP p) {
                debuffDamageSeen[0] = damage;
            }

            @Override
            public void handleHealing(float healingDone, float healthPerMax,
                net.minecraft.entity.player.EntityPlayerMP p) {}
        };
        DamageablePart spiedPart = new DamageablePart(4, true, EnumPlayerPart.HEAD, spyDebuff);
        spiedPart.setAbsorption(2F);
        float left = spiedPart.damage(5F, player, true, 0F);
        assertEquals(0F, spiedPart.getAbsorption(), 0.0001F);
        assertEquals(1F, spiedPart.currentHealth, 0.0001F);
        assertEquals(0F, left, 0.0001F);
        assertEquals(
            "1.12.2 passes origAmount - notFitting (including absorbed damage) to debuff",
            5F,
            debuffDamageSeen[0],
            0.0001F);

        // minHealth > maxHealth must throw IllegalArgumentException
        try {
            spiedPart.damage(1F, player, false, 10F);
            fail("Expected IllegalArgumentException when minHealth > maxHealth");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    @Test
    public void test03_ScaleMaxHealthFormula() {
        FirstAidConfig.scaleMaxHealth = true;
        FirstAidConfig.capMaxHealth = false;
        FirstAid.initServerConfig();

        PlayerDamageModel model = PlayerDamageModel.create();
        PlayerDataManager.setDamageModel(player, model);

        // Scale to 30 vanilla maxHealth -> globalFactor = 1.5
        // initial: 4*7 + 6 = 34 -> floatResult: 6.0 (x7) + 9.0 (BODY) = 51.0
        // BODY is 9 (odd): reduced=0, added=0, currentHealth(6) == maxHealth(6), reduced(0) <= added(0) -> result-- =
        // 8, newMaxHealth = 50
        // diff = |51 - 50| = 1 < 2 -> no stage 2
        player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(30.0D);
        model.runScaleLogic(player);
        assertEquals(6, model.HEAD.getMaxHealth());
        assertEquals(8, model.BODY.getMaxHealth());
        assertEquals(50, model.getCurrentMaxHealth());

        // Scale to 10 vanilla maxHealth -> globalFactor = 0.5
        // initial: 4*7 + 6 = 34 -> floatResult: 2.0 (x7) + 3.0 (BODY) = 17.0
        // BODY 3 -> 2 -> total 16, diff = 1 < 2
        player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(10.0D);
        model.runScaleLogic(player);
        assertEquals(2, model.HEAD.getMaxHealth());
        assertEquals(2, model.BODY.getMaxHealth());
        assertEquals(16, model.getCurrentMaxHealth());

        // Stage 2 correction test: maxHealth = 25 -> globalFactor = 1.25
        // floatResult: 4*1.25 = 5.0 (x7), 6*1.25 = 7.5 -> expected = 42.5
        // All 8 parts are odd (5,5,5,5,7,5,5,5) -> alternates -1 / +1 -> 4 reduced, 4 added -> sum = 42 -> diff 0.5
        // Now test 26 -> globalFactor = 1.3 -> 4*1.3=5.2 (5), 6*1.3=7.8 (7) -> expected = 44.2
        // 8 odds -> 4 reduced (4), 4 added (6/8) -> sum = 42 -> diff = 2.2 >= 2.0 -> Stage 2 adds +2 to lowest
        // maxHealth part -> sum = 44
        player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(26.0D);
        model.runScaleLogic(player);
        assertEquals(
            "Stage 2 correction should bring total max health within <2 of expected 44.2",
            44,
            model.getCurrentMaxHealth());
    }

    @Test
    public void test04_VanillaHealthCalculationModesAndDeathConditions() throws Exception {
        PlayerDamageModel model = PlayerDamageModel.create();
        PlayerDataManager.setDamageModel(player, model);
        // HEAD=2/4, BODY=6/6, all other 6 parts = 4/4 (normal cur=24, max=24; crit cur=8, max=10; total cur=32, max=34)
        model.HEAD.currentHealth = 2F;

        Method calcMethod = PlayerDamageModel.class
            .getDeclaredMethod("calculateNewCurrentHealth", net.minecraft.entity.player.EntityPlayer.class);
        calcMethod.setAccessible(true);

        FirstAidConfig.vanillaHealthCalculation = FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_ALL;
        FirstAid.initServerConfig();
        assertEquals((32F / 34F) * 20F, ((Float) calcMethod.invoke(model, player)).floatValue(), 0.001F);

        FirstAidConfig.vanillaHealthCalculation = FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_CRITICAL;
        FirstAid.initServerConfig();
        assertEquals((8F / 10F) * 20F, ((Float) calcMethod.invoke(model, player)).floatValue(), 0.001F);

        FirstAidConfig.vanillaHealthCalculation = FirstAidConfig.VanillaHealthCalculationMode.MIN_CRITICAL;
        FirstAid.initServerConfig();
        assertEquals((2F / 4F) * 20F, ((Float) calcMethod.invoke(model, player)).floatValue(), 0.001F);

        FirstAidConfig.vanillaHealthCalculation = FirstAidConfig.VanillaHealthCalculationMode.CRITICAL_50_PERCENT_OTHER_50_PERCENT;
        FirstAid.initServerConfig();
        assertEquals(
            (((8F / 10F) + (24F / 24F)) / 2F) * 20F,
            ((Float) calcMethod.invoke(model, player)).floatValue(),
            0.001F);

        // Death conditions: HEAD=0 causes death when causeDeathHead=true
        assertFalse(model.isDead(player));
        model.HEAD.currentHealth = 0F;
        assertTrue(model.isDead(player));

        // revivePlayer restores critical parts <= 0 to 1F
        model.revivePlayer(player);
        assertEquals(1F, model.HEAD.currentHealth, 0.0001F);
        assertFalse(model.isDead(player));

        // noCritical mode (both causeDeathHead and causeDeathBody = false)
        FirstAidConfig.damageSystem.causeDeathHead = false;
        FirstAidConfig.damageSystem.causeDeathBody = false;
        FirstAid.initServerConfig();
        PlayerDamageModel noCritModel = PlayerDamageModel.create();
        assertTrue(noCritModel.hasNoCritical());
        noCritModel.HEAD.currentHealth = 0F;
        noCritModel.BODY.currentHealth = 0F;
        assertFalse("With noCritical, player should not die if non-critical parts have HP", noCritModel.isDead(player));
        for (AbstractDamageablePart p : noCritModel) {
            p.currentHealth = 0F;
        }
        assertTrue("With noCritical, player dies only when ALL 8 parts <= 0", noCritModel.isDead(player));
    }

    @Test
    public void test05_SpecialInstantKillAmountsIncludingNaN() {
        // Float.MAX_VALUE and Float.POSITIVE_INFINITY set all 8 parts to 0 and kill player
        for (float special : new float[] { Float.MAX_VALUE, Float.POSITIVE_INFINITY }) {
            TestHarness.TestPlayerMP p = TestHarness.createServerPlayer(serverWorld, "KillTest_" + special);
            AbstractPlayerDamageModel m = PlayerDataManager.getDamageModel(p);
            LivingHurtEvent event = TestHarness.createHurtEvent(p, DamageSource.outOfWorld, special);
            EventHandler.INSTANCE.onLivingHurt(event);
            assertTrue("Event should be canceled for " + special, event.isCanceled());
            for (AbstractDamageablePart part : m) {
                assertEquals(
                    "All parts should be 0F for instant-kill amount " + special,
                    0F,
                    part.currentHealth,
                    0.0001F);
            }
            assertTrue("Player should be dead for instant-kill amount " + special, m.isDead(p));
        }

        // [EXPECTED_1710_DIFF] Float.NaN cancels LivingHurtEvent safely on 1.7.10 without corrupting/killing player
        TestHarness.TestPlayerMP nanPlayer = TestHarness.createServerPlayer(serverWorld, "KillTest_NaN");
        AbstractPlayerDamageModel nanModel = PlayerDataManager.getDamageModel(nanPlayer);
        LivingHurtEvent nanEvent = TestHarness.createHurtEvent(nanPlayer, DamageSource.outOfWorld, Float.NaN);
        EventHandler.INSTANCE.onLivingHurt(nanEvent);
        assertTrue("Event should be canceled for Float.NaN", nanEvent.isCanceled());
        assertFalse("Float.NaN must not kill player on 1.7.10", nanModel.isDead(nanPlayer));
        assertEquals(34F, nanModel.getCurrentHealth(), 0.0001F);
    }

    // =========================================================================
    // SECTION 2: DamageSource Mapping, Priority, Overflow & Fallback
    // =========================================================================

    @Test
    public void test06_DamageSourceMappingsNormalMode() {
        FirstAidConfig.hardMode = false;
        FirstAid.initServerConfig();
        FirstAidRegistryImpl reg = FirstAidRegistryImpl.INSTANCE;

        // FALL -> Standard [FEET, LEGS], shuffle=false, doNeighbours=true
        IDamageDistribution fall = reg.getDamageDistributionForSource(DamageSource.fall);
        assertTrue("FALL must be StandardDamageDistribution", fall instanceof StandardDamageDistribution);
        assertFalse(
            "FALL must not shuffle",
            ((Boolean) TestHarness.getField(StandardDamageDistribution.class, fall, "shuffle")).booleanValue());
        assertTrue(
            "FALL must doNeighbours",
            ((Boolean) TestHarness.getField(StandardDamageDistribution.class, fall, "doNeighbours")).booleanValue());

        // HOT_FLOOR ("hotFloor") -> Standard [FEET, LEGS]
        IDamageDistribution hotFloor = reg.getDamageDistributionForSource(new DamageSource("hotFloor"));
        assertTrue("hotFloor must be StandardDamageDistribution", hotFloor instanceof StandardDamageDistribution);

        // ANVIL -> Standard [HEAD], shuffle=false, doNeighbours=true
        IDamageDistribution anvil = reg.getDamageDistributionForSource(DamageSource.anvil);
        assertTrue("ANVIL must be StandardDamageDistribution", anvil instanceof StandardDamageDistribution);
        assertFalse(
            ((Boolean) TestHarness.getField(StandardDamageDistribution.class, anvil, "shuffle")).booleanValue());
        assertTrue(
            ((Boolean) TestHarness.getField(StandardDamageDistribution.class, anvil, "doNeighbours")).booleanValue());

        // LIGHTNING_BOLT ("lightningBolt") -> Standard [HEAD, CHEST(LEFT_ARM, RIGHT_ARM)], shuffle=true,
        // doNeighbours=true
        IDamageDistribution lightning = reg.getDamageDistributionForSource(new DamageSource("lightningBolt"));
        assertTrue("lightningBolt must be StandardDamageDistribution", lightning instanceof StandardDamageDistribution);
        assertTrue(
            "lightningBolt must ignoreOrder (shuffle=true)",
            ((Boolean) TestHarness.getField(StandardDamageDistribution.class, lightning, "shuffle")).booleanValue());
        assertTrue(
            "lightningBolt must doNeighbours",
            ((Boolean) TestHarness.getField(StandardDamageDistribution.class, lightning, "doNeighbours"))
                .booleanValue());

        // MAGIC -> Random ANY_KILL
        assertSame(
            "MAGIC must map to ANY_KILL",
            RandomDamageDistribution.ANY_KILL,
            reg.getDamageDistributionForSource(DamageSource.magic));

        // hardMode=false: STARVE, DROWN, IN_WALL, CRAMMING -> ANY_NOKILL
        assertSame(
            "STARVE (normal) must map to ANY_NOKILL",
            RandomDamageDistribution.ANY_NOKILL,
            reg.getDamageDistributionForSource(DamageSource.starve));
        assertSame(
            "DROWN (normal) must map to ANY_NOKILL",
            RandomDamageDistribution.ANY_NOKILL,
            reg.getDamageDistributionForSource(DamageSource.drown));
        assertSame(
            "IN_WALL must map to ANY_NOKILL",
            RandomDamageDistribution.ANY_NOKILL,
            reg.getDamageDistributionForSource(DamageSource.inWall));
        assertSame(
            "CRAMMING must map to ANY_NOKILL",
            RandomDamageDistribution.ANY_NOKILL,
            reg.getDamageDistributionForSource(new DamageSource("cramming")));

        // Explosion dynamic -> EqualDamageDistribution(tryNoKill=false, reductionMultiplier=0.8F)
        DamageSource explosion = new DamageSource("explosion.test").setExplosion();
        IDamageDistribution expDist = reg.getDamageDistributionForSource(explosion);
        assertTrue("Explosion must map to EqualDamageDistribution", expDist instanceof EqualDamageDistribution);
        assertTrue("EqualDamageDistribution must skipGlobalPotionModifiers", expDist.skipGlobalPotionModifiers());
        assertFalse(
            ((Boolean) TestHarness.getField(EqualDamageDistribution.class, expDist, "tryNoKill")).booleanValue());
        assertEquals(
            0.8F,
            ((Float) TestHarness.getField(EqualDamageDistribution.class, expDist, "reductionMultiplier")).floatValue(),
            0.0001F);

        // Fallback default depends on useFriendlyRandomDistribution
        FirstAidConfig.useFriendlyRandomDistribution = false;
        FirstAid.initServerConfig();
        assertSame(RandomDamageDistribution.NEAREST_KILL, reg.getDamageDistribution(DamageSource.generic));

        FirstAidConfig.useFriendlyRandomDistribution = true;
        FirstAid.initServerConfig();
        assertSame(RandomDamageDistribution.NEAREST_NOKILL, reg.getDamageDistribution(DamageSource.generic));
    }

    @Test
    public void test07_DamageSourceMappingsHardMode() {
        TestHarness.resetState();
        FirstAidConfig.hardMode = true;
        FirstAid.initServerConfig();
        // Re-register defaults with hardMode=true
        FirstAidRegistryImpl reg = FirstAidRegistryImpl.INSTANCE;
        ((Map<?, ?>) TestHarness.getField(FirstAidRegistryImpl.class, reg, "distributionMap")).clear();
        ((List<?>) TestHarness.getField(FirstAidRegistryImpl.class, reg, "dynamicDistributions")).clear();
        ((com.google.common.collect.Multimap<?, ?>) TestHarness
            .getField(FirstAidRegistryImpl.class, reg, "rawDebuffMap")).clear();
        TestHarness.setField(FirstAidRegistryImpl.class, reg, "bakedDebuffMap", null);
        TestHarness.setField(FirstAidRegistryImpl.class, reg, "registrationAllowed", Boolean.TRUE);
        RegistryManager.registerDefaults();

        // STARVE -> Standard [CHEST(BODY)], shuffle=false, doNeighbours=false
        IDamageDistribution starve = reg.getDamageDistributionForSource(DamageSource.starve);
        assertTrue(
            "STARVE (hardMode) must be StandardDamageDistribution",
            starve instanceof StandardDamageDistribution);
        assertFalse(
            ((Boolean) TestHarness.getField(StandardDamageDistribution.class, starve, "shuffle")).booleanValue());
        assertFalse(
            "STARVE (hardMode) must disable neighbour overflow",
            ((Boolean) TestHarness.getField(StandardDamageDistribution.class, starve, "doNeighbours")).booleanValue());

        // DROWN -> Standard [CHEST(BODY), HEAD(HEAD)], shuffle=true, doNeighbours=false
        IDamageDistribution drown = reg.getDamageDistributionForSource(DamageSource.drown);
        assertTrue("DROWN (hardMode) must be StandardDamageDistribution", drown instanceof StandardDamageDistribution);
        assertTrue(
            "DROWN (hardMode) must ignoreOrder (shuffle=true)",
            ((Boolean) TestHarness.getField(StandardDamageDistribution.class, drown, "shuffle")).booleanValue());
        assertFalse(
            "DROWN (hardMode) must disable neighbour overflow",
            ((Boolean) TestHarness.getField(StandardDamageDistribution.class, drown, "doNeighbours")).booleanValue());
    }

    @Test
    public void test08_NeighborOverflowFallbackAndEventCancel() {
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);

        // FALL (8 HP in feet + 8 HP in legs = 16 HP) -> 18 damage overflows 2 HP into BODY
        IDamageDistribution fall = FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(DamageSource.fall);
        float left = DamageDistribution.handleDamageTaken(fall, model, 18F, player, DamageSource.fall, false, true);
        assertEquals(0F, left, 0.0001F);
        assertEquals(0F, model.LEFT_FOOT.currentHealth, 0.0001F);
        assertEquals(0F, model.RIGHT_FOOT.currentHealth, 0.0001F);
        assertEquals(0F, model.LEFT_LEG.currentHealth, 0.0001F);
        assertEquals(0F, model.RIGHT_LEG.currentHealth, 0.0001F);
        assertEquals("2 overflow damage from legs must reach BODY", 4F, model.BODY.currentHealth, 0.0001F);

        // doNeighbours = false stops overflow
        TestHarness.TestPlayerMP p2 = TestHarness.createServerPlayer(serverWorld, "NoNeighbour");
        AbstractPlayerDamageModel m2 = PlayerDataManager.getDamageModel(p2);
        StandardDamageDistribution headOnlyNoOverflow = new StandardDamageDistribution(
            Collections.singletonList(
                Pair.of(
                    Integer.valueOf(EnumPlayerPart.ARMOR_SLOT_HELMET),
                    new EnumPlayerPart[] { EnumPlayerPart.HEAD })),
            false,
            false);
        float rem = headOnlyNoOverflow.distributeDamage(10F, p2, DamageSource.generic, false);
        assertEquals(6F, rem, 0.0001F);
        assertEquals(0F, m2.HEAD.currentHealth, 0.0001F);
        assertEquals("BODY must remain untouched when doNeighbours=false", 6F, m2.BODY.currentHealth, 0.0001F);

        // Fallback to NEAREST_KILL when ANY_NOKILL leaves damage
        TestHarness.TestPlayerMP p3 = TestHarness.createServerPlayer(serverWorld, "FallbackKill");
        AbstractPlayerDamageModel m3 = PlayerDataManager.getDamageModel(p3);
        // Drain all non-critical parts to 0, leave HEAD=1, BODY=1 -> ANY_NOKILL cannot damage anything, must fallback
        // to NEAREST_KILL
        m3.LEFT_ARM.currentHealth = 0F;
        m3.RIGHT_ARM.currentHealth = 0F;
        m3.LEFT_LEG.currentHealth = 0F;
        m3.RIGHT_LEG.currentHealth = 0F;
        m3.LEFT_FOOT.currentHealth = 0F;
        m3.RIGHT_FOOT.currentHealth = 0F;
        m3.HEAD.currentHealth = 1F;
        m3.BODY.currentHealth = 1F;
        float fallbackLeft = DamageDistribution
            .handleDamageTaken(RandomDamageDistribution.ANY_NOKILL, m3, 2F, p3, DamageSource.starve, false, true);
        assertEquals(0F, fallbackLeft, 0.0001F);
        assertTrue("Fallback to NEAREST_KILL must kill player when no-kill cannot absorb", m3.isDead(p3));

        // FirstAidLivingDamageEvent cancellation restores exact beforeCache
        TestHarness.TestPlayerMP p4 = TestHarness.createServerPlayer(serverWorld, "CancelEvent");
        AbstractPlayerDamageModel m4 = PlayerDataManager.getDamageModel(p4);
        int busID = ((Integer) TestHarness.getField(EventBus.class, MinecraftForge.EVENT_BUS, "busID")).intValue();
        ListenerList listeners = new FirstAidLivingDamageEvent(p4, m4, m4, DamageSource.anvil, 0F).getListenerList();
        IEventListener cancelListener = new IEventListener() {

            @Override
            public void invoke(Event rawEvent) {
                if (rawEvent instanceof FirstAidLivingDamageEvent) {
                    FirstAidLivingDamageEvent e = (FirstAidLivingDamageEvent) rawEvent;
                    if (e.entityPlayer == p4) {
                        e.setCanceled(true);
                    }
                }
            }
        };
        listeners.register(busID, EventPriority.NORMAL, cancelListener);
        try {
            float res = DamageDistribution.handleDamageTaken(
                RandomDamageDistribution.NEAREST_KILL,
                m4,
                5F,
                p4,
                DamageSource.generic,
                false,
                true);
            assertEquals(0F, res, 0.0001F);
            assertEquals(34F, m4.getCurrentHealth(), 0.0001F);
        } finally {
            listeners.unregister(busID, cancelListener);
        }
    }

    @Test
    public void test09_PlayerSizeHelperBoxes() {
        // Normal boxes: FEET [0,0.15], LEGS [0.15,0.45], CHEST [0.45,0.8], HEAD [0.8,1.0]
        Map<Integer, AABBAlignedBoundingBox> normal = PlayerSizeHelper.getBoxes(player);
        assertEquals(4, normal.size());
        // Player AABB is y=[0.0, 1.8]:
        // HEAD: [1.44, 1.80], CHEST: [0.81, 1.44], LEGS: [0.27, 0.81], FEET: [0.0, 0.27]
        Entity arrowHead = TestHarness.createDummyProjectile(serverWorld, 1.5, 1.7);
        arrowHead.posX = 0;
        arrowHead.posY = 1.6;
        arrowHead.posZ = -1.0;
        arrowHead.motionX = 0;
        arrowHead.motionY = 0;
        arrowHead.motionZ = 2.0;
        assertEquals(
            Integer.valueOf(EnumPlayerPart.ARMOR_SLOT_HELMET),
            PlayerSizeHelper.getSlotTypeForProjectileHit(arrowHead, player));

        Entity arrowFeet = TestHarness.createDummyProjectile(serverWorld, 0.05, 0.15);
        arrowFeet.posX = 0;
        arrowFeet.posY = 0.1;
        arrowFeet.posZ = -1.0;
        arrowFeet.motionX = 0;
        arrowFeet.motionY = 0;
        arrowFeet.motionZ = 2.0;
        assertEquals(
            Integer.valueOf(EnumPlayerPart.ARMOR_SLOT_BOOTS),
            PlayerSizeHelper.getSlotTypeForProjectileHit(arrowFeet, player));
    }

    // =========================================================================
    // SECTION 3: Locational Armor, Enchantments, Resistance & Durability
    // =========================================================================

    @Test
    public void test10_LocationalArmorMultipliersOffsetsLinear1710AndDurability() {
        // Multipliers & offsets from 1.12.2 spec
        assertEquals(6.0D, ArmorUtils.getArmorMultiplier(EnumPlayerPart.ARMOR_SLOT_HELMET), 0.0001D);
        assertEquals(1.0D, ArmorUtils.getArmorOffset(EnumPlayerPart.ARMOR_SLOT_HELMET), 0.0001D);
        assertEquals(2.5D, ArmorUtils.getArmorMultiplier(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE), 0.0001D);
        assertEquals(0.0D, ArmorUtils.getArmorOffset(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE), 0.0001D);
        assertEquals(3.0D, ArmorUtils.getArmorMultiplier(EnumPlayerPart.ARMOR_SLOT_LEGGINGS), 0.0001D);
        assertEquals(0.0D, ArmorUtils.getArmorOffset(EnumPlayerPart.ARMOR_SLOT_LEGGINGS), 0.0001D);
        assertEquals(6.0D, ArmorUtils.getArmorMultiplier(EnumPlayerPart.ARMOR_SLOT_BOOTS), 0.0001D);
        assertEquals(0.0D, ArmorUtils.getArmorOffset(EnumPlayerPart.ARMOR_SLOT_BOOTS), 0.0001D);

        assertEquals(0.0D, ArmorUtils.applyArmorModifier(EnumPlayerPart.ARMOR_SLOT_HELMET, 0.0D), 0.0001D);
        assertEquals(19.0D, ArmorUtils.applyArmorModifier(EnumPlayerPart.ARMOR_SLOT_HELMET, 3.0D), 0.0001D);
        assertEquals(20.0D, ArmorUtils.applyArmorModifier(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, 8.0D), 0.0001D);
        assertEquals(18.0D, ArmorUtils.applyArmorModifier(EnumPlayerPart.ARMOR_SLOT_LEGGINGS, 6.0D), 0.0001D);
        assertEquals(18.0D, ArmorUtils.applyArmorModifier(EnumPlayerPart.ARMOR_SLOT_BOOTS, 3.0D), 0.0001D);

        // Diamond helmet: damageReduceAmount=3 -> 3*6 + 1 = 19 armor
        // Settled 1.7.10 linear formula: damage * (25 - min(20, 19)) / 25 = 10 * 6 / 25 = 2.4F
        // Durability deduction: max(1, (int) damage) = 10
        DamageSource blockable = new DamageSource("mob");
        ItemStack helmet = new ItemStack(Items.diamond_helmet);
        player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_HELMET] = helmet;
        float reduced = ArmorUtils.applyArmor(player, helmet, blockable, 10.0D, EnumPlayerPart.ARMOR_SLOT_HELMET);
        assertEquals(2.4F, reduced, 0.001F);
        assertEquals("1.12.2 armor durability deduction is max(1, (int) damage)", 10, helmet.getItemDamage());

        // Small damage 0.5 -> durability deduction is still at least 1
        ItemStack boots = new ItemStack(Items.diamond_boots);
        ArmorUtils.applyArmor(player, boots, blockable, 0.5D, EnumPlayerPart.ARMOR_SLOT_BOOTS);
        assertEquals(1, boots.getItemDamage());
    }

    @Test
    public void test11_EnchantmentHandlingLocalGlobalAndFeatherFallingOverride() {
        // LOCAL_ENCHANTMENTS with 1.7.10 randomized EPF [0.5, 1.0]:
        // Protection IV on helmet -> calcModifierDamage(4, generic) = 5 -> *4 = 20 -> k in [10, 20] -> dmg in [2.0,
        // 6.0]
        FirstAidConfig.enchantmentHandling.armorEnchantmentMode = FirstAidConfig.ArmorEnchantmentMode.LOCAL_ENCHANTMENTS;
        FirstAidConfig.enchantmentHandling.enchantmentMultiplier = 4;
        FirstAid.initServerConfig();

        ItemStack helmet = new ItemStack(Items.diamond_helmet);
        helmet.addEnchantment(Enchantment.protection, 4);
        int rawProtTotal = Math.min(25, Enchantment.protection.calcModifierDamage(4, DamageSource.generic) * 4);
        int minProtK = Math.min(20, (rawProtTotal + 1) >> 1);
        int maxProtK = Math.min(20, ((rawProtTotal + 1) >> 1) + (rawProtTotal >> 1));
        float minProtDmg = 10F * (25 - maxProtK) / 25F;
        float maxProtDmg = 10F * (25 - minProtK) / 25F;
        for (int i = 0; i < 20; i++) {
            float actualProtDmg = ArmorUtils.applyEnchantmentModifiers(player, helmet, DamageSource.generic, 10F);
            assertTrue(
                "Prot IV local damage must stay within 1.7.10 EPF range [" + minProtDmg + ", " + maxProtDmg + "]",
                actualProtDmg >= minProtDmg - 0.001F && actualProtDmg <= maxProtDmg + 0.001F);
        }

        // Feather Falling IV override -> multiplier = 1 (not 4): rawFF = 18 -> k in [9, 18] -> dmg in [2.8, 6.4]
        ItemStack boots = new ItemStack(Items.diamond_boots);
        boots.addEnchantment(Enchantment.featherFalling, 4);
        int rawFFTotal = Math.min(25, Enchantment.featherFalling.calcModifierDamage(4, DamageSource.fall));
        int minFFK = Math.min(20, (rawFFTotal + 1) >> 1);
        int maxFFK = Math.min(20, ((rawFFTotal + 1) >> 1) + (rawFFTotal >> 1));
        float minFFDmg = 10F * (25 - maxFFK) / 25F;
        float maxFFDmg = 10F * (25 - minFFK) / 25F;
        for (int i = 0; i < 20; i++) {
            float actualFFDmg = ArmorUtils.applyEnchantmentModifiers(player, boots, DamageSource.fall, 10F);
            assertTrue(
                "feather_falling must use multiplierOverride=1 within 1.7.10 EPF range [" + minFFDmg
                    + ", "
                    + maxFFDmg
                    + "]",
                actualFFDmg >= minFFDmg - 0.001F && actualFFDmg <= maxFFDmg + 0.001F);
        }

        // GLOBAL_ENCHANTMENTS: sums across all 4 armor slots without multiplier
        FirstAidConfig.enchantmentHandling.armorEnchantmentMode = FirstAidConfig.ArmorEnchantmentMode.GLOBAL_ENCHANTMENTS;
        FirstAid.initServerConfig();
        player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_HELMET] = helmet;
        player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_BOOTS] = null;
        // Even passing null local stack, global reads armorInventory
        float globalDmg = ArmorUtils.applyEnchantmentModifiers(player, null, DamageSource.generic, 10F);
        assertTrue("GLOBAL_ENCHANTMENTS must reduce damage from other worn armor slots", globalDmg < 10F);

        // isDamageAbsolute bypasses enchantments
        assertEquals(10F, ArmorUtils.applyEnchantmentModifiers(player, helmet, DamageSource.starve, 10F), 0.001F);
    }

    @Test
    public void test12_ResistanceReductionPercentPerLevel() {
        // Default: 20% per level. Resistance II (amp=1) -> 40% reduction -> 60% remaining
        player.addPotionEffect(new PotionEffect(Potion.resistance.id, 200, 1));
        assertEquals(6.0F, ArmorUtils.applyGlobalPotionModifiers(player, DamageSource.generic, 10F), 0.001F);

        // Custom: 10% per level. Resistance II (amp=1) -> 20% reduction -> 80% remaining
        FirstAidConfig.externalHealing.resistanceReductionPercentPerLevel = 10;
        FirstAid.initServerConfig();
        assertEquals(8.0F, ArmorUtils.applyGlobalPotionModifiers(player, DamageSource.generic, 10F), 0.001F);

        // Bypassed by outOfWorld and isDamageAbsolute
        assertEquals(10F, ArmorUtils.applyGlobalPotionModifiers(player, DamageSource.outOfWorld, 10F), 0.001F);
        assertEquals(10F, ArmorUtils.applyGlobalPotionModifiers(player, DamageSource.starve, 10F), 0.001F);
    }

    // =========================================================================
    // SECTION 4: PartHealer, Items, HealthDistribution, Sleep, Regen, Debuffs
    // =========================================================================

    @Test
    public void test13_PartHealerAndDefaultItems() {
        // Bandage: 4 heals, 18s (360 ticks) per heal, 2500ms applyTime, maxStackSize 16
        ItemStack bandageStack = new ItemStack(FirstAidItems.BANDAGE);
        assertEquals(16, FirstAidItems.BANDAGE.getItemStackLimit(bandageStack));
        AbstractPartHealer bandageHealer = FirstAidRegistryImpl.INSTANCE.getPartHealer(bandageStack);
        assertNotNull(bandageHealer);
        assertEquals(4, bandageHealer.maxHeal);
        assertEquals(360, bandageHealer.ticksPerHeal);
        assertEquals(Integer.valueOf(2500), FirstAidRegistryImpl.INSTANCE.getPartHealingTime(bandageStack));

        // Plaster: 2 heals, 22s (440 ticks) per heal, 3000ms applyTime, maxStackSize 16
        ItemStack plasterStack = new ItemStack(FirstAidItems.PLASTER);
        assertEquals(16, FirstAidItems.PLASTER.getItemStackLimit(plasterStack));
        AbstractPartHealer plasterHealer = FirstAidRegistryImpl.INSTANCE.getPartHealer(plasterStack);
        assertNotNull(plasterHealer);
        assertEquals(2, plasterHealer.maxHeal);
        assertEquals(440, plasterHealer.ticksPerHeal);
        assertEquals(Integer.valueOf(3000), FirstAidRegistryImpl.INSTANCE.getPartHealingTime(plasterStack));

        // PartHealer tick progression
        PartHealer h = new PartHealer(5, 2, bandageStack);
        for (int i = 0; i < 4; i++) {
            assertFalse(h.tick());
        }
        assertTrue(h.tick());
        assertEquals(1, h.getHealsDone());
        assertEquals(0, h.getTicksPassed());
        assertFalse(h.hasFinished());
        for (int i = 0; i < 4; i++) {
            assertFalse(h.tick());
        }
        assertTrue(h.tick());
        assertEquals(2, h.getHealsDone());
        assertTrue(h.hasFinished());
        assertFalse(h.tick());

        // Morphine item & potion properties
        ItemStack morphineStack = new ItemStack(FirstAidItems.MORPHINE);
        assertEquals(16, FirstAidItems.MORPHINE.getItemStackLimit(morphineStack));
        assertEquals(EnumAction.eat, FirstAidItems.MORPHINE.getItemUseAction(morphineStack));
        assertEquals(40, FirstAidItems.MORPHINE.getMaxItemUseDuration(morphineStack));
        PlayerDamageModel morphineModel = PlayerDamageModel.create();
        for (int i = 0; i < 50; i++) {
            morphineModel.applyMorphine();
            int dur = morphineModel.getMorphineTicks();
            assertTrue("Morphine duration must be in [4200, 5400], got " + dur, dur >= 4200 && dur <= 5400);
            assertEquals("Morphine duration step must be 300 ticks (15s)", 0, (dur - 4200) % 300);
        }
        // Morphine potion: not bad effect, color 0xDDDDDD (CommonProxy/ClientProxy), not curable by milk
        assertFalse(FirstAid.MORPHINE.isBadEffect());
        assertEquals(0xDDDDDD, FirstAid.MORPHINE.getLiquidColor());
        // [EXPECTED_1710_DIFF] Forge 1.7.10 lacks Potion.getCurativeItems(), so createMorphineEffect clears curative
        // items directly and PlayerDamageModel.tick() strips milk from /effect-applied PotionEffects on the server.
        assertTrue(
            "createMorphineEffect must not be curable by milk",
            FirstAidPotion.createMorphineEffect(4200)
                .getCurativeItems()
                .isEmpty());
        PotionEffect rawMorphineEffect = new PotionEffect(FirstAid.MORPHINE.id, 4200, 0);
        player.addPotionEffect(rawMorphineEffect);
        PlayerDataManager.getDamageModel(player)
            .tick(serverWorld, player);
        assertTrue(
            "Server tick must strip curative items from raw Morphine PotionEffect",
            player.getActivePotionEffect(FirstAid.MORPHINE)
                .getCurativeItems()
                .isEmpty());
    }

    @Test
    public void test14_HealthDistributionSleepHealingAndLivingHealEvent() {
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        // Damage HEAD by 2 (missing 2) and BODY by 4 (missing 4); other 6 parts full (missing 0)
        model.HEAD.currentHealth = 2F;
        model.BODY.currentHealth = 2F;

        // distributeHealth(4F): full parts take 0, HEAD gets 2 (full), BODY gets remaining 2 -> HEAD=4, BODY=4
        HealthDistribution.distributeHealth(4F, player, true);
        assertEquals(4F, model.HEAD.currentHealth, 0.001F);
        assertEquals(4F, model.BODY.currentHealth, 0.001F);
        assertEquals(
            1,
            TestHarness.NETWORK.getSentOfType(MessageAddHealth.class)
                .size());

        // Sleep healing: 0.07 * 34 = 2.38 -> rounds to 2 HP, with 20-tick sleepBlockTicks cooldown
        model.HEAD.currentHealth = 1F;
        model.BODY.currentHealth = 1F;
        float beforeSleep = model.getCurrentHealth();
        model.sleepHeal(player);
        assertEquals(beforeSleep + 2F, model.getCurrentHealth(), 0.001F);
        // Second call within 20 ticks must be blocked
        model.sleepHeal(player);
        assertEquals(
            "sleepBlockTicks must block duplicate sleepHeal",
            beforeSleep + 2F,
            model.getCurrentHealth(),
            0.001F);

        // LivingHealEvent: canceled, multiplied by otherRegenMultiplier (0.75D)
        model.HEAD.currentHealth = 1F;
        model.BODY.currentHealth = 6F;
        LivingHealEvent healEvent = new LivingHealEvent(player, 4F) {

            @Override
            public boolean isCancelable() {
                return true;
            }
        };
        EventHandler.INSTANCE.onLivingHeal(healEvent);
        assertTrue("LivingHealEvent must be canceled", healEvent.isCanceled());
        assertEquals("4F * 0.75D = 3F healed onto HEAD (1 -> 4)", 4F, model.HEAD.currentHealth, 0.001F);

        // allowOtherHealingItems = false blocks all external healing
        FirstAidConfig.externalHealing.allowOtherHealingItems = false;
        FirstAid.initServerConfig();
        model.HEAD.currentHealth = 1F;
        LivingHealEvent blockedHeal = new LivingHealEvent(player, 4F) {

            @Override
            public boolean isCancelable() {
                return true;
            }
        };
        EventHandler.INSTANCE.onLivingHeal(blockedHeal);
        assertTrue(blockedHeal.isCanceled());
        assertEquals(1F, model.HEAD.currentHealth, 0.001F);
    }

    @Test
    public void test15_DebuffThresholdsLevelsTimingAndMorphineSuppression() {
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);

        // 1) HEAD OnHit blindness ([2F, 1F] -> [160, 80] + heartbeat) and nausea ([3F, 2F] -> [320, 240])
        model.HEAD.damage(1.5F, player, true);
        PotionEffect blind = player.getActivePotionEffect(Potion.blindness);
        assertNotNull("HEAD 1.5 dmg must trigger blindness (>=1F)", blind);
        assertEquals(80, blind.getDuration());
        assertNull("HEAD 1.5 dmg must NOT trigger nausea (<2F)", player.getActivePotionEffect(Potion.confusion));
        assertFalse(
            "HEAD blindness must send MessagePlayHurtSound",
            TestHarness.NETWORK.getSentOfType(MessagePlayHurtSound.class)
                .isEmpty());

        player.clearActivePotions();
        model.HEAD.currentHealth = 4F;
        model.HEAD.damage(3.0F, player, true);
        assertEquals(
            160,
            player.getActivePotionEffect(Potion.blindness)
                .getDuration());
        assertEquals(
            320,
            player.getActivePotionEffect(Potion.confusion)
                .getDuration());

        // 2) BODY OnHit nausea ([4F, 2F] -> [320, 160]) & Constant weakness ([0.25F, 0.50F] -> strength [2, 1], amp [1,
        // 0])
        player.clearActivePotions();
        model.BODY.damage(2.0F, player, true); // 4/6 = 0.667 -> no weakness, nausea 160
        assertEquals(
            160,
            player.getActivePotionEffect(Potion.confusion)
                .getDuration());
        model.tick(serverWorld, player);
        assertNull("BODY at 66.7% HP must not trigger weakness", player.getActivePotionEffect(Potion.weakness));

        // Drop BODY to 2/6 = 0.333 (< 0.50F, >= 0.25F) -> weakness I (amp 0), duration 169
        model.BODY.damage(2.0F, player, true);
        model.tick(serverWorld, player);
        PotionEffect weak1 = player.getActivePotionEffect(Potion.weakness);
        assertNotNull(weak1);
        assertEquals(0, weak1.getAmplifier());
        assertEquals(169, weak1.getDuration());

        // Drop BODY to 1/6 = 0.167 (< 0.25F) -> weakness II (amp 1), duration 169
        model.BODY.damage(1.0F, player, true);
        model.tick(serverWorld, player);
        PotionEffect weak2 = player.getActivePotionEffect(Potion.weakness);
        assertNotNull(weak2);
        assertEquals(1, weak2.getAmplifier());
        assertEquals(169, weak2.getDuration());

        // 3) ARMS Shared Constant mining_fatigue ([0.25F, 0.50F, 0.75F] -> strength [3, 2, 1])
        player.clearActivePotions();
        model.BODY.currentHealth = 6F;
        model.BODY.heal(0.01F, player, true);
        model.LEFT_ARM.currentHealth = 1F; // 0.25
        model.RIGHT_ARM.currentHealth = 1F; // 0.25 -> avg 0.25 (strict <: <0.50 -> strength 2 -> amp 1)
        model.LEFT_ARM.damage(0.01F, player, true); // avg ~0.24875 < 0.25 -> strength 3 -> amp 2
        model.tick(serverWorld, player);
        PotionEffect mf = player.getActivePotionEffect(Potion.digSlowdown);
        assertNotNull("ARMS avg < 0.25 must trigger mining_fatigue III (amp 2)", mf);
        assertEquals(2, mf.getAmplifier());
        assertEquals(169, mf.getDuration());

        // 4) LEGS_AND_FEET Shared Constant slowness ([0.35F, 0.6F, 0.8F] -> strength [3, 2, 1])
        player.clearActivePotions();
        model.LEFT_LEG.currentHealth = 2F;
        model.RIGHT_LEG.currentHealth = 2F;
        model.LEFT_FOOT.currentHealth = 2F;
        model.RIGHT_FOOT.currentHealth = 2F; // avg = 0.50 (< 0.6F, >= 0.35F -> strength 2 -> amp 1)
        model.LEFT_FOOT.damage(0.01F, player, true);
        model.tick(serverWorld, player);
        PotionEffect slow = player.getActivePotionEffect(Potion.moveSlowdown);
        assertNotNull("LEGS_AND_FEET avg < 0.60 must trigger slowness II (amp 1)", slow);
        assertEquals(1, slow.getAmplifier());
        assertEquals(169, slow.getDuration());

        // 5) Morphine suppresses constant/shared debuffs on tick
        player.clearActivePotions();
        player.addPotionEffect(new PotionEffect(FirstAid.MORPHINE.id, 200, 0));
        for (int i = 0; i < 85; i++) {
            model.tick(serverWorld, player);
        }
        assertNull("Morphine must suppress slowness", player.getActivePotionEffect(Potion.moveSlowdown));
        assertNull("Morphine must suppress mining_fatigue", player.getActivePotionEffect(Potion.digSlowdown));
    }

    // =========================================================================
    // SECTION 5: Packets, Config Defaults, Command, Chest Loot, UI/HUD/GUI
    // =========================================================================

    @Test
    public void test16_AllEightNetworkPacketsRoundtripAndValidation() {
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        model.HEAD.currentHealth = 2.5F;

        // 1. MessageUpdatePart
        ByteBuf buf1 = Unpooled.buffer();
        new MessageUpdatePart(model.HEAD).toBytes(buf1);
        MessageUpdatePart m1 = new MessageUpdatePart();
        m1.fromBytes(buf1);
        assertEquals(
            EnumPlayerPart.HEAD.id,
            ((Byte) TestHarness.getField(MessageUpdatePart.class, m1, "id")).byteValue());
        assertEquals(
            2.5F,
            ((Float) TestHarness.getField(MessageUpdatePart.class, m1, "currentHealth")).floatValue(),
            0.0001F);

        // [EXPECTED_1710_DIFF] Negative validation on MessageUpdatePart fail-safely drops packet in Handler without
        // throwing inside Netty pipeline
        CommonProxy prevProxy = FirstAid.proxy;
        final boolean[] called = new boolean[] { false };
        FirstAid.proxy = new CommonProxy() {

            @Override
            public void handleUpdatePart(EnumPlayerPart part, int maxHealth, float absorption, float currentHealth) {
                called[0] = true;
            }
        };
        try {
            new MessageUpdatePart.Handler()
                .onMessage(new MessageUpdatePart((byte) 1, 4, 0F, -1F), TestHarness.createServerContext(player));
            assertFalse("MessageUpdatePart.Handler must drop negative currentHealth safely", called[0]);
        } finally {
            FirstAid.proxy = prevProxy;
        }

        // 2. MessageApplyHealingItem
        ByteBuf buf2 = Unpooled.buffer();
        new MessageApplyHealingItem(EnumPlayerPart.LEFT_LEG).toBytes(buf2);
        MessageApplyHealingItem m2 = new MessageApplyHealingItem();
        m2.fromBytes(buf2);
        assertEquals(EnumPlayerPart.LEFT_LEG, TestHarness.getField(MessageApplyHealingItem.class, m2, "part"));

        // 3. MessageConfiguration
        ByteBuf buf3 = Unpooled.buffer();
        MessageConfiguration.createFromActiveConfig(model)
            .toBytes(buf3);
        MessageConfiguration m3 = new MessageConfiguration();
        m3.fromBytes(buf3);
        assertNotNull(TestHarness.getField(MessageConfiguration.class, m3, "playerDamageModel"));

        // 4. MessageApplyAbsorption
        ByteBuf buf4 = Unpooled.buffer();
        new MessageApplyAbsorption(8.0F).toBytes(buf4);
        MessageApplyAbsorption m4 = new MessageApplyAbsorption();
        m4.fromBytes(buf4);
        assertEquals(
            8.0F,
            ((Float) TestHarness.getField(MessageApplyAbsorption.class, m4, "amount")).floatValue(),
            0.0001F);

        // 5. MessageAddHealth
        ByteBuf buf5 = Unpooled.buffer();
        float[] heals = new float[] { 1F, 0F, 0.5F, 0F, 2F, 0F, 0F, 0.25F };
        new MessageAddHealth(heals).toBytes(buf5);
        MessageAddHealth m5 = new MessageAddHealth();
        m5.fromBytes(buf5);
        assertArrayEquals(heals, (float[]) TestHarness.getField(MessageAddHealth.class, m5, "table"), 0.0001F);

        // 6. MessagePlayHurtSound
        ByteBuf buf6 = Unpooled.buffer();
        new MessagePlayHurtSound("firstaid:debuff.heartbeat", 160).toBytes(buf6);
        MessagePlayHurtSound m6 = new MessagePlayHurtSound();
        m6.fromBytes(buf6);
        assertEquals("firstaid:debuff.heartbeat", TestHarness.getField(MessagePlayHurtSound.class, m6, "soundName"));
        assertEquals(160, ((Integer) TestHarness.getField(MessagePlayHurtSound.class, m6, "duration")).intValue());

        // 7. MessageClientRequest (TUTORIAL_COMPLETE & REQUEST_REFRESH)
        assertEquals(2, MessageClientRequest.Type.values().length);
        ByteBuf buf7 = Unpooled.buffer();
        new MessageClientRequest(MessageClientRequest.Type.TUTORIAL_COMPLETE).toBytes(buf7);
        MessageClientRequest m7 = new MessageClientRequest();
        m7.fromBytes(buf7);
        assertEquals(
            MessageClientRequest.Type.TUTORIAL_COMPLETE,
            TestHarness.getField(MessageClientRequest.class, m7, "type"));

        // 8. MessageSyncDamageModel
        ByteBuf buf8 = Unpooled.buffer();
        new MessageSyncDamageModel(model, true).toBytes(buf8);
        MessageSyncDamageModel m8 = new MessageSyncDamageModel();
        m8.fromBytes(buf8);
        assertTrue(((Boolean) TestHarness.getField(MessageSyncDamageModel.class, m8, "scaleMaxHealth")).booleanValue());
    }

    @Test
    public void test17_AllFirstAidConfigDefaultsAndEnums() {
        // Top-level defaults
        assertTrue(FirstAidConfig.enableSoundSystem);
        assertFalse(FirstAidConfig.scaleMaxHealth);
        assertTrue(FirstAidConfig.capMaxHealth);
        assertTrue(FirstAidConfig.watchSetHealth);
        assertFalse(FirstAidConfig.hardMode);
        assertEquals(FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_ALL, FirstAidConfig.vanillaHealthCalculation);
        assertEquals(4, FirstAidConfig.VanillaHealthCalculationMode.values().length);
        assertFalse(FirstAidConfig.useFriendlyRandomDistribution);
        assertFalse(FirstAidConfig.debug);

        // DamageSystem
        assertEquals(4, FirstAidConfig.damageSystem.maxHealthHead);
        assertTrue(FirstAidConfig.damageSystem.causeDeathHead);
        assertEquals(4, FirstAidConfig.damageSystem.maxHealthLeftArm);
        assertEquals(4, FirstAidConfig.damageSystem.maxHealthLeftLeg);
        assertEquals(4, FirstAidConfig.damageSystem.maxHealthLeftFoot);
        assertEquals(6, FirstAidConfig.damageSystem.maxHealthBody);
        assertTrue(FirstAidConfig.damageSystem.causeDeathBody);
        assertEquals(4, FirstAidConfig.damageSystem.maxHealthRightArm);
        assertEquals(4, FirstAidConfig.damageSystem.maxHealthRightLeg);
        assertEquals(4, FirstAidConfig.damageSystem.maxHealthRightFoot);

        // InternalHealing
        assertEquals(4, FirstAidConfig.internalHealing.bandage.totalHeals);
        assertEquals(18, FirstAidConfig.internalHealing.bandage.secondsPerHeal);
        assertEquals(2500, FirstAidConfig.internalHealing.bandage.applyTime);
        assertEquals(2, FirstAidConfig.internalHealing.plaster.totalHeals);
        assertEquals(22, FirstAidConfig.internalHealing.plaster.secondsPerHeal);
        assertEquals(3000, FirstAidConfig.internalHealing.plaster.applyTime);

        // ExternalHealing
        assertFalse(FirstAidConfig.externalHealing.allowNaturalRegeneration);
        assertTrue(FirstAidConfig.externalHealing.allowOtherHealingItems);
        assertEquals(0.07D, FirstAidConfig.externalHealing.sleepHealPercentage, 0.0001D);
        assertEquals(0.75D, FirstAidConfig.externalHealing.otherRegenMultiplier, 0.0001D);
        assertEquals(0.5D, FirstAidConfig.externalHealing.naturalRegenMultiplier, 0.0001D);
        assertEquals(20, FirstAidConfig.externalHealing.resistanceReductionPercentPerLevel);

        // EnchantmentHandling
        assertEquals(
            FirstAidConfig.ArmorEnchantmentMode.LOCAL_ENCHANTMENTS,
            FirstAidConfig.enchantmentHandling.armorEnchantmentMode);
        assertEquals(4, FirstAidConfig.enchantmentHandling.enchantmentMultiplier);
        assertArrayEquals(
            new String[] { "minecraft:feather_falling" },
            FirstAidConfig.enchantmentHandling.overrideEntries.resourceLocation);
        assertArrayEquals(new int[] { 1 }, FirstAidConfig.enchantmentHandling.overrideEntries.multiplierOverride);

        // Debuffs
        assertArrayEquals(new float[] { 2F, 1F }, FirstAidConfig.debuffs.head.blindnessConditions.damageTaken, 0.0001F);
        assertArrayEquals(new int[] { 160, 80 }, FirstAidConfig.debuffs.head.blindnessConditions.debuffLength);
        assertArrayEquals(new float[] { 3F, 2F }, FirstAidConfig.debuffs.head.nauseaConditions.damageTaken, 0.0001F);
        assertArrayEquals(new int[] { 320, 240 }, FirstAidConfig.debuffs.head.nauseaConditions.debuffLength);
        assertArrayEquals(new float[] { 4F, 2F }, FirstAidConfig.debuffs.body.nauseaConditions.damageTaken, 0.0001F);
        assertArrayEquals(new int[] { 320, 160 }, FirstAidConfig.debuffs.body.nauseaConditions.debuffLength);
        assertArrayEquals(
            new float[] { 0.25F, 0.50F },
            FirstAidConfig.debuffs.body.weaknessConditions.healthPercentageLeft,
            0.0001F);
        assertArrayEquals(new int[] { 2, 1 }, FirstAidConfig.debuffs.body.weaknessConditions.debuffStrength);
        assertArrayEquals(
            new float[] { 0.25F, 0.50F, 0.75F },
            FirstAidConfig.debuffs.arms.miningFatigueConditions.healthPercentageLeft,
            0.0001F);
        assertArrayEquals(new int[] { 3, 2, 1 }, FirstAidConfig.debuffs.arms.miningFatigueConditions.debuffStrength);
        assertArrayEquals(
            new float[] { 0.35F, 0.6F, 0.8F },
            FirstAidConfig.debuffs.legsAndFeet.slownessConditions.healthPercentageLeft,
            0.0001F);
        assertArrayEquals(new int[] { 3, 2, 1 }, FirstAidConfig.debuffs.legsAndFeet.slownessConditions.debuffStrength);

        // Overlay
        assertEquals(FirstAidConfig.Overlay.VanillaHealthbarMode.HIDE, FirstAidConfig.overlay.vanillaHealthBarMode);
        assertEquals(3, FirstAidConfig.Overlay.VanillaHealthbarMode.values().length);
        assertEquals(FirstAidConfig.Overlay.OverlayMode.PLAYER_MODEL, FirstAidConfig.overlay.overlayMode);
        assertEquals(7, FirstAidConfig.Overlay.OverlayMode.values().length);
        assertEquals(FirstAidConfig.Overlay.Position.TOP_LEFT, FirstAidConfig.overlay.pos);
        assertEquals(4, FirstAidConfig.Overlay.Position.values().length);
        assertEquals(-1, FirstAidConfig.overlay.displayMode.visibleDurationTicks);
        assertTrue(FirstAidConfig.overlay.displayMode.flash);
        assertEquals(0, FirstAidConfig.overlay.xOffset);
        assertEquals(1, FirstAidConfig.overlay.yOffset);
        assertEquals(50, FirstAidConfig.overlay.alpha);
        assertEquals(FirstAidConfig.Overlay.TooltipMode.REPLACE, FirstAidConfig.overlay.armorTooltipMode);
        assertEquals(3, FirstAidConfig.Overlay.TooltipMode.values().length);
        assertTrue(FirstAidConfig.overlay.enableEasterEggs);
    }

    @Test
    public void test18_DebugDamageCommandSpec() {
        DebugDamageCommand cmd = new DebugDamageCommand();
        assertEquals("damagePlayerPart", cmd.getCommandName());

        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        cmd.processCommand(player, new String[] { "HEAD", "2", "false" });
        assertEquals(2F, model.HEAD.currentHealth, 0.0001F);
        assertFalse(
            TestHarness.NETWORK.getSentOfType(MessageSyncDamageModel.class)
                .isEmpty());

        cmd.processCommand(player, new String[] { "HEAD", "-1.5", "false" });
        assertEquals(3.5F, model.HEAD.currentHealth, 0.0001F);

        cmd.processCommand(player, new String[] { "ALL", "1", "false" });
        assertEquals(2.5F, model.HEAD.currentHealth, 0.0001F);
        assertEquals(5.0F, model.BODY.currentHealth, 0.0001F);
        assertEquals(3.0F, model.LEFT_FOOT.currentHealth, 0.0001F);

        List<?> tab1 = cmd.addTabCompletionOptions(player, new String[] { "" });
        assertEquals(9, tab1.size());
        assertTrue(tab1.contains("ALL"));
        assertTrue(tab1.contains("HEAD"));
        List<?> tab3 = cmd.addTabCompletionOptions(player, new String[] { "HEAD", "1", "" });
        assertTrue(tab3.contains("true"));
        assertTrue(tab3.contains("false"));
    }

    @Test
    public void test19_ChestLootSpec() throws Exception {
        FirstAidItems.registerDungeonLoot();

        assertLootEntry(ChestGenHooks.BONUS_CHEST, FirstAidItems.BANDAGE, 1, 3, 8);
        assertLootEntry(ChestGenHooks.BONUS_CHEST, FirstAidItems.PLASTER, 1, 5, 16);
        assertLootEntry(ChestGenHooks.BONUS_CHEST, FirstAidItems.MORPHINE, 1, 2, 4);

        for (String cat : new String[] { ChestGenHooks.STRONGHOLD_CORRIDOR, ChestGenHooks.STRONGHOLD_CROSSING,
            ChestGenHooks.MINESHAFT_CORRIDOR }) {
            assertLootEntry(cat, FirstAidItems.BANDAGE, 1, 3, 20);
            assertLootEntry(cat, FirstAidItems.PLASTER, 1, 5, 24);
            assertLootEntry(cat, FirstAidItems.MORPHINE, 1, 2, 8);
        }
    }

    @SuppressWarnings("unchecked")
    private static void assertLootEntry(String category, Item item, int min, int max, int weight) throws Exception {
        ChestGenHooks hooks = ChestGenHooks.getInfo(category);
        Field contentsField = ChestGenHooks.class.getDeclaredField("contents");
        contentsField.setAccessible(true);
        List<WeightedRandomChestContent> contents = (List<WeightedRandomChestContent>) contentsField.get(hooks);
        for (WeightedRandomChestContent entry : contents) {
            if (entry.theItemId != null && entry.theItemId.getItem() == item) {
                assertEquals(min, entry.theMinimumChanceToGenerateItem);
                assertEquals(max, entry.theMaximumChanceToGenerateItem);
                assertEquals(weight, entry.itemWeight);
                return;
            }
        }
        fail("Missing loot entry for " + item + " in " + category);
    }

    @Test
    public void test20_UiHudTutorialAndConfigGuiSpec() {
        // GuiHealthScreen dimensions
        assertEquals(256, GuiHealthScreen.X_SIZE);
        assertEquals(137, GuiHealthScreen.Y_SIZE);

        // FlashStateManager: 150ms step, stops at state 8, true when currentState % 2 == 0
        FlashStateManager flash = new FlashStateManager();
        assertTrue(flash.isPaused());
        flash.setActive(1000L);
        assertFalse(flash.update(1000L)); // state 1
        assertTrue(flash.update(1150L)); // state 2
        assertFalse(flash.update(1300L)); // state 3
        assertTrue(flash.update(1450L)); // state 4
        assertFalse(flash.update(2050L)); // state 8 -> paused
        assertTrue(flash.isPaused());

        // PlayerModelRenderer.getState
        DamageablePart part = new DamageablePart(4, false, EnumPlayerPart.LEFT_ARM);
        part.currentHealth = 4F;
        assertEquals(0, PlayerModelRenderer.getState(part, false));
        part.currentHealth = 3.5F; // 0.875
        assertEquals(1, PlayerModelRenderer.getState(part, false));
        assertEquals(2, PlayerModelRenderer.getState(part, true));
        part.currentHealth = 2.5F; // 0.625
        assertEquals(2, PlayerModelRenderer.getState(part, false));
        part.currentHealth = 1.5F; // 0.375
        assertEquals(3, PlayerModelRenderer.getState(part, false));
        assertEquals(4, PlayerModelRenderer.getState(part, true));
        part.currentHealth = 0.5F; // 0.125
        assertEquals(4, PlayerModelRenderer.getState(part, false));
        part.currentHealth = 0.0F;
        assertEquals(5, PlayerModelRenderer.getState(part, false));

        // HealthRenderUtils.drawAsString thresholds (>8 with second line, >12 without)
        FirstAidConfig.capMaxHealth = false;
        FirstAid.initServerConfig();
        DamageablePart bigPart = new DamageablePart(16, false, EnumPlayerPart.BODY); // 8 hearts
        assertFalse(HealthRenderUtils.drawAsString(bigPart, true));
        bigPart.setMaxHealth(18); // 9 hearts
        assertTrue(HealthRenderUtils.drawAsString(bigPart, true));
        assertFalse(HealthRenderUtils.drawAsString(bigPart, false));
        bigPart.setMaxHealth(26); // 13 hearts
        assertTrue(HealthRenderUtils.drawAsString(bigPart, false));

        // UI / Tutorial / Config GUI classes exist
        assertNotNull(GuiFactory.class);
        assertNotNull(GuiConfigScreen.class);
        assertNotNull(GuiTutorial.class);
        assertNotNull(FirstaidIngameGui.class);
    }
}
