package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.debuff.IDebuff;
import ichttt.mods.firstaid.api.enums.EnumDebuffSlot;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.damagesystem.debuff.AbstractDebuff;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.items.ItemMorphine;
import ichttt.mods.firstaid.common.network.MessagePlayHurtSound;

public class DebuffAndConfigTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private World serverWorld;

    @Before
    public void setUp() {
        TestHarness.resetState();
        serverWorld = TestHarness.createWorld(false);
    }

    private IDebuff findDebuff(EnumDebuffSlot slot, Potion potion) {
        for (IDebuff debuff : FirstAidRegistryImpl.INSTANCE.getDebuffs(slot)) {
            if (debuff instanceof AbstractDebuff && ((AbstractDebuff) debuff).effect == potion) {
                return debuff;
            }
        }
        throw new AssertionError("Debuff for potion " + potion.getName() + " not found in slot " + slot);
    }

    @Test
    public void testHeadBlindnessOnHitBoundariesAndHeartbeatSound() {
        IDebuff blindness = findDebuff(EnumDebuffSlot.HEAD, Potion.blindness);

        // Below 1.0F -> none
        TestHarness.TestPlayerMP pBelow = TestHarness.createServerPlayer(serverWorld, "BlindBelow");
        TestHarness.NETWORK.clear();
        blindness.handleDamageTaken(0.99F, 0.75F, pBelow);
        assertNull(pBelow.getActivePotionEffect(Potion.blindness));
        assertTrue(
            TestHarness.NETWORK.getSentOfType(MessagePlayHurtSound.class)
                .isEmpty());

        // Equal 1.0F -> 80 ticks + heartbeat sound (80)
        TestHarness.TestPlayerMP pLow = TestHarness.createServerPlayer(serverWorld, "BlindLow");
        TestHarness.NETWORK.clear();
        blindness.handleDamageTaken(1.0F, 0.75F, pLow);
        PotionEffect eLow = pLow.getActivePotionEffect(Potion.blindness);
        assertNotNull(eLow);
        assertEquals(80, eLow.getDuration());
        assertEquals(0, eLow.getAmplifier());
        List<MessagePlayHurtSound> lowSounds = TestHarness.NETWORK.getSentOfType(MessagePlayHurtSound.class);
        assertEquals(1, lowSounds.size());
        assertEquals(
            "firstaid:debuff.heartbeat",
            TestHarness.getField(MessagePlayHurtSound.class, lowSounds.get(0), "soundName"));
        assertEquals(
            Integer.valueOf(80),
            TestHarness.getField(MessagePlayHurtSound.class, lowSounds.get(0), "duration"));

        // Just below 2.0F -> still 80 ticks
        TestHarness.TestPlayerMP pMid = TestHarness.createServerPlayer(serverWorld, "BlindMid");
        blindness.handleDamageTaken(1.99F, 0.50F, pMid);
        assertEquals(
            80,
            pMid.getActivePotionEffect(Potion.blindness)
                .getDuration());

        // Equal 2.0F -> 160 ticks + heartbeat sound (160)
        TestHarness.TestPlayerMP pHigh = TestHarness.createServerPlayer(serverWorld, "BlindHigh");
        TestHarness.NETWORK.clear();
        blindness.handleDamageTaken(2.0F, 0.50F, pHigh);
        assertEquals(
            160,
            pHigh.getActivePotionEffect(Potion.blindness)
                .getDuration());
        List<MessagePlayHurtSound> highSounds = TestHarness.NETWORK.getSentOfType(MessagePlayHurtSound.class);
        assertEquals(1, highSounds.size());
        assertEquals(
            Integer.valueOf(160),
            TestHarness.getField(MessagePlayHurtSound.class, highSounds.get(0), "duration"));

        // Above 2.0F -> 160 ticks
        TestHarness.TestPlayerMP pAbove = TestHarness.createServerPlayer(serverWorld, "BlindAbove");
        blindness.handleDamageTaken(3.5F, 0.10F, pAbove);
        assertEquals(
            160,
            pAbove.getActivePotionEffect(Potion.blindness)
                .getDuration());
    }

    @Test
    public void testHeadAndBodyNauseaOnHitBoundaries() {
        // Head Nausea: >= 3F -> 320, >= 2F -> 240
        IDebuff headNausea = findDebuff(EnumDebuffSlot.HEAD, Potion.confusion);
        TestHarness.TestPlayerMP p1 = TestHarness.createServerPlayer(serverWorld, "HN1");
        headNausea.handleDamageTaken(1.99F, 0.5F, p1);
        assertNull(p1.getActivePotionEffect(Potion.confusion));

        TestHarness.TestPlayerMP p2 = TestHarness.createServerPlayer(serverWorld, "HN2");
        headNausea.handleDamageTaken(2.0F, 0.5F, p2);
        assertEquals(
            240,
            p2.getActivePotionEffect(Potion.confusion)
                .getDuration());

        TestHarness.TestPlayerMP p3 = TestHarness.createServerPlayer(serverWorld, "HN3");
        headNausea.handleDamageTaken(2.99F, 0.25F, p3);
        assertEquals(
            240,
            p3.getActivePotionEffect(Potion.confusion)
                .getDuration());

        TestHarness.TestPlayerMP p4 = TestHarness.createServerPlayer(serverWorld, "HN4");
        headNausea.handleDamageTaken(3.0F, 0.25F, p4);
        assertEquals(
            320,
            p4.getActivePotionEffect(Potion.confusion)
                .getDuration());

        // Body Nausea: >= 4F -> 320, >= 2F -> 160
        IDebuff bodyNausea = findDebuff(EnumDebuffSlot.BODY, Potion.confusion);
        TestHarness.TestPlayerMP b1 = TestHarness.createServerPlayer(serverWorld, "BN1");
        bodyNausea.handleDamageTaken(1.99F, 0.5F, b1);
        assertNull(b1.getActivePotionEffect(Potion.confusion));

        TestHarness.TestPlayerMP b2 = TestHarness.createServerPlayer(serverWorld, "BN2");
        bodyNausea.handleDamageTaken(2.0F, 0.5F, b2);
        assertEquals(
            160,
            b2.getActivePotionEffect(Potion.confusion)
                .getDuration());

        TestHarness.TestPlayerMP b3 = TestHarness.createServerPlayer(serverWorld, "BN3");
        bodyNausea.handleDamageTaken(3.99F, 0.3F, b3);
        assertEquals(
            160,
            b3.getActivePotionEffect(Potion.confusion)
                .getDuration());

        TestHarness.TestPlayerMP b4 = TestHarness.createServerPlayer(serverWorld, "BN4");
        bodyNausea.handleDamageTaken(4.0F, 0.3F, b4);
        assertEquals(
            320,
            b4.getActivePotionEffect(Potion.confusion)
                .getDuration());
    }

    @Test
    public void testBodyWeaknessConstantBoundaries() {
        // Weakness: < 0.25 -> amp 1 (II); < 0.50 -> amp 0 (I); >= 0.50 -> none
        assertConstantRatioAmplifier(EnumDebuffSlot.BODY, Potion.weakness, 0.51F, null);
        assertConstantRatioAmplifier(EnumDebuffSlot.BODY, Potion.weakness, 0.50F, null);
        assertConstantRatioAmplifier(EnumDebuffSlot.BODY, Potion.weakness, 0.49F, Integer.valueOf(0));
        assertConstantRatioAmplifier(EnumDebuffSlot.BODY, Potion.weakness, 0.25F, Integer.valueOf(0));
        assertConstantRatioAmplifier(EnumDebuffSlot.BODY, Potion.weakness, 0.24F, Integer.valueOf(1));
    }

    private void assertConstantRatioAmplifier(EnumDebuffSlot slot, Potion potion, float ratio, Integer expectedAmp) {
        IDebuff debuff = findDebuff(slot, potion);
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "Const_" + ratio);
        debuff.update(player, ratio);
        PotionEffect effect = player.getActivePotionEffect(potion);
        if (expectedAmp == null) {
            assertNull("Ratio " + ratio + " must NOT trigger " + potion.getName(), effect);
        } else {
            assertNotNull("Ratio " + ratio + " must trigger " + potion.getName(), effect);
            assertEquals("Wrong amplifier at ratio " + ratio, expectedAmp.intValue(), effect.getAmplifier());
            assertEquals(240, effect.getDuration());
        }
    }

    @Test
    public void testArmsMiningFatigueSharedBoundaries() {
        // Mining Fatigue: < 0.25 -> amp 2, < 0.50 -> amp 1, < 0.75 -> amp 0, >= 0.75 -> none
        assertArmsAmplifier(3.0F, 3.0F, null); // avg = 0.75 -> none
        assertArmsAmplifier(2.9F, 3.0F, Integer.valueOf(0)); // avg = 0.7375 -> amp 0
        assertArmsAmplifier(2.0F, 2.0F, Integer.valueOf(0)); // avg = 0.50 -> amp 0
        assertArmsAmplifier(1.9F, 2.0F, Integer.valueOf(1)); // avg = 0.4875 -> amp 1
        assertArmsAmplifier(1.0F, 1.0F, Integer.valueOf(1)); // avg = 0.25 -> amp 1
        assertArmsAmplifier(0.9F, 1.0F, Integer.valueOf(2)); // avg = 0.2375 -> amp 2
    }

    private void assertArmsAmplifier(float leftArmHp, float rightArmHp, Integer expectedAmp) {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "ArmsTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        model.LEFT_ARM.currentHealth = leftArmHp;
        model.RIGHT_ARM.currentHealth = rightArmHp;
        model.tick(serverWorld, player);
        PotionEffect effect = player.getActivePotionEffect(Potion.digSlowdown);
        if (expectedAmp == null) {
            assertNull("Expected no mining fatigue", effect);
        } else {
            assertNotNull("Expected mining fatigue amp " + expectedAmp, effect);
            assertEquals(expectedAmp.intValue(), effect.getAmplifier());
        }
    }

    @Test
    public void testLegsAndFeetSlownessSharedBoundaries() {
        // Slowness: < 0.35 -> amp 2, < 0.60 -> amp 1, < 0.80 -> amp 0, >= 0.80 -> none
        assertLegsAmplifier(0.80F, null);
        assertLegsAmplifier(0.79F, Integer.valueOf(0));
        assertLegsAmplifier(0.60F, Integer.valueOf(0));
        assertLegsAmplifier(0.59F, Integer.valueOf(1));
        assertLegsAmplifier(0.35F, Integer.valueOf(1));
        assertLegsAmplifier(0.34F, Integer.valueOf(2));
    }

    private void assertLegsAmplifier(float ratio, Integer expectedAmp) {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "LegsTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        float hp = ratio * 4.0F;
        model.LEFT_LEG.currentHealth = hp;
        model.RIGHT_LEG.currentHealth = hp;
        model.LEFT_FOOT.currentHealth = hp;
        model.RIGHT_FOOT.currentHealth = hp;
        model.tick(serverWorld, player);
        PotionEffect effect = player.getActivePotionEffect(Potion.moveSlowdown);
        if (expectedAmp == null) {
            assertNull("Expected no slowness at ratio " + ratio, effect);
        } else {
            assertNotNull("Expected slowness amp " + expectedAmp + " at ratio " + ratio, effect);
            assertEquals(expectedAmp.intValue(), effect.getAmplifier());
        }
    }

    @Test
    public void testDebuffStateIsolationAcrossMultiplePlayers() {
        TestHarness.TestPlayerMP injured = TestHarness.createServerPlayer(serverWorld, "InjuredPlayer");
        TestHarness.TestPlayerMP healthy = TestHarness.createServerPlayer(serverWorld, "HealthyPlayer");
        AbstractPlayerDamageModel injuredModel = PlayerDataManager.getDamageModel(injured);
        AbstractPlayerDamageModel healthyModel = PlayerDataManager.getDamageModel(healthy);
        assertNotNull(injuredModel);
        assertNotNull(healthyModel);

        injuredModel.BODY.damage(5.0F, injured, true); // 1/6 -> Weakness II
        injuredModel.LEFT_ARM.damage(3.5F, injured, true);
        injuredModel.RIGHT_ARM.damage(3.5F, injured, true); // Mining Fatigue III
        injuredModel.LEFT_LEG.damage(3.5F, injured, true);
        injuredModel.RIGHT_LEG.damage(3.5F, injured, true);
        injuredModel.LEFT_FOOT.damage(3.5F, injured, true);
        injuredModel.RIGHT_FOOT.damage(3.5F, injured, true); // Slowness III

        injuredModel.tick(serverWorld, injured);
        healthyModel.tick(serverWorld, healthy);

        assertEquals(
            1,
            injured.getActivePotionEffect(Potion.weakness)
                .getAmplifier());
        assertEquals(
            2,
            injured.getActivePotionEffect(Potion.digSlowdown)
                .getAmplifier());
        assertEquals(
            2,
            injured.getActivePotionEffect(Potion.moveSlowdown)
                .getAmplifier());

        assertNull(
            "Healthy player must NOT inherit injured player's Weakness",
            healthy.getActivePotionEffect(Potion.weakness));
        assertNull(
            "Healthy player must NOT inherit injured player's Mining Fatigue",
            healthy.getActivePotionEffect(Potion.digSlowdown));
        assertNull(
            "Healthy player must NOT inherit injured player's Slowness",
            healthy.getActivePotionEffect(Potion.moveSlowdown));
    }

    // --- Bug #13: ItemMorphine.getItemUseAction must return EnumAction.eat ---

    @Test
    public void testBug13_itemMorphineUseActionIsEat() {
        ItemMorphine morphine = new ItemMorphine();
        assertEquals(
            "ItemMorphine.getItemUseAction must match 1.11.2 EnumAction.eat",
            EnumAction.eat,
            morphine.getItemUseAction(new ItemStack(FirstAidItems.MORPHINE)));
    }

    // --- Bug #8: onWorldLoad must set naturalRegeneration for BOTH "false" and "true" ---

    @Test
    public void testBug08_onWorldLoadSetsNaturalRegenerationBothFalseAndTrue() {
        World world = TestHarness.createWorld(false);
        world.getGameRules()
            .setOrCreateGameRule("naturalRegeneration", "true");

        FirstAidConfig.externalHealing.allowNaturalRegeneration = false;
        EventHandler.INSTANCE.onWorldLoad(new WorldEvent.Load(world));
        assertFalse(
            "onWorldLoad must disable naturalRegeneration when allowNaturalRegeneration=false",
            world.getGameRules()
                .getGameRuleBooleanValue("naturalRegeneration"));

        FirstAidConfig.externalHealing.allowNaturalRegeneration = true;
        EventHandler.INSTANCE.onWorldLoad(new WorldEvent.Load(world));
        assertTrue(
            "onWorldLoad must restore naturalRegeneration='true' when allowNaturalRegeneration=true",
            world.getGameRules()
                .getGameRuleBooleanValue("naturalRegeneration"));
    }

    // --- Missing config exposure: FirstAidConfig must load & save ConditionOnHit and ConditionConstant ---

    @Test
    public void testConfigPersistsAndLoadsDebuffConditionArrays() throws Exception {
        File cfgFile = tempFolder.newFile("firstaid_debuffs.cfg");
        FirstAidConfig.configuration = null;
        FirstAidConfig.synchronizeConfiguration(cfgFile);

        String savedText = new String(Files.readAllBytes(cfgFile.toPath()), StandardCharsets.UTF_8);
        String lower = savedText.toLowerCase(Locale.ROOT);
        assertTrue(
            "Config file must persist ConditionOnHit damageTaken/debuffLength arrays",
            lower.contains("damagetaken") && lower.contains("debufflength"));
        assertTrue(
            "Config file must persist ConditionConstant healthPercentageLeft/debuffStrength arrays",
            lower.contains("healthpercentageleft") && lower.contains("debuffstrength"));

        // Verify loading modified values back from disk into ConditionOnHit and ConditionConstant
        FirstAidConfig.debuffs.head.blindnessConditions.damageTaken = new float[] { 9.0F };
        FirstAidConfig.debuffs.body.weaknessConditions.healthPercentageLeft = new float[] { 0.99F };
        FirstAidConfig.configuration = null;
        FirstAidConfig.synchronizeConfiguration(cfgFile);

        assertTrue(
            "Reloading default config must restore ConditionOnHit damageTaken from file",
            Arrays.equals(new float[] { 2.0F, 1.0F }, FirstAidConfig.debuffs.head.blindnessConditions.damageTaken));
        assertTrue(
            "Reloading default config must restore ConditionConstant healthPercentageLeft from file",
            Arrays.equals(
                new float[] { 0.25F, 0.50F },
                FirstAidConfig.debuffs.body.weaknessConditions.healthPercentageLeft));
    }

    // --- Bug #14: Low-HP heartbeat must be gated by a config toggle defaulting to false ---

    @Test
    public void testBug14_lowHealthHeartbeatHasConfigToggleDefaultingToFalse() throws Exception {
        Field heartbeatField = findHeartbeatConfigField();
        assertNotNull(
            "FirstAidConfig must expose a boolean toggle for low-health heartbeat (default false to match 1.11.2)",
            heartbeatField);

        Object owner = resolveConfigOwner(heartbeatField.getDeclaringClass());
        heartbeatField.setAccessible(true);
        boolean defaultVal = heartbeatField.getBoolean(owner);
        assertFalse("Low-health heartbeat config toggle must default to false for 1.11.2 parity", defaultVal);

        File cfgFile = tempFolder.newFile("firstaid_heartbeat.cfg");
        FirstAidConfig.configuration = null;
        FirstAidConfig.synchronizeConfiguration(cfgFile);
        String savedText = new String(Files.readAllBytes(cfgFile.toPath()), StandardCharsets.UTF_8)
            .toLowerCase(Locale.ROOT);
        assertTrue("Config file must persist the low-health heartbeat toggle", savedText.contains("heartbeat"));
    }

    private static Field findHeartbeatConfigField() {
        Class<?>[] candidates = new Class<?>[] { FirstAidConfig.class, FirstAidConfig.Overlay.class,
            FirstAidConfig.Debuffs.class, FirstAidConfig.DamageSystem.class };
        for (Class<?> cls : candidates) {
            for (Field f : cls.getDeclaredFields()) {
                if ((f.getType() == boolean.class || f.getType() == Boolean.class) && f.getName()
                    .toLowerCase(Locale.ROOT)
                    .contains("heartbeat")) {
                    return f;
                }
            }
        }
        return null;
    }

    private static Object resolveConfigOwner(Class<?> declaringClass) {
        if (declaringClass == FirstAidConfig.class) {
            return null;
        }
        if (declaringClass == FirstAidConfig.Overlay.class) {
            return FirstAidConfig.overlay;
        }
        if (declaringClass == FirstAidConfig.Debuffs.class) {
            return FirstAidConfig.debuffs;
        }
        if (declaringClass == FirstAidConfig.DamageSystem.class) {
            return FirstAidConfig.damageSystem;
        }
        return null;
    }
}
