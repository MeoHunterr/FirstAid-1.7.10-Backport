package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.Before;
import org.junit.Test;

import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.damagesystem.DamageablePart;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.distribution.StandardDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;

public class DamageModelAndHealerTest {

    private World serverWorld;

    @Before
    public void setUp() {
        TestHarness.resetState();
        serverWorld = TestHarness.createWorld(false);
    }

    @Test
    public void testEightBodyPartsDefaultsAndIteratorOrder() {
        PlayerDamageModel model = PlayerDamageModel.create();
        List<EnumPlayerPart> iterated = new ArrayList<EnumPlayerPart>();
        for (AbstractDamageablePart part : model) {
            iterated.add(part.part);
        }
        assertEquals(8, iterated.size());
        for (int i = 0; i < 8; i++) {
            assertEquals(EnumPlayerPart.fromID(i + 1), iterated.get(i));
        }

        assertEquals(4, model.HEAD.getMaxHealth());
        assertEquals(4, model.LEFT_ARM.getMaxHealth());
        assertEquals(4, model.LEFT_LEG.getMaxHealth());
        assertEquals(4, model.LEFT_FOOT.getMaxHealth());
        assertEquals(6, model.BODY.getMaxHealth());
        assertEquals(4, model.RIGHT_ARM.getMaxHealth());
        assertEquals(4, model.RIGHT_LEG.getMaxHealth());
        assertEquals(4, model.RIGHT_FOOT.getMaxHealth());
        assertEquals(34, model.getCurrentMaxHealth());
        assertEquals(34.0F, model.getCurrentHealth(), 0.001F);
    }

    @Test
    public void testMaxHealthAndAbsorptionCapsWithAndWithoutCapFlag() {
        DamageablePart part = new DamageablePart(4, false, EnumPlayerPart.LEFT_ARM);

        FirstAid.capMaxHealth = true;
        part.setMaxHealth(50);
        assertEquals(12, part.getMaxHealth());
        part.setMaxHealth(0);
        assertEquals(2, part.getMaxHealth());
        part.setAbsorption(10.0F);
        assertEquals(4.0F, part.getAbsorption(), 0.001F);
        part.setAbsorption(-5.0F);
        assertEquals(0.0F, part.getAbsorption(), 0.001F);

        FirstAid.capMaxHealth = false;
        part.setMaxHealth(200);
        assertEquals(128, part.getMaxHealth());
        part.setAbsorption(100.0F);
        assertEquals(32.0F, part.getAbsorption(), 0.001F);
    }

    @Test
    public void testScaleMaxHealthMatches1112FormulaAndEvenBalancing() {
        FirstAidConfig.scaleMaxHealth = true;
        FirstAidConfig.capMaxHealth = true;
        FirstAid.scaleMaxHealth = true;
        FirstAid.capMaxHealth = true;

        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "ScaledPlayer");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        // Double vanilla max health (40F -> factor 2.0): HEAD=8, BODY=12, limbs=8 -> total 68
        player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(40.0D);
        model.tick(serverWorld, player);
        assertEquals(8, model.HEAD.getMaxHealth());
        assertEquals(12, model.BODY.getMaxHealth());
        assertEquals(8, model.LEFT_ARM.getMaxHealth());
        assertEquals(68, model.getCurrentMaxHealth());

