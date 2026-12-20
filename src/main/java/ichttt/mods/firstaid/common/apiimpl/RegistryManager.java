package ichttt.mods.firstaid.common.apiimpl;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import net.minecraft.util.DamageSource;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.FirstAidRegistry;
import ichttt.mods.firstaid.api.debuff.builder.DebuffBuilderFactory;
import ichttt.mods.firstaid.api.debuff.builder.IDebuffBuilder;
import ichttt.mods.firstaid.api.distribution.DamageDistributionBuilderFactory;
import ichttt.mods.firstaid.api.enums.EnumDebuffSlot;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.item.HealingItemApiHelper;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.distribution.DamageDistributionBuilderFactoryImpl;
import ichttt.mods.firstaid.common.damagesystem.PartHealer;
import ichttt.mods.firstaid.common.items.FirstAidItems;

public class RegistryManager {

    public static final String HEARTBEAT_SOUND = "firstaid:debuff.heartbeat";
    public static final List<String> debuffConfigErrors = new ArrayList<String>();

    public static void setupRegistries() {
        FirstAidRegistry.setImpl(FirstAidRegistryImpl.INSTANCE);
        DebuffBuilderFactory.setInstance(DebuffBuilderFactoryImpl.INSTANCE);
        DamageDistributionBuilderFactory.setInstance(DamageDistributionBuilderFactoryImpl.INSTANCE);
        HealingItemApiHelper.INSTANCE = HealingItemApiHelperImpl.INSTANCE;
    }

    public static void registerDefaults() {
        FirstAid.LOG.debug("Registering defaults registry values");
        FirstAidRegistry registry = FirstAidRegistry.getImpl();
        if (registry == null) {
            throw new IllegalStateException("The api deterministic instance is null!");
        }
        DamageDistributionBuilderFactory distFactory = DamageDistributionBuilderFactory.getInstance();

        // --- Healing types (only register if not already registered by ItemHealing constructor in preInit) ---
        if (FirstAidItems.BANDAGE != null
            && registry.getPartHealer(new net.minecraft.item.ItemStack(FirstAidItems.BANDAGE)) == null) {
            registry.registerHealingType(
                FirstAidItems.BANDAGE,
                stack -> new PartHealer(
                    getInternalHealing().bandage.secondsPerHeal * 20,
                    getInternalHealing().bandage.totalHeals,
                    stack),
                stack -> Integer.valueOf(getInternalHealing().bandage.applyTime));
        }
        if (FirstAidItems.PLASTER != null
            && registry.getPartHealer(new net.minecraft.item.ItemStack(FirstAidItems.PLASTER)) == null) {
            registry.registerHealingType(
                FirstAidItems.PLASTER,
                stack -> new PartHealer(
                    getInternalHealing().plaster.secondsPerHeal * 20,
                    getInternalHealing().plaster.totalHeals,
                    stack),
                stack -> Integer.valueOf(getInternalHealing().plaster.applyTime));
        }

        // --- Damage distributions ---
        distFactory.newStandardBuilder()
            .addDistributionLayer(EnumPlayerPart.ARMOR_SLOT_BOOTS, EnumPlayerPart.LEFT_FOOT, EnumPlayerPart.RIGHT_FOOT)
            .addDistributionLayer(EnumPlayerPart.ARMOR_SLOT_LEGGINGS, EnumPlayerPart.LEFT_LEG, EnumPlayerPart.RIGHT_LEG)
            .registerStatic(DamageSource.fall);

        distFactory.newStandardBuilder()
            .addDistributionLayer(EnumPlayerPart.ARMOR_SLOT_HELMET, EnumPlayerPart.HEAD)
            .registerStatic(DamageSource.anvil, DamageSource.fallingBlock);

        distFactory.newStandardBuilder()
            .addDistributionLayer(EnumPlayerPart.ARMOR_SLOT_HELMET, EnumPlayerPart.HEAD)
            .addDistributionLayer(
                EnumPlayerPart.ARMOR_SLOT_CHESTPLATE,
                EnumPlayerPart.LEFT_ARM,
                EnumPlayerPart.RIGHT_ARM)
            .ignoreOrder()
            .registerStatic("lightningBolt");

        distFactory.newRandomBuilder()
            .registerStatic(DamageSource.magic);

        if (FirstAidConfig.hardMode) {
            distFactory.newStandardBuilder()
                .addDistributionLayer(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, EnumPlayerPart.BODY)
                .disableNeighbourRestDistribution()
                .registerStatic(DamageSource.starve);

            distFactory.newStandardBuilder()
                .addDistributionLayer(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, EnumPlayerPart.BODY)
                .addDistributionLayer(EnumPlayerPart.ARMOR_SLOT_HELMET, EnumPlayerPart.HEAD)
                .ignoreOrder()
                .disableNeighbourRestDistribution()
                .registerStatic(DamageSource.drown);
        } else {
            distFactory.newRandomBuilder()
                .tryNoKill()
                .registerStatic(DamageSource.starve, DamageSource.drown);
        }

        distFactory.newRandomBuilder()
            .tryNoKill()
            .registerStatic(DamageSource.inWall);
        distFactory.newRandomBuilder()
            .tryNoKill()
            .registerStatic("suffocate");

        // Dynamic explosion distribution (1.12.2 EqualDamageDistribution, reductionMultiplier = 0.8F)
        distFactory.newEqualBuilder()
            .reductionMultiplier(0.8F)
            .registerDynamic(DamageSource::isExplosion);

        // Preserve 1.7.10 EnviroMine / survival mod damage source mappings
        distFactory.newStandardBuilder()
            .addDistributionLayer(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, EnumPlayerPart.BODY)
            .addDistributionLayer(EnumPlayerPart.ARMOR_SLOT_HELMET, EnumPlayerPart.HEAD)
            .registerStatic("dehydration", "thirst", "heatstroke", "hypothermia", "frostbite");

        // --- Debuffs ---
        loadAllDebuffs();
    }

