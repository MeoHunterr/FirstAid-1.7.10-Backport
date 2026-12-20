package ichttt.mods.firstaid.common.apiimpl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.FirstAidRegistry;
import ichttt.mods.firstaid.api.debuff.builder.DebuffBuilderFactory;
import ichttt.mods.firstaid.api.debuff.builder.IDebuffBuilder;
import ichttt.mods.firstaid.api.enums.EnumDebuffSlot;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.PartHealer;
import ichttt.mods.firstaid.common.items.FirstAidItems;

public class RegistryManager {

    public static final String HEARTBEAT_SOUND = FirstAid.MODID + ":debuff.heartbeat";
    public static final List<String> debuffConfigErrors = new ArrayList<>();

    public static void setupRegistries() {
        FirstAidRegistryImpl.setup();
        DebuffBuilderFactory.setInstance(DebuffBuilderFactoryImpl.INSTANCE);
    }

    public static void registerDefaults() {
        FirstAid.LOG.debug("Registering default FirstAid damage distributions and debuffs");
        FirstAidRegistry registry = Objects.requireNonNull(FirstAidRegistry.getImpl(), "FirstAidRegistry not setup");

        // --- HEALING TYPES ---
        registry.registerHealingType(FirstAidItems.BANDAGE, stack -> new PartHealer(18 * 20, 4, stack), 2500);
        registry.registerHealingType(FirstAidItems.PLASTER, stack -> new PartHealer(22 * 20, 2, stack), 3000);

        // --- DAMAGE SOURCES ---
        List<Pair<Integer, EnumPlayerPart[]>> feetList = new ArrayList<>(2);
        feetList.add(
            Pair.of(
                EnumPlayerPart.ARMOR_SLOT_BOOTS,
                new EnumPlayerPart[] { EnumPlayerPart.LEFT_FOOT, EnumPlayerPart.RIGHT_FOOT }));
        feetList.add(
            Pair.of(
                EnumPlayerPart.ARMOR_SLOT_LEGGINGS,
                new EnumPlayerPart[] { EnumPlayerPart.LEFT_LEG, EnumPlayerPart.RIGHT_LEG }));
        registry.bindDamageSourceStandard("fall", feetList);
        registry.bindDamageSourceStandard("hotFloor", feetList);

        List<Pair<Integer, EnumPlayerPart[]>> headList = new ArrayList<>(1);
        headList.add(Pair.of(EnumPlayerPart.ARMOR_SLOT_HELMET, new EnumPlayerPart[] { EnumPlayerPart.HEAD }));
        registry.bindDamageSourceStandard("anvil", headList);
        registry.bindDamageSourceStandard("fallingBlock", headList);

        registry.bindDamageSourceRandom("drown", false, true);
        registry.bindDamageSourceRandom("inWall", false, true);
        registry.bindDamageSourceRandom("suffocate", false, true);

        List<Pair<Integer, EnumPlayerPart[]>> bodyOnlyList = new ArrayList<>(1);
        bodyOnlyList.add(Pair.of(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, new EnumPlayerPart[] { EnumPlayerPart.BODY }));
        registry.bindDamageSourceStandard("starve", bodyOnlyList);

        List<Pair<Integer, EnumPlayerPart[]>> bodyHeadList = new ArrayList<>(2);
        bodyHeadList.add(Pair.of(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, new EnumPlayerPart[] { EnumPlayerPart.BODY }));
        bodyHeadList.add(Pair.of(EnumPlayerPart.ARMOR_SLOT_HELMET, new EnumPlayerPart[] { EnumPlayerPart.HEAD }));
        registry.bindDamageSourceStandard("dehydration", bodyHeadList);
        registry.bindDamageSourceStandard("thirst", bodyHeadList);
        registry.bindDamageSourceStandard("heatstroke", bodyHeadList);
        registry.bindDamageSourceStandard("hypothermia", bodyHeadList);
        registry.bindDamageSourceStandard("frostbite", bodyHeadList);

        registry.bindDamageSourceRandom("magic", false, false);

        // --- DEBUFFS ---
        DebuffBuilderFactory factory = DebuffBuilderFactory.getInstance();
        loadValuesFromConfig(
            factory,
            "blindness",
            () -> FirstAidConfig.debuffs.head.blindness,
            HEARTBEAT_SOUND,
            FirstAidConfig.debuffs.head.blindnessConditions,
            EnumDebuffSlot.HEAD);

        loadValuesFromConfig(
            factory,
            "nausea",
            () -> FirstAidConfig.debuffs.head.nausea,
            null,
            FirstAidConfig.debuffs.head.nauseaConditions,
            EnumDebuffSlot.HEAD);

        loadValuesFromConfig(
            factory,
            "nausea",
            () -> FirstAidConfig.debuffs.body.nausea,
            null,
            FirstAidConfig.debuffs.body.nauseaConditions,
            EnumDebuffSlot.BODY);

        loadValuesFromConfig(
            factory,
            "weakness",
            () -> FirstAidConfig.debuffs.body.weakness,
            FirstAidConfig.debuffs.body.weaknessConditions,
            EnumDebuffSlot.BODY);

        loadValuesFromConfig(
            factory,
            "mining_fatigue",
            () -> FirstAidConfig.debuffs.arms.miningFatigue,
            FirstAidConfig.debuffs.arms.miningFatigueConditions,
            EnumDebuffSlot.ARMS);

        loadValuesFromConfig(
            factory,
            "slowness",
            () -> FirstAidConfig.debuffs.legsAndFeet.slowness,
            FirstAidConfig.debuffs.legsAndFeet.slownessConditions,
            EnumDebuffSlot.LEGS_AND_FEET);
    }