        // Factor 1.25 (maxHealth = 25F): initial 4*1.25=5 (odd) and 6*1.25=7.5->8 (even)
        // Odd balancing must keep every part even and maintain balanced sum
        player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(25.0D);
        model.tick(serverWorld, player);
        for (AbstractDamageablePart part : model) {
            assertEquals("Scaled part " + part.part + " must be even", 0, part.getMaxHealth() % 2);
        }
    }

    @Test
    public void testCanCauseDeathHeadBodyFatalLimbsNonFatal() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "LethalityTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        assertTrue(model.HEAD.canCauseDeath);
        assertTrue(model.BODY.canCauseDeath);
        assertFalse(model.LEFT_ARM.canCauseDeath);
        assertFalse(model.RIGHT_ARM.canCauseDeath);
        assertFalse(model.LEFT_LEG.canCauseDeath);
        assertFalse(model.RIGHT_LEG.canCauseDeath);
        assertFalse(model.LEFT_FOOT.canCauseDeath);
        assertFalse(model.RIGHT_FOOT.canCauseDeath);

        // Drain all 6 limbs to 0F -> player MUST remain alive
        model.LEFT_ARM.damage(10.0F, player, false);
        model.RIGHT_ARM.damage(10.0F, player, false);
        model.LEFT_LEG.damage(10.0F, player, false);
        model.RIGHT_LEG.damage(10.0F, player, false);
        model.LEFT_FOOT.damage(10.0F, player, false);
        model.RIGHT_FOOT.damage(10.0F, player, false);
        assertFalse("Zeroing all 6 limbs must NOT kill player when HEAD and BODY are alive", model.isDead(player));

        // Zero HEAD -> dead
        model.HEAD.damage(10.0F, player, false);
        assertTrue("HEAD at 0F must kill player", model.isDead(player));

        // Reset and test BODY -> dead
        PlayerDamageModel model2 = PlayerDamageModel.create();
        model2.BODY.damage(10.0F, player, false);
        assertTrue("BODY at 0F must kill player", model2.isDead(player));
    }

    @Test
    public void testNeighbourGraphAndStandardOverflowDamage() {
        // Verify fixed 1.12.2 EnumPlayerPart neighbour graph
        assertEquals(
            new HashSet<EnumPlayerPart>(Arrays.asList(EnumPlayerPart.BODY)),
            new HashSet<EnumPlayerPart>(EnumPlayerPart.HEAD.getNeighbours()));
        assertEquals(
            new HashSet<EnumPlayerPart>(Arrays.asList(EnumPlayerPart.LEFT_LEG, EnumPlayerPart.RIGHT_FOOT)),
            new HashSet<EnumPlayerPart>(EnumPlayerPart.LEFT_FOOT.getNeighbours()));
        assertEquals(
            new HashSet<EnumPlayerPart>(
                Arrays.asList(
                    EnumPlayerPart.HEAD,
                    EnumPlayerPart.LEFT_ARM,
                    EnumPlayerPart.RIGHT_ARM,
                    EnumPlayerPart.LEFT_LEG,
                    EnumPlayerPart.RIGHT_LEG)),
            new HashSet<EnumPlayerPart>(EnumPlayerPart.BODY.getNeighbours()));

        // Overflow test: HEAD (4 HP) hit by 6F anvil damage -> 4F to HEAD, 2F overflows to HEAD's neighbours
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "OverflowTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        List<Pair<Integer, EnumPlayerPart[]>> headOnly = new ArrayList<Pair<Integer, EnumPlayerPart[]>>();
        headOnly.add(Pair.of(EnumPlayerPart.ARMOR_SLOT_HELMET, new EnumPlayerPart[] { EnumPlayerPart.HEAD }));
        StandardDamageDistribution dist = new StandardDamageDistribution(headOnly);

        float leftover = dist.distributeDamage(6.0F, player, DamageSource.anvil, false);
        assertEquals(0.0F, leftover, 0.001F);
        assertEquals(0.0F, model.HEAD.currentHealth, 0.001F);
        float neighbourDamage = (4.0F - model.LEFT_ARM.currentHealth) + (6.0F - model.BODY.currentHealth)
            + (4.0F - model.RIGHT_ARM.currentHealth);
        assertEquals("2F overflow from HEAD must flow into neighbour chestplate parts", 2.0F, neighbourDamage, 0.001F);
    }

    @Test
    public void testDamageEdgeCasesZeroNegativeNaNInfinityMaxValue() {
        DamageablePart part = new DamageablePart(4, true, EnumPlayerPart.HEAD);

        // 0 damage
        assertEquals(0.0F, part.damage(0.0F, null, false), 0.0001F);
        assertEquals(4.0F, part.currentHealth, 0.0001F);

        // Negative damage
        assertEquals(0.0F, part.damage(-5.0F, null, false), 0.0001F);
        assertEquals(4.0F, part.currentHealth, 0.0001F);

        // Float.NaN must NOT corrupt health into NaN
        float nanResult = part.damage(Float.NaN, null, false);
        assertFalse("Float.NaN damage must NOT corrupt currentHealth to NaN", Float.isNaN(part.currentHealth));
        assertFalse("Float.NaN damage must NOT return NaN", Float.isNaN(nanResult));
        assertEquals("Float.NaN damage must leave health unchanged", 4.0F, part.currentHealth, 0.0001F);

        // Float.POSITIVE_INFINITY must cleanly clamp to 0F without NaN
        DamageablePart infPart = new DamageablePart(4, true, EnumPlayerPart.HEAD);
        infPart.damage(Float.POSITIVE_INFINITY, null, false);
        assertFalse(Float.isNaN(infPart.currentHealth));
        assertEquals(0.0F, infPart.currentHealth, 0.0001F);

        // Float.MAX_VALUE must cleanly clamp to 0F and return leftover > 0
        DamageablePart maxPart = new DamageablePart(4, true, EnumPlayerPart.HEAD);
        float leftover = maxPart.damage(Float.MAX_VALUE, null, false);
        assertEquals(0.0F, maxPart.currentHealth, 0.0001F);
        assertTrue(leftover > 0.0F);
    }

    @Test
    public void testPartHealerBandageAndPlasterTimingsAndCompletion() {
        // Bandage: 18*20 = 360 ticks per heal, 4 heals, 2500ms applyTime
        assertEquals(Integer.valueOf(2500), FirstAidRegistryImpl.INSTANCE.getPartHealingTime(FirstAidItems.BANDAGE));
        AbstractPartHealer bandage = FirstAidRegistryImpl.INSTANCE
            .getPartHealer(new ItemStack(FirstAidItems.BANDAGE, 1));
        assertNotNull(bandage);
        assertEquals(18 * 20, bandage.ticksPerHeal);
        assertEquals(4, bandage.maxHeal);

        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "BandageUser");
        DamageablePart body = new DamageablePart(6, true, EnumPlayerPart.BODY);
        body.damage(5.0F, player, false); // 1.0F left
        body.activeHealer = bandage;

        for (int t = 1; t < 360; t++) {
            body.tick(serverWorld, player, false);
        }
        assertEquals("Must not heal before tick 360", 1.0F, body.currentHealth, 0.001F);
        body.tick(serverWorld, player, false); // tick 360
        assertEquals("Must heal +1F at tick 360", 2.0F, body.currentHealth, 0.001F);
        assertNotNull(body.activeHealer);

        // Remaining 3 * 360 = 1080 ticks
        for (int t = 0; t < 3 * 360; t++) {
            body.tick(serverWorld, player, false);
        }
        assertEquals("Bandage must heal 4F total (1 -> 5)", 5.0F, body.currentHealth, 0.001F);
        assertNull("Completed Bandage must clear activeHealer", body.activeHealer);

        // Plaster: 22*20 = 440 ticks per heal, 2 heals, 3000ms applyTime
        assertEquals(Integer.valueOf(3000), FirstAidRegistryImpl.INSTANCE.getPartHealingTime(FirstAidItems.PLASTER));
        AbstractPartHealer plaster = FirstAidRegistryImpl.INSTANCE
            .getPartHealer(new ItemStack(FirstAidItems.PLASTER, 1));
        assertNotNull(plaster);
        assertEquals(22 * 20, plaster.ticksPerHeal);
        assertEquals(2, plaster.maxHeal);

        DamageablePart arm = new DamageablePart(4, false, EnumPlayerPart.LEFT_ARM);
        arm.damage(3.0F, player, false); // 1.0F left
        arm.activeHealer = plaster;
        for (int t = 0; t < 2 * 440; t++) {
            arm.tick(serverWorld, player, false);
        }
        assertEquals("Plaster must heal 2F total (1 -> 3)", 3.0F, arm.currentHealth, 0.001F);
        assertNull("Completed Plaster must clear activeHealer", arm.activeHealer);
    }

    @Test
    public void testMorphineDurationRangeAndDebuffSuppressionAndReenable() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "MorphineTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        // Verify RNG range [4200, 5400] across 50 samples
        for (int i = 0; i < 50; i++) {
            model.applyMorphine();
            int ticks = model.getMorphineTicks();
            assertTrue("Morphine ticks " + ticks + " must be >= 4200", ticks >= 4200);
            assertTrue("Morphine ticks " + ticks + " must be <= 5400", ticks <= 5400);
            assertEquals("Morphine ticks must be 4200 + k*300", 0, (ticks - 4200) % 300);
        }

        // Damage BODY below 25% (Weakness threshold) while morphine is active
        model.BODY.damage(5.0F, player, false); // 1/6 = 0.166 < 0.25
        model.applyMorphine();
        int remaining = model.getMorphineTicks();

        // While morphine is active, constant Weakness must NOT be applied
        model.tick(serverWorld, player);
        assertFalse("Weakness must be suppressed while morphine is active", player.isPotionActive(Potion.weakness));

        // On-hit Blindness via DamageDistribution must also be suppressed while morphine > 0
        List<Pair<Integer, EnumPlayerPart[]>> headOnly = new ArrayList<Pair<Integer, EnumPlayerPart[]>>();
        headOnly.add(Pair.of(EnumPlayerPart.ARMOR_SLOT_HELMET, new EnumPlayerPart[] { EnumPlayerPart.HEAD }));
        new StandardDamageDistribution(headOnly).distributeDamage(2.5F, player, DamageSource.anvil, false);
        assertFalse(
            "On-hit Blindness must be suppressed while morphine is active",
            player.isPotionActive(Potion.blindness));

        // Drain morphine ticks to 0 (advancing active Morphine PotionEffect just like vanilla EntityLivingBase)
        for (int t = 0; t < remaining; t++) {
            if (FirstAid.MORPHINE != null) {
                net.minecraft.potion.PotionEffect effect = player.getActivePotionEffect(FirstAid.MORPHINE);
                if (effect != null && !effect.onUpdate(player)) {
                    player.removePotionEffect(FirstAid.MORPHINE.id);
                }
            }
            model.tick(serverWorld, player);
        }
        assertEquals(0, model.getMorphineTicks());
        model.tick(serverWorld, player);
        assertTrue("Constant Weakness must re-enable after morphine expires", player.isPotionActive(Potion.weakness));
    }
}
