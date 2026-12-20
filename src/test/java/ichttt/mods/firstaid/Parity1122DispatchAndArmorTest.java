package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.world.World;
import net.minecraftforge.common.ISpecialArmor;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.Before;
import org.junit.Test;

import com.google.common.collect.Multimap;

import cpw.mods.fml.common.API;
import ichttt.mods.firstaid.api.FirstAidRegistry;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.distribution.DamageDistributionBuilderFactory;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.item.ItemHealing;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.apiimpl.RegistryManager;
import ichttt.mods.firstaid.common.damagesystem.distribution.DamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.DirectDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.EqualDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.StandardDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.potion.FirstAidPotion;
import ichttt.mods.firstaid.common.potion.PotionPoisonPatched;
import ichttt.mods.firstaid.common.util.ArmorUtils;

/**
 * Phase 8B strict parity tests covering:
 * - HardMode = true vs false full dispatch matrix + EnviroMine + null damageType
 * - All 4 locational armor slots, linear 1.7.10 formula, EnchantmentHandling (LOCAL / GLOBAL / feather_falling)
 * - Resistance reduction per level & ISpecialArmor null-safety
 * - Audit findings in PotionPoisonPatched, DirectDamageDistribution, EqualDamageDistribution,
 * FirstAidRegistryImpl, ItemHealing, StandardDamageDistribution, ArmorUtils, and API metadata.
 */
public class Parity1122DispatchAndArmorTest {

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

    @SuppressWarnings("unchecked")
    private static void reloadRegistryWithHardMode(boolean hardMode) {
        FirstAidConfig.hardMode = hardMode;
        FirstAidRegistryImpl reg = FirstAidRegistryImpl.INSTANCE;
        ((Map<?, ?>) TestHarness.getField(FirstAidRegistryImpl.class, reg, "distributionMap")).clear();
        ((List<?>) TestHarness.getField(FirstAidRegistryImpl.class, reg, "dynamicDistributions")).clear();
        ((Map<?, ?>) TestHarness.getField(FirstAidRegistryImpl.class, reg, "healerMap")).clear();
        ((Multimap<?, ?>) TestHarness.getField(FirstAidRegistryImpl.class, reg, "rawDebuffMap")).clear();
        TestHarness.setField(FirstAidRegistryImpl.class, reg, "bakedDebuffMap", null);
        TestHarness.setField(FirstAidRegistryImpl.class, reg, "registrationAllowed", Boolean.TRUE);
        RegistryManager.debuffConfigErrors.clear();
        RegistryManager.setupRegistries();
        RegistryManager.registerDefaults();
    }

    // --- 1. HardMode = false / true Dispatch Matrix ---

    @Test
    public void testHardModeFalseFullDispatchMatrixAndSpecialSources() {
        reloadRegistryWithHardMode(false);

        // hardMode = false: starve, drown, inWall, suffocate -> ANY_NOKILL
        assertSame(
            RandomDamageDistribution.ANY_NOKILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(DamageSource.starve));
        assertSame(
            RandomDamageDistribution.ANY_NOKILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(DamageSource.drown));
        assertSame(
            RandomDamageDistribution.ANY_NOKILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(DamageSource.inWall));
        assertSame(
            RandomDamageDistribution.ANY_NOKILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(new DamageSource("suffocate")));

        // fall -> [FEET, LEGS]
        TestHarness.TestPlayerMP fallPlayer = TestHarness.createServerPlayer(serverWorld, "FallRunner");
        AbstractPlayerDamageModel fallModel = PlayerDataManager.getDamageModel(fallPlayer);
        assertNotNull(fallModel);
        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(fallPlayer, DamageSource.fall, 9.0F));
        assertEquals(0.0F, fallModel.LEFT_FOOT.currentHealth, 0.001F);
        assertEquals(0.0F, fallModel.RIGHT_FOOT.currentHealth, 0.001F);
        assertEquals(7.0F, fallModel.LEFT_LEG.currentHealth + fallModel.RIGHT_LEG.currentHealth, 0.001F);
        assertEquals(4.0F, fallModel.HEAD.currentHealth, 0.001F);
        assertEquals(6.0F, fallModel.BODY.currentHealth, 0.001F);

