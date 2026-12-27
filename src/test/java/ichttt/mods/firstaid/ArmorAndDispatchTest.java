package ichttt.mods.firstaid;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.world.World;
import net.minecraftforge.common.ISpecialArmor;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.Before;
import org.junit.Test;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLLoadCompleteEvent;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.debuff.builder.DebuffBuilderFactory;
import ichttt.mods.firstaid.api.enums.EnumDebuffSlot;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.apiimpl.RegistryManager;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.StandardDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.util.ArmorUtils;
import ichttt.mods.firstaid.common.util.CommonUtils;

public class ArmorAndDispatchTest {

    private World serverWorld;

    @Before
    public void setUp() {
        TestHarness.resetState();
        serverWorld = TestHarness.createWorld(false);
    }

    @Test
    public void test1710ArmorSlotMappingMatchesRules() {
        assertEquals(0, EnumPlayerPart.ARMOR_SLOT_BOOTS);
        assertEquals(1, EnumPlayerPart.ARMOR_SLOT_LEGGINGS);
        assertEquals(2, EnumPlayerPart.ARMOR_SLOT_CHESTPLATE);
        assertEquals(3, EnumPlayerPart.ARMOR_SLOT_HELMET);

        assertEquals(0, EnumPlayerPart.LEFT_FOOT.armorSlot);
        assertEquals(0, EnumPlayerPart.RIGHT_FOOT.armorSlot);
        assertEquals(1, EnumPlayerPart.LEFT_LEG.armorSlot);
        assertEquals(1, EnumPlayerPart.RIGHT_LEG.armorSlot);
        assertEquals(2, EnumPlayerPart.BODY.armorSlot);
        assertEquals(2, EnumPlayerPart.LEFT_ARM.armorSlot);
        assertEquals(2, EnumPlayerPart.RIGHT_ARM.armorSlot);
        assertEquals(3, EnumPlayerPart.HEAD.armorSlot);

        assertEquals(Collections.singletonList(EnumPlayerPart.HEAD), CommonUtils.SLOT_TO_PARTS.get(3));
        assertTrue(
            CommonUtils.SLOT_TO_PARTS.get(2)
                .contains(EnumPlayerPart.BODY));
        assertTrue(
            CommonUtils.SLOT_TO_PARTS.get(2)
                .contains(EnumPlayerPart.LEFT_ARM));
        assertTrue(
            CommonUtils.SLOT_TO_PARTS.get(2)
                .contains(EnumPlayerPart.RIGHT_ARM));
        assertTrue(
            CommonUtils.SLOT_TO_PARTS.get(1)
                .contains(EnumPlayerPart.LEFT_LEG));
        assertTrue(
            CommonUtils.SLOT_TO_PARTS.get(1)
                .contains(EnumPlayerPart.RIGHT_LEG));
        assertTrue(
            CommonUtils.SLOT_TO_PARTS.get(0)
                .contains(EnumPlayerPart.LEFT_FOOT));
        assertTrue(
            CommonUtils.SLOT_TO_PARTS.get(0)
                .contains(EnumPlayerPart.RIGHT_FOOT));
    }

    // --- Bug #7: Vanilla armor durability must use (int) Math.max(1.0F, damage), NOT damage / 4 ---

