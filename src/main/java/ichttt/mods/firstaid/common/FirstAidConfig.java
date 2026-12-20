package ichttt.mods.firstaid.common;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

public class FirstAidConfig {

    public static final String CATEGORY_GENERAL = Configuration.CATEGORY_GENERAL;
    public static final String CATEGORY_DAMAGE_SYSTEM = "damagesystem";
    public static final String CATEGORY_EXTERNAL_HEALING = "externalhealing";
    public static final String CATEGORY_DEBUFFS = "debuffs";
    public static final String CATEGORY_OVERLAY = "overlay";

    public static Configuration configuration;

    public static final DamageSystem damageSystem = new DamageSystem();
    public static final ExternalHealing externalHealing = new ExternalHealing();
    public static final Debuffs debuffs = new Debuffs();
    public static final Overlay overlay = new Overlay();

    public static boolean enableSoundSystem = true;
    public static boolean enableLowHealthHeartbeat = false;
    public static boolean scaleMaxHealth = false;
    public static boolean capMaxHealth = true;

    public static void synchronizeConfiguration(File configFile) {
        if (configuration == null) {
            configuration = new Configuration(configFile);
        }
        configuration.load();
        loadValues();
        if (configuration.hasChanged()) {
            configuration.save();
        }
    }

    public static void reloadConfiguration() {
        if (configuration == null) {
            return;
        }
        loadValues();
        if (configuration.hasChanged()) {
            configuration.save();
        }
    }