        // outOfWorld normal Void (4.0F) must NOT instant-kill all parts; /kill (>= 3.4028235E37F) MUST instant-kill
        TestHarness.TestPlayerMP voidPlayer = TestHarness.createServerPlayer(serverWorld, "VoidWalker");
        AbstractPlayerDamageModel voidModel = PlayerDataManager.getDamageModel(voidPlayer);
        assertNotNull(voidModel);
        LivingHurtEvent voidEvent = TestHarness.createHurtEvent(voidPlayer, DamageSource.outOfWorld, 4.0F);
        EventHandler.INSTANCE.onLivingHurt(voidEvent);
        assertTrue(voidEvent.isCanceled());
        assertEquals(30.0F, voidModel.getCurrentHealth(), 0.01F);

        TestHarness.TestPlayerMP killPlayer = TestHarness.createServerPlayer(serverWorld, "KillCmdTarget");
        AbstractPlayerDamageModel killModel = PlayerDataManager.getDamageModel(killPlayer);
        assertNotNull(killModel);
        LivingHurtEvent killEvent = TestHarness.createHurtEvent(killPlayer, DamageSource.outOfWorld, Float.MAX_VALUE);
        EventHandler.INSTANCE.onLivingHurt(killEvent);
        assertTrue(killEvent.isCanceled());
        assertEquals(0.0F, killModel.getCurrentHealth(), 0.001F);
        assertTrue(killModel.isDead(killPlayer));