    @Test
    public void testBug07_vanillaArmorDurabilityDamageMatches1112Formula() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "Knight");
        ItemStack chestplate = new ItemStack(Items.diamond_chestplate, 1, 0);
        player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_CHESTPLATE] = chestplate;

        // Diamond chestplate: damageReduceAmount = 8, mod = 2.5 -> 20.5 -> capped 20.0 -> 80% reduction
        float remaining = ArmorUtils
            .applyArmor(player, chestplate, new DamageSource("mob"), 8.0D, EnumPlayerPart.ARMOR_SLOT_CHESTPLATE);

        assertEquals("Diamond chestplate should reduce 8.0 damage by 80% to 1.6", 1.6F, remaining, 0.001F);
        assertEquals(
            "Vanilla armor durability wear must be (int) Math.max(1.0F, damage) = 8 (NOT damage/4 = 2)",
            8,
            chestplate.getItemDamage());
    }

    @Test
    public void testBug07_vanillaArmorMinimumOneDurabilityOnSmallDamage() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "Scout");
        ItemStack helmet = new ItemStack(Items.iron_helmet, 1, 0);
        player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_HELMET] = helmet;

        ArmorUtils.applyArmor(player, helmet, new DamageSource("mob"), 0.4D, EnumPlayerPart.ARMOR_SLOT_HELMET);
        assertEquals("Minimum durability wear on hit must be 1", 1, helmet.getItemDamage());
    }

    // --- Bug #7b: ISpecialArmor null-safety & safe absorption ratio cap ---

    @Test
    public void testBug07_specialArmorNullPropertiesDoesNotThrowNpe() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "ModdedArmorUser");
        Item nullPropArmor = new NullPropertiesSpecialArmor();
        ItemStack stack = new ItemStack(nullPropArmor, 1);
        player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_HELMET] = stack;

        float remaining = ArmorUtils
            .applyArmor(player, stack, new DamageSource("mob"), 6.0D, EnumPlayerPart.ARMOR_SLOT_HELMET);
        assertEquals("Null ISpecialArmor properties must fall back cleanly without NPE", 6.0F, remaining, 0.001F);
    }

    @Test
    public void testBug07_specialArmorRatioIsCappedAt100PercentAndUsesForgeUnits() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "SpecialHelmetUser");
        // 16% vanilla AbsorbRatio on helmet (multiplier 6.0 -> 0.96 scaled ratio) -> absorbs 9.6 of 10.0
        Item strongHelmet = new FixedRatioSpecialArmor(0.16D, Integer.MAX_VALUE);
        ItemStack stack = new ItemStack(strongHelmet, 1);
        player.inventory.armorInventory[EnumPlayerPart.ARMOR_SLOT_HELMET] = stack;

        float remaining = ArmorUtils
            .applyArmor(player, stack, new DamageSource("mob"), 10.0D, EnumPlayerPart.ARMOR_SLOT_HELMET);
        assertEquals("0.16 * 6.0 = 0.96 scaled ratio leaves 0.4 damage", 0.4F, remaining, 0.001F);

        // 25% vanilla AbsorbRatio on helmet (multiplier 6.0 -> 1.50 unclamped) caps cleanly at 1.0D (0.0F remaining)
        Item immuneHelmet = new FixedRatioSpecialArmor(0.25D, Integer.MAX_VALUE);
        ItemStack immuneStack = new ItemStack(immuneHelmet, 1);
        float immuneRem = ArmorUtils
            .applyArmor(player, immuneStack, new DamageSource("mob"), 10.0D, EnumPlayerPart.ARMOR_SLOT_HELMET);
        assertEquals("Scaled ratio must cap at 1.0D without going negative", 0.0F, immuneRem, 0.001F);

        // AbsorbMax is in 1/25 half-heart units (100 / 25.0 = 4.0 half-hearts max absorbed)
        Item cappedAbsorbHelmet = new FixedRatioSpecialArmor(1.0D, 100);
        ItemStack cappedStack = new ItemStack(cappedAbsorbHelmet, 1);
        float cappedRem = ArmorUtils
            .applyArmor(player, cappedStack, new DamageSource("mob"), 10.0D, EnumPlayerPart.ARMOR_SLOT_HELMET);
        assertEquals("AbsorbMax=100 must cap absorption at 4.0 damage (100 / 25.0)", 6.0F, cappedRem, 0.001F);
    }

    // --- Null / unknown third-party DamageSource safety ---

    @Test
    public void testNullAndUnknownThirdPartyDamageSourcesNeverThrowNpe() {
        assertSame(RandomDamageDistribution.NEAREST_KILL, FirstAidRegistryImpl.INSTANCE.getDamageDistribution(null));
        assertSame(
            RandomDamageDistribution.NEAREST_KILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistribution(new DamageSource(null)));
        assertSame(
            RandomDamageDistribution.NEAREST_KILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistribution(new DamageSource("lycanites.bleed")));
        assertSame(
            RandomDamageDistribution.NEAREST_KILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistribution(new DamageSource("gas_suffocation")));

        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "CompatTester");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        float startHp = model.getCurrentHealth();

        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(player, null, 2.0F));
        EventHandler.INSTANCE
            .onLivingHurt(TestHarness.createHurtEvent(player, new DamageSource("lycanites.bleed"), 2.0F));
        EventHandler.INSTANCE
            .onLivingHurt(TestHarness.createHurtEvent(player, new DamageSource("gas_suffocation"), 2.0F));

        assertEquals(startHp - 6.0F, model.getCurrentHealth(), 0.001F);
    }

    // --- Bug #11: Projectile dispatch checks explicit FirstAidRegistryImpl binding BEFORE ProjectileHelper ---

    @Test
    public void testBug11_explicitProjectileBindingOverridesProjectileHelper() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "ArcherTarget");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        // Register explicit binding: "custom_foot_arrow" -> LEFT_FOOT
        List<Pair<Integer, EnumPlayerPart[]>> footOnly = Collections
            .singletonList(Pair.of(EnumPlayerPart.ARMOR_SLOT_BOOTS, new EnumPlayerPart[] { EnumPlayerPart.LEFT_FOOT }));
        FirstAidRegistryImpl.INSTANCE.bindDamageSourceStandard("custom_foot_arrow", footOnly);

        // Projectile positioned at HEAD height (1.6..1.9)
        Entity arrowAtHead = TestHarness.createDummyProjectile(serverWorld, 1.6D, 1.9D);
        DamageSource customArrow = new EntityDamageSourceIndirect("custom_foot_arrow", arrowAtHead, arrowAtHead)
            .setProjectile();

        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(player, customArrow, 2.0F));

        assertEquals(
            "Explicit registry binding for projectile must take precedence over ProjectileHelper",
            2.0F,
            model.LEFT_FOOT.currentHealth,
            0.001F);
        assertEquals(
            "HEAD must NOT be damaged when explicit binding routes projectile to LEFT_FOOT",
            4.0F,
            model.HEAD.currentHealth,
            0.001F);
    }

    @Test
    public void testBug11_unboundProjectileFallsBackToProjectileHelper() {
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "FallbackArcherTarget");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);

        // Unbound "arrow" hitting HEAD Y-band (1.6..1.9) should use ProjectileHelper -> HEAD
        Entity arrowAtHead = TestHarness.createDummyProjectile(serverWorld, 1.6D, 1.9D);
        DamageSource arrow = new EntityDamageSourceIndirect("arrow", arrowAtHead, arrowAtHead).setProjectile();

        EventHandler.INSTANCE.onLivingHurt(TestHarness.createHurtEvent(player, arrow, 2.0F));

        assertEquals(
            "Unbound arrow at head height must hit HEAD via ProjectileHelper fallback",
            2.0F,
            model.HEAD.currentHealth,
            0.001F);
    }

    // --- Bug #12: starve/drown respect 1.12.2 hardMode (false=ANY_NOKILL, true=BODY / BODY+HEAD), keep EnviroMine ---

    @Test
    @SuppressWarnings("unchecked")
    public void testBug12_starveAndDrownRespectHardModeFlag() {
        // hardMode = false (default 1.12.2): both starve and drown use ANY_NOKILL
        assertSame(
            "starve must use ANY_NOKILL when hardMode=false (1.12.2 parity)",
            RandomDamageDistribution.ANY_NOKILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistribution(DamageSource.starve));
        assertSame(
            "drown must use ANY_NOKILL when hardMode=false (1.12.2 parity)",
            RandomDamageDistribution.ANY_NOKILL,
            FirstAidRegistryImpl.INSTANCE.getDamageDistribution(DamageSource.drown));

        // hardMode = true: starve=[BODY], drown=[BODY, HEAD]
        FirstAidConfig.hardMode = true;
        RegistryManager.registerDefaults();

        IDamageDistribution starveDist = FirstAidRegistryImpl.INSTANCE.getDamageDistribution(DamageSource.starve);
        assertTrue(
            "starve must use StandardDamageDistribution when hardMode=true",
            starveDist instanceof StandardDamageDistribution);
        List<Pair<Integer, EnumPlayerPart[]>> partList = (List<Pair<Integer, EnumPlayerPart[]>>) TestHarness
            .getField(StandardDamageDistribution.class, starveDist, "partList");
        assertEquals("starve priority table must contain ONLY [BODY] when hardMode=true", 1, partList.size());
        assertEquals(
            Integer.valueOf(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE),
            partList.get(0)
                .getLeft());
        assertArrayEquals(
            new EnumPlayerPart[] { EnumPlayerPart.BODY },
            partList.get(0)
                .getRight());

        IDamageDistribution drownDist = FirstAidRegistryImpl.INSTANCE.getDamageDistribution(DamageSource.drown);
        assertTrue(
            "drown must use StandardDamageDistribution when hardMode=true",
            drownDist instanceof StandardDamageDistribution);
    }

    @Test
    public void testBug12_enviroMineMappingsArePreserved() {
        String[] enviroSources = new String[] { "dehydration", "thirst", "heatstroke", "hypothermia", "frostbite" };
        for (String name : enviroSources) {
            IDamageDistribution dist = FirstAidRegistryImpl.INSTANCE.getDamageDistribution(new DamageSource(name));
            assertNotSame(
                "EnviroMine source '" + name + "' must keep its explicit mapping",
                RandomDamageDistribution.NEAREST_KILL,
                dist);
            assertTrue(
                "EnviroMine source '" + name + "' must be bound to StandardDamageDistribution",
                dist instanceof StandardDamageDistribution);
        }
    }

    // --- Bug #10: Registry must NOT finalize in postInit; must finalize in FMLLoadCompleteEvent ---

    @Test
    public void testBug10_registryDoesNotFinalizeInPostInitAndHasLoadCompleteHandler() {
        // 1. FirstAid mod class must declare an @Mod.EventHandler taking FMLLoadCompleteEvent
        boolean hasLoadCompleteHandler = false;
        for (Method m : FirstAid.class.getDeclaredMethods()) {
            if (m.isAnnotationPresent(Mod.EventHandler.class)) {
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 1 && params[0] == FMLLoadCompleteEvent.class) {
                    hasLoadCompleteHandler = true;
                    break;
                }
            }
        }
        assertTrue(
            "FirstAid must declare an @Mod.EventHandler method accepting FMLLoadCompleteEvent",
            hasLoadCompleteHandler);

        // 2. Running CommonProxy.postInit must NOT lock out debuff registration for other mods' postInit
        CommonProxy proxy = new CommonProxy();
        proxy.postInit(null);

        boolean registrationAllowedAfterPostInit = ((Boolean) TestHarness
            .getField(FirstAidRegistryImpl.class, FirstAidRegistryImpl.INSTANCE, "registrationAllowed")).booleanValue();
        assertTrue(
            "Registry must remain open for third-party mod registration during/after postInit (finalize only in FMLLoadCompleteEvent)",
            registrationAllowedAfterPostInit);

        // Should succeed without throwing IllegalStateException
        DebuffBuilderFactory.getInstance()
            .newOnHitDebuffBuilder("poison")
            .addBound(2.0F, 60)
            .register(EnumDebuffSlot.HEAD);

        // Finalizing explicitly locks further registration
        FirstAidRegistryImpl.finish();
        boolean registrationAllowedAfterFinish = ((Boolean) TestHarness
            .getField(FirstAidRegistryImpl.class, FirstAidRegistryImpl.INSTANCE, "registrationAllowed")).booleanValue();
        assertFalse("Registry must be locked after finalizeRegistries()", registrationAllowedAfterFinish);
    }

    private static class NullPropertiesSpecialArmor extends Item implements ISpecialArmor {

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

    private static class FixedRatioSpecialArmor extends Item implements ISpecialArmor {

        private final double ratio;
        private final int absorbMax;

        private FixedRatioSpecialArmor(double ratio, int absorbMax) {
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
            return 3;
        }

        @Override
        public void damageArmor(EntityLivingBase entity, ItemStack stack, DamageSource source, int damage, int slot) {}
    }
}