    private static FirstAidConfig.InternalHealing getInternalHealing() {
        return FirstAid.activeInternalHealingConfig != null ? FirstAid.activeInternalHealingConfig
            : FirstAidConfig.internalHealing;
    }

    private static void loadAllDebuffs() {
        debuffConfigErrors.clear();
        DebuffBuilderFactory factory = DebuffBuilderFactory.getInstance();
        if (factory == null) {
            throw new IllegalStateException("DebuffBuilderFactory not initialized!");
        }

        // HEAD: blindness & nausea (on hit)
        loadOnHitDebuff(
            factory,
            "blindness",
            FirstAidConfig.debuffs.head.blindnessConditions,
            () -> FirstAidConfig.debuffs.enableDebuffs && FirstAidConfig.debuffs.head.blindness,
            EnumDebuffSlot.HEAD,
            HEARTBEAT_SOUND);
        loadOnHitDebuff(
            factory,
            "nausea",
            FirstAidConfig.debuffs.head.nauseaConditions,
            () -> FirstAidConfig.debuffs.enableDebuffs && FirstAidConfig.debuffs.head.nausea,
            EnumDebuffSlot.HEAD,
            null);

        // BODY: nausea (on hit) & weakness (constant)
        loadOnHitDebuff(
            factory,
            "nausea",
            FirstAidConfig.debuffs.body.nauseaConditions,
            () -> FirstAidConfig.debuffs.enableDebuffs && FirstAidConfig.debuffs.body.nausea,
            EnumDebuffSlot.BODY,
            null);
        loadConstantDebuff(
            factory,
            "weakness",
            FirstAidConfig.debuffs.body.weaknessConditions,
            () -> FirstAidConfig.debuffs.enableDebuffs && FirstAidConfig.debuffs.body.weakness,
            EnumDebuffSlot.BODY);

        // ARMS: mining_fatigue (constant, shared)
        loadConstantDebuff(
            factory,
            "mining_fatigue",
            FirstAidConfig.debuffs.arms.miningFatigueConditions,
            () -> FirstAidConfig.debuffs.enableDebuffs && FirstAidConfig.debuffs.arms.miningFatigue,
            EnumDebuffSlot.ARMS);

        // LEGS_AND_FEET: slowness (constant, shared)
        loadConstantDebuff(
            factory,
            "slowness",
            FirstAidConfig.debuffs.legsAndFeet.slownessConditions,
            () -> FirstAidConfig.debuffs.enableDebuffs && FirstAidConfig.debuffs.legsAndFeet.slowness,
            EnumDebuffSlot.LEGS_AND_FEET);
    }

    private static void loadOnHitDebuff(DebuffBuilderFactory factory, String potionName,
        FirstAidConfig.Debuffs.ConditionOnHit config, BooleanSupplier isEnabled, EnumDebuffSlot slot,
        String soundName) {
        if (config.damageTaken.length != config.debuffLength.length) {
            logError(
                "The fields to break in are not the same length for on-hit debuff " + potionName + " on " + slot,
                slot);
            return;
        }
        if (config.damageTaken.length == 0) {
            logError("Empty condition array for on-hit debuff " + potionName + " on " + slot, slot);
            return;
        }
        IDebuffBuilder builder = factory.newOnHitDebuffBuilder(potionName)
            .addEnableCondition(isEnabled);
        if (soundName != null) {
            builder.addSoundEffect(soundName);
        }
        float prev = Float.MAX_VALUE;
        for (int i = 0; i < config.damageTaken.length; i++) {
            float dmg = config.damageTaken[i];
            if (dmg > prev) {
                logError(
                    "damageTaken must be sorted descending for " + potionName + " on " + slot + " (entry " + i + ")",
                    slot);
                return;
            }
            prev = dmg;
            builder.addBound(dmg, config.debuffLength[i]);
        }
        builder.register(slot);
    }

    private static void loadConstantDebuff(DebuffBuilderFactory factory, String potionName,
        FirstAidConfig.Debuffs.ConditionConstant config, BooleanSupplier isEnabled, EnumDebuffSlot slot) {
        if (config.healthPercentageLeft.length != config.debuffStrength.length) {
            logError(
                "The fields to break in are not the same length for constant debuff " + potionName + " on " + slot,
                slot);
            return;
        }
        if (config.healthPercentageLeft.length == 0) {
            logError("Empty condition array for constant debuff " + potionName + " on " + slot, slot);
            return;
        }
        IDebuffBuilder builder = factory.newConstantDebuffBuilder(potionName)
            .addEnableCondition(isEnabled);
        float prev = -1F;
        for (int i = 0; i < config.healthPercentageLeft.length; i++) {
            float ratio = config.healthPercentageLeft[i];
            if (ratio < prev) {
                logError(
                    "healthPercentageLeft must be sorted ascending for " + potionName
                        + " on "
                        + slot
                        + " (entry "
                        + i
                        + ")",
                    slot);
                return;
            }
            prev = ratio;
            builder.addBound(ratio, config.debuffStrength[i]);
        }
        builder.register(slot);
    }

    private static void logError(String errorMsg, EnumDebuffSlot slot) {
        String error = String.format("Invalid config entry for debuff %s: %s", slot.toString(), errorMsg);
        FirstAid.LOG.warn(error);
        debuffConfigErrors.add(error);
    }

    public static void finalizeRegistries() {
        FirstAidRegistryImpl.finish();
        DebuffBuilderFactoryImpl.verify();
    }
}