    private static void loadValuesFromConfig(DebuffBuilderFactory factory, String potionName,
        BooleanSupplier enableCondition, String soundName, FirstAidConfig.Debuffs.ConditionOnHit config,
        EnumDebuffSlot slot) {
        if (config.debuffLength.length != config.damageTaken.length) {
            logError("The fields do not have the same amount of values!", potionName, slot);
            return;
        }
        if (config.debuffLength.length == 0) {
            logError("The fields are empty!", potionName, slot);
            return;
        }

        float[] sorted = new float[config.damageTaken.length];
        System.arraycopy(config.damageTaken, 0, sorted, 0, config.damageTaken.length);
        Arrays.sort(sorted);
        ArrayUtils.reverse(sorted);
        if (!Arrays.equals(sorted, config.damageTaken)) {
            logError("The damageTaken field is not sorted descending!", potionName, slot);
            return;
        }

        IDebuffBuilder builder = factory.newOnHitDebuffBuilder(potionName);
        builder.addEnableCondition(enableCondition);
        for (int i = 0; i < config.damageTaken.length; i++) {
            builder.addBound(config.damageTaken[i], config.debuffLength[i]);
        }
        if (soundName != null) {
            builder.addSoundEffect(soundName);
        }
        builder.register(slot);
    }

    private static void loadValuesFromConfig(DebuffBuilderFactory factory, String potionName,
        BooleanSupplier enableCondition, FirstAidConfig.Debuffs.ConditionConstant config, EnumDebuffSlot slot) {
        if (config.debuffStrength.length != config.healthPercentageLeft.length) {
            logError("The fields do not have the same amount of values!", potionName, slot);
            return;
        }
        if (config.healthPercentageLeft.length == 0) {
            logError("The fields are empty!", potionName, slot);
            return;
        }

        float[] sorted = new float[config.healthPercentageLeft.length];
        System.arraycopy(config.healthPercentageLeft, 0, sorted, 0, config.healthPercentageLeft.length);
        Arrays.sort(sorted);
        if (!Arrays.equals(sorted, config.healthPercentageLeft)) {
            logError("The healthPercentageLeft field is not sorted ascending!", potionName, slot);
            return;
        }

        IDebuffBuilder builder = factory.newConstantDebuffBuilder(potionName);
        builder.addEnableCondition(enableCondition);
        for (int i = 0; i < config.healthPercentageLeft.length; i++) {
            builder.addBound(config.healthPercentageLeft[i], config.debuffStrength[i]);
        }
        builder.register(slot);
    }

    private static void logError(String error, String potionName, EnumDebuffSlot slot) {
        String errorMsg = String
            .format("Invalid config entry for debuff %s at part %s: %s", potionName, slot.toString(), error);
        FirstAid.LOG.warn(errorMsg);
        debuffConfigErrors.add(errorMsg);
    }

    public static void finalizeRegistries() {
        FirstAidRegistryImpl.finish();
        DebuffBuilderFactoryImpl.verify();
    }
}