    private static void loadValues() {
        configuration.addCustomCategoryComment(
            CATEGORY_DAMAGE_SYSTEM,
            "Settings regarding the max health and lethality of the body parts. 2 = 1 heart");
        configuration.addCustomCategoryComment(
            CATEGORY_EXTERNAL_HEALING,
            "Settings regarding external healing systems (like vanilla potions, sleeping, or natural regeneration)");
        configuration
            .addCustomCategoryComment(CATEGORY_DEBUFFS, "Enable/Disable specific debuffs on specific body parts");
        configuration.addCustomCategoryComment(CATEGORY_OVERLAY, "Settings regarding the health overlay when ingame");

        // General
        enableSoundSystem = configuration.getBoolean(
            "enableSoundSystem",
            CATEGORY_GENERAL,
            true,
            "Set to true to enable the debuff sounds. Requires enableDebuffs to be true");
        enableLowHealthHeartbeat = configuration.getBoolean(
            "enableLowHealthHeartbeat",
            CATEGORY_GENERAL,
            false,
            "Set to true to play a continuous low-health heartbeat sound when HEAD or BODY is at or below 25% HP (off by default to match 1.11.2)");
        scaleMaxHealth = configuration.getBoolean(
            "scaleMaxHealth",
            CATEGORY_GENERAL,
            false,
            "If true, max health is scaled to your hearts, and the config entries get multiplied to match the max health");
        capMaxHealth = configuration.getBoolean(
            "capMaxHealth",
            CATEGORY_GENERAL,
            true,
            "If true, max health will be capped at 6 hearts and absorption at 2 hearts per limb. If false, the health cap will be much higher (64 hearts normal and 16 absorption)");

        // Damage System
        damageSystem.maxHealthHead = configuration
            .getInt("maxHealthHead", CATEGORY_DAMAGE_SYSTEM, 4, 2, 12, "Max health of the head (2 = 1 heart)");
        damageSystem.maxHealthLeftArm = configuration
            .getInt("maxHealthLeftArm", CATEGORY_DAMAGE_SYSTEM, 4, 2, 12, "Max health of the left arm (2 = 1 heart)");
        damageSystem.maxHealthLeftLeg = configuration
            .getInt("maxHealthLeftLeg", CATEGORY_DAMAGE_SYSTEM, 4, 2, 12, "Max health of the left leg (2 = 1 heart)");
        damageSystem.maxHealthLeftFoot = configuration
            .getInt("maxHealthLeftFoot", CATEGORY_DAMAGE_SYSTEM, 4, 2, 12, "Max health of the left foot (2 = 1 heart)");
        damageSystem.maxHealthBody = configuration
            .getInt("maxHealthBody", CATEGORY_DAMAGE_SYSTEM, 6, 2, 12, "Max health of the body (2 = 1 heart)");
        damageSystem.maxHealthRightArm = configuration
            .getInt("maxHealthRightArm", CATEGORY_DAMAGE_SYSTEM, 4, 2, 12, "Max health of the right arm (2 = 1 heart)");
        damageSystem.maxHealthRightLeg = configuration
            .getInt("maxHealthRightLeg", CATEGORY_DAMAGE_SYSTEM, 4, 2, 12, "Max health of the right leg (2 = 1 heart)");
        damageSystem.maxHealthRightFoot = configuration.getInt(
            "maxHealthRightFoot",
            CATEGORY_DAMAGE_SYSTEM,
            4,
            2,
            12,
            "Max health of the right foot (2 = 1 heart)");
        damageSystem.causeDeathHead = configuration.getBoolean(
            "causeDeathHead",
            CATEGORY_DAMAGE_SYSTEM,
            true,
            "True if the head dropping to 0 health causes death");
        damageSystem.causeDeathBody = configuration.getBoolean(
            "causeDeathBody",
            CATEGORY_DAMAGE_SYSTEM,
            true,
            "True if the body dropping to 0 health causes death");

        // External Healing
        externalHealing.allowNaturalRegeneration = configuration.getBoolean(
            "allowNaturalRegeneration",
            CATEGORY_EXTERNAL_HEALING,
            false,
            "Allow vanilla's natural regeneration. Requires allowOtherHealingItems to be true. WARNING: Sets gamerule naturalRegeneration internally.");
        externalHealing.allowOtherHealingItems = configuration.getBoolean(
            "allowOtherHealingItems",
            CATEGORY_EXTERNAL_HEALING,
            true,
            "If false, healing potions and other healing items will have no effect");
        externalHealing.sleepHealing = configuration.getFloat(
            "sleepHealing",
            CATEGORY_EXTERNAL_HEALING,
            1.0F,
            0.0F,
            20.0F,
            "The total amount of health that will be distributed to all body parts after sleeping (1 = half heart)");
        externalHealing.otherRegenMultiplier = configuration.getFloat(
            "otherRegenMultiplier",
            CATEGORY_EXTERNAL_HEALING,
            0.75F,
            0.0F,
            20.0F,
            "The value external regen will be multiplied with. Has no effect if allowOtherHealingItems is disabled");
        externalHealing.naturalRegenMultiplier = configuration.getFloat(
            "naturalRegenMultiplier",
            CATEGORY_EXTERNAL_HEALING,
            0.5F,
            0.0F,
            20.0F,
            "The value vanilla's natural regeneration will be multiplied with. Has no effect if allowNaturalRegeneration is disabled");

        // Debuffs
        debuffs.enableDebuffs = configuration
            .getBoolean("enableDebuffs", CATEGORY_DEBUFFS, true, "Master toggle for all body part debuffs");
        debuffs.head.blindness = configuration
            .getBoolean("headBlindness", CATEGORY_DEBUFFS, true, "Enable blindness debuff on head damage");
        debuffs.head.nausea = configuration
            .getBoolean("headNausea", CATEGORY_DEBUFFS, true, "Enable nausea debuff on head damage");
        debuffs.body.nausea = configuration
            .getBoolean("bodyNausea", CATEGORY_DEBUFFS, true, "Enable nausea debuff on body damage");
        debuffs.body.weakness = configuration
            .getBoolean("bodyWeakness", CATEGORY_DEBUFFS, true, "Enable weakness debuff on low body health");
        debuffs.arms.miningFatigue = configuration
            .getBoolean("armsMiningFatigue", CATEGORY_DEBUFFS, true, "Enable mining fatigue debuff on low arm health");
        debuffs.legsAndFeet.slowness = configuration
            .getBoolean("legsAndFeetSlowness", CATEGORY_DEBUFFS, true, "Enable slowness debuff on low leg/foot health");

        loadOnHitCondition(CATEGORY_DEBUFFS + ".head.blindness", debuffs.head.blindnessConditions);
        loadOnHitCondition(CATEGORY_DEBUFFS + ".head.nausea", debuffs.head.nauseaConditions);
        loadOnHitCondition(CATEGORY_DEBUFFS + ".body.nausea", debuffs.body.nauseaConditions);
        loadConstantCondition(CATEGORY_DEBUFFS + ".body.weakness", debuffs.body.weaknessConditions);
        loadConstantCondition(CATEGORY_DEBUFFS + ".arms.miningfatigue", debuffs.arms.miningFatigueConditions);
        loadConstantCondition(CATEGORY_DEBUFFS + ".legsandfeet.slowness", debuffs.legsAndFeet.slownessConditions);

        // Overlay
        overlay.showVanillaHealthBar = configuration.getBoolean(
            "showVanillaHealthBar",
            CATEGORY_OVERLAY,
            false,
            "True if the main health bar should be rendered (Will be average health)");
        overlay.showOverlay = configuration
            .getBoolean("showOverlay", CATEGORY_OVERLAY, true, "True if the overlay should be shown, false otherwise");
        overlay.displayHealthAsNumber = configuration.getBoolean(
            "displayHealthAsNumber",
            CATEGORY_OVERLAY,
            false,
            "If true the HUD will display the health as numbers instead of the normal icons");
        overlay.hudScale = configuration.getFloat(
            "hudScale",
            CATEGORY_OVERLAY,
            1.0F,
            0.2F,
            2.0F,
            "A scaling option for the HUD in addition to Minecraft's GUI scale");
        overlay.position = configuration.getInt(
            "position",
            CATEGORY_OVERLAY,
            0,
            0,
            3,
            "The relative point of the overlay. 0=top+left, 1=top+right, 2=bottom+left, 3=bottom+right");
        overlay.xOffset = configuration.getInt("xOffset", CATEGORY_OVERLAY, 0, -4096, 4096, "The offset on the x axis");
        overlay.yOffset = configuration.getInt("yOffset", CATEGORY_OVERLAY, 1, -4096, 4096, "The offset on the y axis");
        overlay.heartThreshold = configuration.getInt(
            "heartThreshold",
            CATEGORY_OVERLAY,
            8,
            0,
            128,
            "Max hearts displayed before switching to numeric mode");
    }