        // Explicit binding takes priority over projectile hit detection
        DamageDistributionBuilderFactory.getInstance()
            .newStandardBuilder()
            .addDistributionLayer(EnumPlayerPart.ARMOR_SLOT_HELMET, EnumPlayerPart.HEAD)
            .registerStatic("customExplicitArrow");
        TestHarness.TestPlayerMP projPlayer = TestHarness.createServerPlayer(serverWorld, "ExplicitProjTarget");
        AbstractPlayerDamageModel projModel = PlayerDataManager.getDamageModel(projPlayer);
        assertNotNull(projModel);
        Entity footArrow = TestHarness.createDummyProjectile(serverWorld, 0.05D, 0.20D);
        DamageSource explicitProj = new EntityDamageSourceIndirect("customExplicitArrow", footArrow, null)
            .setProjectile();
        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(projPlayer, explicitProj, 2.0F));
        assertEquals(2.0F, projModel.HEAD.currentHealth, 0.001F);
        assertEquals(4.0F, projModel.LEFT_FOOT.currentHealth, 0.001F);
        assertEquals(4.0F, projModel.RIGHT_FOOT.currentHealth, 0.001F);

        // EnviroMine mappings preserved ([BODY] -> [HEAD])
        String[] enviroTypes = new String[] { "dehydration", "thirst", "heatstroke", "hypothermia", "frostbite" };
        for (String type : enviroTypes) {
            TestHarness.TestPlayerMP p = TestHarness.createServerPlayer(serverWorld, "EM_" + type);
            AbstractPlayerDamageModel m = PlayerDataManager.getDamageModel(p);
            assertNotNull(m);
            EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(p, new DamageSource(type), 2.0F));
            assertEquals("EnviroMine source " + type + " must hit BODY first", 4.0F, m.BODY.currentHealth, 0.001F);
            assertEquals(4.0F, m.HEAD.currentHealth, 0.001F);
        }

        // Custom DamageSource with damageType == null must never throw NPE
        DamageSource nullTypeSource = new DamageSource(null);
        assertNull(FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(nullTypeSource));
        assertSame(
            RandomDamageDistribution.NEAREST_KILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistribution(nullTypeSource));
        TestHarness.TestPlayerMP nullTarget = TestHarness.createServerPlayer(serverWorld, "NullTypeTarget");
        AbstractPlayerDamageModel nullModel = PlayerDataManager.getDamageModel(nullTarget);
        assertNotNull(nullModel);
        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(nullTarget, nullTypeSource, 2.0F));
        assertEquals(32.0F, nullModel.getCurrentHealth(), 0.01F);
    }

    @Test
    public void testHardModeTrueDispatchMatrixStarveAndDrownNoOverflow() {
        reloadRegistryWithHardMode(true);

        // hardMode = true: starve -> [BODY] ONLY, NO neighbour overflow!
        IDamageDistribution starveDist = FirstAidRegistryImpl.INSTANCE
            .getDamageDistributionForSource(DamageSource.starve);
        assertTrue(
            "hardMode starve must use StandardDamageDistribution",
            starveDist instanceof StandardDamageDistribution);
        TestHarness.TestPlayerMP starvePlayer = TestHarness.createServerPlayer(serverWorld, "StarveHard");
        AbstractPlayerDamageModel starveModel = PlayerDataManager.getDamageModel(starvePlayer);
        assertNotNull(starveModel);
        float starveLeft = starveDist.distributeDamage(10.0F, starvePlayer, DamageSource.starve, false);
        assertEquals(0.0F, starveModel.BODY.currentHealth, 0.001F);
        assertEquals(4.0F, starveLeft, 0.001F);
        assertEquals("hardMode starve must NOT overflow to HEAD", 4.0F, starveModel.HEAD.currentHealth, 0.001F);
        assertEquals("hardMode starve must NOT overflow to LEFT_ARM", 4.0F, starveModel.LEFT_ARM.currentHealth, 0.001F);
        assertEquals(
            "hardMode starve must NOT overflow to RIGHT_ARM",
            4.0F,
            starveModel.RIGHT_ARM.currentHealth,
            0.001F);

        // hardMode = true: drown -> [BODY, HEAD] (ignoreOrder, NO neighbour overflow!)
        IDamageDistribution drownDist = FirstAidRegistryImpl.INSTANCE
            .getDamageDistributionForSource(DamageSource.drown);
        assertTrue(
            "hardMode drown must use StandardDamageDistribution",
            drownDist instanceof StandardDamageDistribution);
        TestHarness.TestPlayerMP drownPlayer = TestHarness.createServerPlayer(serverWorld, "DrownHard");
        AbstractPlayerDamageModel drownModel = PlayerDataManager.getDamageModel(drownPlayer);
        assertNotNull(drownModel);
        float drownLeft = drownDist.distributeDamage(12.0F, drownPlayer, DamageSource.drown, false);
        assertEquals(0.0F, drownModel.BODY.currentHealth, 0.001F);
        assertEquals(0.0F, drownModel.HEAD.currentHealth, 0.001F);
        assertEquals(2.0F, drownLeft, 0.001F);
        assertEquals("hardMode drown must NOT overflow to arms", 4.0F, drownModel.LEFT_ARM.currentHealth, 0.001F);
        assertEquals("hardMode drown must NOT overflow to legs", 4.0F, drownModel.LEFT_LEG.currentHealth, 0.001F);

        // inWall & suffocate remain ANY_NOKILL even in hardMode
        assertSame(
            RandomDamageDistribution.ANY_NOKILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(DamageSource.inWall));
        assertSame(
            RandomDamageDistribution.ANY_NOKILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(new DamageSource("suffocate")));

        // EnviroMine mappings still intact in hardMode
        TestHarness.TestPlayerMP emPlayer = TestHarness.createServerPlayer(serverWorld, "EMHard");
        AbstractPlayerDamageModel emModel = PlayerDataManager.getDamageModel(emPlayer);
        assertNotNull(emModel);
        EventHandler.INSTANCE
            .onLivingHurt(TestHarness.createHurtEvent(emPlayer, new DamageSource("hypothermia"), 2.0F));
        assertEquals(4.0F, emModel.BODY.currentHealth, 0.001F);
    }

    // --- 2. Locational Armor, Enchantment Handling & Resistance ---

    @Test
    public void testLocationalArmorAllFourSlotsExactLinearFormulaAndDurability() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "ArmorMatrix");
        DamageSource mob = new DamageSource("mob");

        // Slot 3 (HELMET): leather helmet (damageReduceAmount=1) -> 1 * 6.0 + 1.0 = 7.0 -> (25-7)/25 = 0.72
        ItemStack leatherHelm = new ItemStack(Items.leather_helmet, 1, 0);
        assertEquals(1, ((ItemArmor) leatherHelm.getItem()).damageReduceAmount);
        assertEquals(7.0D, ArmorUtils.applyArmorModifier(EnumPlayerPart.ARMOR_SLOT_HELMET, 1), 0.001D);
        float helmRem = ArmorUtils.applyArmor(player, leatherHelm, mob, 10.0D, EnumPlayerPart.ARMOR_SLOT_HELMET);
        assertEquals(7.2F, helmRem, 0.001F);
        assertEquals(10, leatherHelm.getItemDamage());

        // Slot 2 (CHESTPLATE): iron chestplate (damageReduceAmount=6) -> 6 * 2.5 + 0.0 = 15.0 -> (25-15)/25 = 0.40
        ItemStack ironChest = new ItemStack(Items.iron_chestplate, 1, 0);
        assertEquals(6, ((ItemArmor) ironChest.getItem()).damageReduceAmount);
        assertEquals(15.0D, ArmorUtils.applyArmorModifier(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, 6), 0.001D);
        float chestRem = ArmorUtils.applyArmor(player, ironChest, mob, 10.0D, EnumPlayerPart.ARMOR_SLOT_CHESTPLATE);
        assertEquals(4.0F, chestRem, 0.001F);
        assertEquals(10, ironChest.getItemDamage());

        // Slot 1 (LEGGINGS): iron leggings (damageReduceAmount=5) -> 5 * 3.0 + 0.0 = 15.0 -> (25-15)/25 = 0.40
        ItemStack ironLegs = new ItemStack(Items.iron_leggings, 1, 0);
        assertEquals(5, ((ItemArmor) ironLegs.getItem()).damageReduceAmount);
        assertEquals(15.0D, ArmorUtils.applyArmorModifier(EnumPlayerPart.ARMOR_SLOT_LEGGINGS, 5), 0.001D);
        float legsRem = ArmorUtils.applyArmor(player, ironLegs, mob, 10.0D, EnumPlayerPart.ARMOR_SLOT_LEGGINGS);
        assertEquals(4.0F, legsRem, 0.001F);
        assertEquals(10, ironLegs.getItemDamage());

        // Slot 0 (BOOTS): iron boots (damageReduceAmount=2) -> 2 * 6.0 + 0.0 = 12.0 -> (25-12)/25 = 0.52
        ItemStack ironBoots = new ItemStack(Items.iron_boots, 1, 0);
        assertEquals(2, ((ItemArmor) ironBoots.getItem()).damageReduceAmount);
        assertEquals(12.0D, ArmorUtils.applyArmorModifier(EnumPlayerPart.ARMOR_SLOT_BOOTS, 2), 0.001D);
        float feetRem = ArmorUtils.applyArmor(player, ironBoots, mob, 10.0D, EnumPlayerPart.ARMOR_SLOT_BOOTS);
        assertEquals(5.2F, feetRem, 0.001F);
        assertEquals(10, ironBoots.getItemDamage());

        // Diamond helmet (damageReduceAmount=3): 3*6+1 = 19.0 -> (25-19)/25 = 0.24
        ItemStack diamondHelm = new ItemStack(Items.diamond_helmet, 1, 0);
        assertEquals(19.0D, ArmorUtils.applyArmorModifier(EnumPlayerPart.ARMOR_SLOT_HELMET, 3), 0.001D);
        assertEquals(
            2.4F,
            ArmorUtils.applyArmor(player, diamondHelm, mob, 10.0D, EnumPlayerPart.ARMOR_SLOT_HELMET),
            0.001F);

        // Broken armor must be cleared to null in armorInventory
        ItemStack almostBroken = new ItemStack(Items.leather_boots, 1, Items.leather_boots.getMaxDamage());
        player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_BOOTS] = almostBroken;
        ArmorUtils.applyArmor(player, almostBroken, mob, 5.0D, EnumPlayerPart.ARMOR_SLOT_BOOTS);
        assertNull(
            "Broken armor must be cleared to null",
            player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_BOOTS]);
    }

    @Test
    public void testEnchantmentHandlingLocalGlobalAndFeatherFallingOverride() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "EnchantTester");
        ItemStack protChest = new ItemStack(Items.iron_chestplate, 1, 0);
        protChest.addEnchantment(Enchantment.protection, 4);
        player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_CHESTPLATE] = protChest;

        // 1. LOCAL_ENCHANTMENTS: unarmored HEAD gets NO protection from chestplate
        FirstAidConfig.enchantmentHandling.armorEnchantmentMode = FirstAidConfig.ArmorEnchantmentMode.LOCAL_ENCHANTMENTS;
        FirstAid.initServerConfig();
        float localHeadDmg = ArmorUtils.applyEnchantmentModifiers(player, null, new DamageSource("mob"), 10.0F);
        assertEquals("LOCAL mode must not apply chestplate enchants to unarmored head", 10.0F, localHeadDmg, 0.001F);

        // LOCAL mode on hit chestplate reduces damage significantly (multiplier = 4)
        float localChestDmg = ArmorUtils.applyEnchantmentModifiers(player, protChest, new DamageSource("mob"), 10.0F);
        assertTrue("LOCAL mode with Prot IV chestplate must reduce damage", localChestDmg < 10.0F);

        // 2. GLOBAL_ENCHANTMENTS: chestplate Prot IV reduces damage even when hit slot stack is null
        FirstAidConfig.enchantmentHandling.armorEnchantmentMode = FirstAidConfig.ArmorEnchantmentMode.GLOBAL_ENCHANTMENTS;
        FirstAid.initServerConfig();
        float globalHeadDmg = ArmorUtils.applyEnchantmentModifiers(player, null, new DamageSource("mob"), 10.0F);
        assertTrue(
            "GLOBAL mode must use all equipped armor enchantments even if hit slot is empty",
            globalHeadDmg < 10.0F);

        // 3. Feather Falling override under LOCAL mode: multiplier=1 vs multiplier=4
        FirstAidConfig.enchantmentHandling.armorEnchantmentMode = FirstAidConfig.ArmorEnchantmentMode.LOCAL_ENCHANTMENTS;
        FirstAidConfig.enchantmentHandling.enchantmentMultiplier = 4;
        FirstAidConfig.enchantmentHandling.overrideEntries.resourceLocation = new String[] {
            "minecraft:feather_falling" };
        FirstAidConfig.enchantmentHandling.overrideEntries.multiplierOverride = new int[] { 1 };
        FirstAid.initServerConfig();

        ItemStack ffBoots = new ItemStack(Items.iron_boots, 1, 0);
        ffBoots.addEnchantment(Enchantment.featherFalling, 2); // low level so 1x vs 4x doesn't saturate at cap 20
        float sumOverride1 = 0F;
        for (int i = 0; i < 40; i++) {
            sumOverride1 += ArmorUtils.applyEnchantmentModifiers(player, ffBoots, DamageSource.fall, 10.0F);
        }

        FirstAidConfig.enchantmentHandling.overrideEntries.multiplierOverride = new int[] { 4 };
        FirstAid.initServerConfig();
        float sumOverride4 = 0F;
        for (int i = 0; i < 40; i++) {
            sumOverride4 += ArmorUtils.applyEnchantmentModifiers(player, ffBoots, DamageSource.fall, 10.0F);
        }
        assertTrue(
            "Feather Falling override 1x must reduce less than 4x (avg1=" + (sumOverride1 / 40F)
                + ", avg4="
                + (sumOverride4 / 40F)
                + ")",
            sumOverride1 > sumOverride4 + 40.0F);
    }

    @Test
    public void testResistanceReductionAcrossAmplifiersAndSpecialArmorNullSafe() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "ResTester");
        DamageSource mob = new DamageSource("mob");

        // Amplifier 0 (Resistance I) at 20% -> 8.0F
        FirstAidConfig.externalHealing.resistanceReductionPercentPerLevel = 20;
        FirstAid.initServerConfig();
        player.addPotionEffect(new PotionEffect(Potion.resistance.id, 200, 0));
        assertEquals(8.0F, ArmorUtils.applyGlobalPotionModifiers(player, mob, 10.0F), 0.001F);

        // Amplifier 1 (Resistance II) at 20% -> 6.0F
        player.removePotionEffect(Potion.resistance.id);
        player.addPotionEffect(new PotionEffect(Potion.resistance.id, 200, 1));
        assertEquals(6.0F, ArmorUtils.applyGlobalPotionModifiers(player, mob, 10.0F), 0.001F);

        // Amplifier 2 (Resistance III) at 35% -> 105% reduction clamped to 0.0F
        FirstAidConfig.externalHealing.resistanceReductionPercentPerLevel = 35;
        FirstAid.initServerConfig();
        player.removePotionEffect(Potion.resistance.id);
        player.addPotionEffect(new PotionEffect(Potion.resistance.id, 200, 2));
        assertEquals(0.0F, ArmorUtils.applyGlobalPotionModifiers(player, mob, 10.0F), 0.001F);

        // Amplifier 1 at 10% -> 8.0F
        FirstAidConfig.externalHealing.resistanceReductionPercentPerLevel = 10;
        FirstAid.initServerConfig();
        player.removePotionEffect(Potion.resistance.id);
        player.addPotionEffect(new PotionEffect(Potion.resistance.id, 200, 1));
        assertEquals(8.0F, ArmorUtils.applyGlobalPotionModifiers(player, mob, 10.0F), 0.001F);

        // outOfWorld & absolute damage skip Resistance
        assertEquals(10.0F, ArmorUtils.applyGlobalPotionModifiers(player, DamageSource.outOfWorld, 10.0F), 0.001F);
        assertEquals(10.0F, ArmorUtils.applyGlobalPotionModifiers(player, DamageSource.starve, 10.0F), 0.001F);

        // ISpecialArmor returning null properties never throws NPE
        Item nullArmor = new NullPropArmor();
        ItemStack stack = new ItemStack(nullArmor, 1);
        assertEquals(7.5F, ArmorUtils.applyArmor(player, stack, mob, 7.5D, EnumPlayerPart.ARMOR_SLOT_HELMET), 0.001F);
    }

    // --- 3. Strict Audit Bug Traps (from docs/PARITY_AUDIT_1122.md) ---

    @Test
    public void testAuditHigh03_potionPoisonPatchedIgnoresCreativeModePlayers() {
        TestHarness.TestPlayerMP creative = TestHarness.createServerPlayer(serverWorld, "CreativePoison");
        creative.capabilities.isCreativeMode = true;
        creative.capabilities.disableDamage = true;
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(creative);
        assertNotNull(model);
        float before = model.getCurrentHealth();

        Potion patched = Potion.potionTypes[Potion.poison.id];
        assertTrue(patched instanceof PotionPoisonPatched);
        for (int i = 0; i < 10; i++) {
            patched.performEffect(creative, 0);
        }

        assertEquals(
            "Audit #3 (High): Patched poison must NOT damage Creative Mode players (1.12.2 isEntityInvulnerable(MAGIC))",
            before,
            model.getCurrentHealth(),
            0.001F);
    }

    @Test
    public void testAuditMed10_directDamageDistributionRespectsResistancePotion() {
        DirectDamageDistribution direct = new DirectDamageDistribution(EnumPlayerPart.HEAD, false);
        assertFalse(
            "Audit #10 (Medium): DirectDamageDistribution must inherit skipGlobalPotionModifiers() == false (matching 1.12.2)",
            direct.skipGlobalPotionModifiers());

        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "DirectResPlayer");
        player.addPotionEffect(new PotionEffect(Potion.resistance.id, 200, 0)); // 20% reduction
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        DamageDistribution.handleDamageTaken(direct, model, 2.5F, player, new DamageSource("mob"), false, false);
        assertEquals(
            "DirectDamageDistribution with Resistance I should deal 2.0F instead of 2.5F",
            2.0F,
            model.HEAD.currentHealth,
            0.001F);
    }

    @Test
    public void testAuditMed11_equalDamageDistributionTryNoKillProtectsAllPartsFirst() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "EqualNoKillPlayer");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        // Set every part to 2.0F HP (total 16F across 8 parts; 1.0F above 1F floor each = 8F non-lethal capacity)
        for (AbstractDamageablePart part : model) {
            part.currentHealth = 2.0F;
        }
        // Give BODY extra health (6.0F) so 10F total damage would drop limbs below 1F if limbs aren't protected
        model.BODY.currentHealth = 6.0F;

        EqualDamageDistribution dist = new EqualDamageDistribution(true, 1.0F);
        // 10F across 8 parts = 1.25F each: in 1.12.2 tryNoKillThisRound holds ALL 8 parts at 1.0F on round 1,
        // overflowing the extra 0.25F*7 = 1.75F onto BODY (which has 5F headroom above 1F), leaving ALL 7 limbs at
        // 1.0F!
        dist.distributeDamage(10.0F, player, DamageSource.generic, false);

        assertEquals(
            "Audit #11 (Medium): EqualDamageDistribution(tryNoKill=true) must protect non-critical limbs at 1.0F during round 1",
            1.0F,
            model.LEFT_ARM.currentHealth,
            0.01F);
        assertEquals(1.0F, model.LEFT_FOOT.currentHealth, 0.01F);
    }

    @Test
    public void testAuditMed13_registryLocksDistributionsAfterFinalization() {
        RegistryManager.finalizeRegistries();

        try {
            DamageDistributionBuilderFactory.getInstance()
                .newRandomBuilder()
                .registerStatic("postFinalizeStaticSource");
            fail(
                "Audit #13 (Medium): registerDistributionStatic must throw IllegalStateException after finalizeRegistries()");
        } catch (IllegalStateException expected) {
            // expected
        }

        try {
            DamageDistributionBuilderFactory.getInstance()
                .newRandomBuilder()
                .registerDynamic(src -> false);
            fail(
                "Audit #13 (Medium): registerDistributionDynamic must throw IllegalStateException after finalizeRegistries()");
        } catch (IllegalStateException expected) {
            // expected
        }
    }

    @Test
    public void testAuditMed14_itemHealingIsConcreteClassMatching1122Api() {
        assertFalse(
            "Audit #14 (Medium): api.item.ItemHealing must be concrete (non-abstract) so addons can construct new ItemHealing(...)",
            Modifier.isAbstract(ItemHealing.class.getModifiers()));
    }

    @Test
    public void testAuditLow_turkishLocaleEnchantmentMatchAndApiProvidesMetadata() {
        // Audit #30 (Low): Turkish locale "I".toLowerCase() -> dotless 'ı' breaks "fire_protection" matching
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            FirstAidConfig.enchantmentHandling.armorEnchantmentMode = FirstAidConfig.ArmorEnchantmentMode.LOCAL_ENCHANTMENTS;
            FirstAidConfig.enchantmentHandling.enchantmentMultiplier = 4;
            FirstAidConfig.enchantmentHandling.overrideEntries.resourceLocation = new String[] {
                "MINECRAFT:FIRE_PROTECTION" };
            FirstAidConfig.enchantmentHandling.overrideEntries.multiplierOverride = new int[] { 1 };
            FirstAid.initServerConfig();

            TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "TurkishLocale");
            ItemStack fireBoots = new ItemStack(Items.iron_boots, 1, 0);
            fireBoots.addEnchantment(Enchantment.fireProtection, 2);

            float sumTurkish = 0F;
            for (int i = 0; i < 40; i++) {
                sumTurkish += ArmorUtils.applyEnchantmentModifiers(player, fireBoots, DamageSource.inFire, 10.0F);
            }

            FirstAidConfig.enchantmentHandling.overrideEntries.multiplierOverride = new int[] { 4 };
            FirstAid.initServerConfig();
            float sumFull = 0F;
            for (int i = 0; i < 40; i++) {
                sumFull += ArmorUtils.applyEnchantmentModifiers(player, fireBoots, DamageSource.inFire, 10.0F);
            }
            assertTrue(
                "Audit #30 (Low): Enchantment override matching must use Locale.ROOT/ENGLISH (Turkish locale failed: sum1="
                    + sumTurkish
                    + ", sum4="
                    + sumFull
                    + ")",
                sumTurkish > sumFull + 20.0F);
        } finally {
            Locale.setDefault(previous);
        }

        // Audit #31 (Low): api/package-info.java must preserve provides = "FirstAid API" (1.12.2 & v1.0.0)
        Package apiPkg = FirstAidRegistry.class.getPackage();
        assertNotNull(apiPkg);
        API apiAnnotation = apiPkg.getAnnotation(API.class);
        assertNotNull("api/package-info.java must declare @API", apiAnnotation);
        assertEquals(
            "Audit #31 (Low): @API.provides must be \"FirstAid API\" (v1.0.0 & 1.12.2 parity)",
            "FirstAid API",
            apiAnnotation.provides());
        assertEquals("14", apiAnnotation.apiVersion());
    }

    @Test
    public void testAuditLow_standardDistributionShuffleWithNeighboursDoesNotIgnoreShuffleOrder() {
        // Construct a shuffled StandardDamageDistribution with 2 layers (HEAD and LEFT_FOOT) and doNeighbours=true.
        // In 1.12.2, shuffle happens on partList so overflow starts from the LAST damaged layer.
        // We verify that over repeated runs, overflow occurs from BOTH HEAD's neighbor (BODY) and LEFT_FOOT's neighbor
        // (LEFT_LEG),
        // rather than always overflowing from LEFT_FOOT (unshuffled last entry).
        Set<EnumPlayerPart> overflowedParts = EnumSet.noneOf(EnumPlayerPart.class);
        for (int trial = 0; trial < 30; trial++) {
            TestHarness.TestPlayerMP p = TestHarness.createServerPlayer(serverWorld, "Shuf" + trial);
            AbstractPlayerDamageModel m = PlayerDataManager.getDamageModel(p);
            assertNotNull(m);
            List<Pair<Integer, EnumPlayerPart[]>> layers = Arrays.asList(
                Pair.of(
                    Integer.valueOf(EnumPlayerPart.ARMOR_SLOT_HELMET),
                    new EnumPlayerPart[] { EnumPlayerPart.HEAD }),
                Pair.of(
                    Integer.valueOf(EnumPlayerPart.ARMOR_SLOT_BOOTS),
                    new EnumPlayerPart[] { EnumPlayerPart.LEFT_FOOT }));
            StandardDamageDistribution dist = new StandardDamageDistribution(layers, true, true);
            // 9F drains HEAD (4) + LEFT_FOOT (4) with 1F leftover to overflow into last-hit layer's neighbor
            dist.distributeDamage(9.0F, p, DamageSource.generic, false);
            if (m.BODY.currentHealth < m.BODY.getMaxHealth()) {
                overflowedParts.add(EnumPlayerPart.BODY);
            }
            if (m.LEFT_LEG.currentHealth < m.LEFT_LEG.getMaxHealth()) {
                overflowedParts.add(EnumPlayerPart.LEFT_LEG);
            }
        }
        assertTrue(
            "Audit #23 (Low): Shuffled StandardDamageDistribution with doNeighbours=true must overflow from shuffled last layer (saw only "
                + overflowedParts
                + ")",
            overflowedParts.contains(EnumPlayerPart.BODY) && overflowedParts.contains(EnumPlayerPart.LEFT_LEG));
    }

    private static class NullPropArmor extends Item implements ISpecialArmor {

        @Override
        public ArmorProperties getProperties(EntityLivingBase player, ItemStack armor, DamageSource source,
            double damage, int slot) {
            return null;
        }

        @Override
        public int getArmorDisplay(EntityPlayer player, ItemStack armor, int slot) {
            return 0;
        }

        @Override
        public void damageArmor(EntityLivingBase entity, ItemStack stack, DamageSource source, int damage, int slot) {}
    }
}