    private static void loadOnHitCondition(String category, Debuffs.ConditionOnHit condition) {
        double[] defaultTaken = toDoubleArray(condition.damageTaken);
        double[] loadedTaken = configuration.get(
            category,
            "damageTaken",
            defaultTaken,
            "How much damage the user must have taken for the debuff to apply at the mapped length. Must be sorted descending. 2 = 1 heart",
            0.0D,
            10.0D)
            .getDoubleList();
        condition.damageTaken = toFloatArray(loadedTaken);
        condition.debuffLength = configuration
            .get(
                category,
                "debuffLength",
                condition.debuffLength,
                "How long the debuff should stay in ticks. Matches the corresponding entry in damageTaken",
                0,
                Short.MAX_VALUE)
            .getIntList();
    }

    private static void loadConstantCondition(String category, Debuffs.ConditionConstant condition) {
        double[] defaultPercentages = toDoubleArray(condition.healthPercentageLeft);
        double[] loadedPercentages = configuration.get(
            category,
            "healthPercentageLeft",
            defaultPercentages,
            "How much health ratio the user must have left for the debuff to apply. Must be sorted ascending (0.0 to 1.0)",
            0.0D,
            1.0D)
            .getDoubleList();
        condition.healthPercentageLeft = toFloatArray(loadedPercentages);
        condition.debuffStrength = configuration.get(
            category,
            "debuffStrength",
            condition.debuffStrength,
            "How strong the potion effect should be (1 = level I). Matches the corresponding entry in healthPercentageLeft",
            0,
            Byte.MAX_VALUE)
            .getIntList();
    }

    private static double[] toDoubleArray(float[] values) {
        double[] result = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = values[i];
        }
        return result;
    }

    private static float[] toFloatArray(double[] values) {
        float[] result = new float[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = (float) values[i];
        }
        return result;
    }

    public static class DamageSystem {

        public int maxHealthHead = 4;
        public int maxHealthLeftArm = 4;
        public int maxHealthLeftLeg = 4;
        public int maxHealthLeftFoot = 4;
        public int maxHealthBody = 6;
        public int maxHealthRightArm = 4;
        public int maxHealthRightLeg = 4;
        public int maxHealthRightFoot = 4;
        public boolean causeDeathHead = true;
        public boolean causeDeathBody = true;
    }

    public static class ExternalHealing {

        public boolean allowNaturalRegeneration = false;
        public boolean allowOtherHealingItems = true;
        public float sleepHealing = 1.0F;
        public double otherRegenMultiplier = 0.75D;
        public double naturalRegenMultiplier = 0.5D;
    }

    public static class Overlay {

        public boolean showVanillaHealthBar = false;
        public boolean showOverlay = true;
        public boolean displayHealthAsNumber = false;
        public float hudScale = 1.0F;
        public int position = 0;
        public int xOffset = 0;
        public int yOffset = 1;
        public int heartThreshold = 8;
    }

    public static class Debuffs {

        public boolean enableDebuffs = true;
        public final Head head = new Head();
        public final Body body = new Body();
        public final Arms arms = new Arms();
        public final LegsAndFeet legsAndFeet = new LegsAndFeet();

        public static class Head {

            public boolean blindness = true;
            public final ConditionOnHit blindnessConditions = new ConditionOnHit(
                new float[] { 2F, 1F },
                new int[] { 8 * 20, 4 * 20 });

            public boolean nausea = true;
            public final ConditionOnHit nauseaConditions = new ConditionOnHit(
                new float[] { 3F, 2F },
                new int[] { 16 * 20, 12 * 20 });
        }

        public static class Body {

            public boolean nausea = true;
            public final ConditionOnHit nauseaConditions = new ConditionOnHit(
                new float[] { 4F, 2F },
                new int[] { 16 * 20, 8 * 20 });

            public boolean weakness = true;
            public final ConditionConstant weaknessConditions = new ConditionConstant(
                new float[] { 0.25F, 0.50F },
                new int[] { 2, 1 });
        }

        public static class Arms {

            public boolean miningFatigue = true;
            public final ConditionConstant miningFatigueConditions = new ConditionConstant(
                new float[] { 0.25F, 0.50F, 0.75F },
                new int[] { 3, 2, 1 });
        }

        public static class LegsAndFeet {

            public boolean slowness = true;
            public final ConditionConstant slownessConditions = new ConditionConstant(
                new float[] { 0.35F, 0.6F, 0.8F },
                new int[] { 3, 2, 1 });
        }

        public static class ConditionOnHit {

            public float[] damageTaken;
            public int[] debuffLength;

            public ConditionOnHit(float[] defaultTaken, int[] defaultLength) {
                this.damageTaken = defaultTaken;
                this.debuffLength = defaultLength;
            }
        }

        public static class ConditionConstant {

            public float[] healthPercentageLeft;
            public int[] debuffStrength;

            public ConditionConstant(float[] defaultPercentage, int[] defaultStrength) {
                this.healthPercentageLeft = defaultPercentage;
                this.debuffStrength = defaultStrength;
            }
        }
    }
}
