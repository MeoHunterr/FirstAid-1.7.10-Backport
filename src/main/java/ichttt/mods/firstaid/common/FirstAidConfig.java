package ichttt.mods.firstaid.common;

import java.io.File;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

public class FirstAidConfig {

    public static final String CATEGORY_GENERAL = Configuration.CATEGORY_GENERAL;
    public static final String CATEGORY_DAMAGE_SYSTEM = "damagesystem";
    public static final String CATEGORY_INTERNAL_HEALING = "internalhealing";
    public static final String CATEGORY_EXTERNAL_HEALING = "externalhealing";
    public static final String CATEGORY_LOCATIONAL_ARMOR = "locationalarmor";
    public static final String CATEGORY_ENCHANTMENT_HANDLING = "enchantmenthandling";
    public static final String CATEGORY_DEBUFFS = "debuffs";
    public static final String CATEGORY_OVERLAY = "overlay";

    public static Configuration configuration;

    public static final DamageSystem damageSystem = new DamageSystem();
    public static final InternalHealing internalHealing = new InternalHealing();
    public static final ExternalHealing externalHealing = new ExternalHealing();
    public static final LocationalArmor locationalArmor = new LocationalArmor();
    public static final EnchantmentHandling enchantmentHandling = new EnchantmentHandling();
    public static final Debuffs debuffs = new Debuffs();
    public static final Overlay overlay = new Overlay();

    public static boolean enableSoundSystem = true;
    public static boolean enableLowHealthHeartbeat = false;
    public static boolean scaleMaxHealth = false;
    public static boolean capMaxHealth = true;
    public static boolean watchSetHealth = true;
    public static boolean hardMode = false;
    public static VanillaHealthCalculationMode vanillaHealthCalculation = VanillaHealthCalculationMode.AVERAGE_ALL;
    public static boolean useFriendlyRandomDistribution = false;
    public static boolean debug = false;
    public static int morphinePotionId = -1;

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
        configuration.setCategoryComment(
            CATEGORY_DAMAGE_SYSTEM,
            "Settings regarding the max health and lethality of the body parts. 2 = 1 heart");
        configuration.setCategoryLanguageKey(CATEGORY_DAMAGE_SYSTEM, "firstaid.config.damagesystem");

        configuration.setCategoryComment(
            CATEGORY_INTERNAL_HEALING,
            "Settings regarding the internal healing system (bandage and plaster)");
        configuration.setCategoryLanguageKey(CATEGORY_INTERNAL_HEALING, "firstaid.config.internalhealing");

        configuration.setCategoryComment(
            CATEGORY_EXTERNAL_HEALING,
            "Settings regarding external healing systems (like vanilla potions, sleeping, or natural regeneration)");
        configuration.setCategoryLanguageKey(CATEGORY_EXTERNAL_HEALING, "firstaid.config.externalhealing");

        configuration
            .setCategoryComment(CATEGORY_LOCATIONAL_ARMOR, "Specify how the locational armor values are calculated");
        configuration.setCategoryLanguageKey(CATEGORY_LOCATIONAL_ARMOR, "firstaid.config.locationalarmor");

        configuration
            .setCategoryComment(CATEGORY_ENCHANTMENT_HANDLING, "Specify how armor enchantments are calculated");
        configuration.setCategoryLanguageKey(CATEGORY_ENCHANTMENT_HANDLING, "firstaid.config.enchantmenthandling");

        configuration.setCategoryComment(CATEGORY_DEBUFFS, "Enable/Disable specific debuffs on specific body parts");
        configuration.setCategoryLanguageKey(CATEGORY_DEBUFFS, "firstaid.config.debuffs");

        configuration.setCategoryComment(CATEGORY_OVERLAY, "Settings regarding the health overlay when ingame");
        configuration.setCategoryLanguageKey(CATEGORY_OVERLAY, "firstaid.config.overlay");

        // General
        enableSoundSystem = getBoolean(
            "enableSoundSystem",
            CATEGORY_GENERAL,
            true,
            "Set to true to enable the debuff sounds. Requires enableDebuffs to be true",
            "firstaid.config.enablesoundsystem");
        enableLowHealthHeartbeat = getBoolean(
            "enableLowHealthHeartbeat",
            CATEGORY_GENERAL,
            false,
            "Set to true to play a continuous low-health heartbeat sound when HEAD or BODY is at or below 25% HP (off by default)",
            "firstaid.config.enablelowhealthheartbeat");
        scaleMaxHealth = getBoolean(
            "scaleMaxHealth",
            CATEGORY_GENERAL,
            false,
            "If true, max health is scaled to your hearts, and the config entries get multiplied to match the max health",
            "firstaid.config.scalemaxhealth",
            true);
        capMaxHealth = getBoolean(
            "capMaxHealth",
            CATEGORY_GENERAL,
            true,
            "If true, max health will be capped at 6 hearts and absorption at 2 hearts per limb. If false, the health cap will be much higher (64 hearts normal and 16 absorption)",
            "firstaid.config.capmaxhealth",
            true);
        watchSetHealth = getBoolean(
            "watchSetHealth",
            CATEGORY_GENERAL,
            true,
            "If true, usages of setHealth from other mods will be captured on the server",
            "firstaid.config.sethealth");
        hardMode = getBoolean(
            "hardMode",
            CATEGORY_GENERAL,
            false,
            "If true, starving damages only the body and drowning damages body and head instead of spreading across non-critical limbs",
            "firstaid.config.hardmode",
            true);
        vanillaHealthCalculation = getEnum(
            "vanillaHealthCalculation",
            CATEGORY_GENERAL,
            VanillaHealthCalculationMode.AVERAGE_ALL,
            VanillaHealthCalculationMode.class,
            "Specifies how the vanilla health is calculated",
            "firstaid.config.vanillahealthcalculation",
            true);
        useFriendlyRandomDistribution = getBoolean(
            "useFriendlyRandomDistribution",
            CATEGORY_GENERAL,
            false,
            "If true, default random damage tries not to kill critical parts if other limbs still have health",
            "firstaid.config.usefriendlyrandomdistribution");
        debug = getBoolean(
            "debug",
            CATEGORY_GENERAL,
            false,
            "Enabled additional debug logs - may degrade performance",
            "firstaid.config.debug",
            true);
        morphinePotionId = getInt(
            "morphinePotionId",
            CATEGORY_GENERAL,
            -1,
            -1,
            127,
            "Potion ID for Morphine (-1 = auto-allocate free ID in 24..127)",
            "firstaid.config.morphinepotionid",
            true);

        // Damage System
        damageSystem.maxHealthHead = getInt(
            "maxHealthHead",
            CATEGORY_DAMAGE_SYSTEM,
            4,
            2,
            12,
            "Max health of the head (2 = 1 heart)",
            "firstaid.config.maxhealthhead");
        damageSystem.maxHealthLeftArm = getInt(
            "maxHealthLeftArm",
            CATEGORY_DAMAGE_SYSTEM,
            4,
            2,
            12,
            "Max health of the left arm (2 = 1 heart)",
            "firstaid.config.maxhealthleftarm");
        damageSystem.maxHealthLeftLeg = getInt(
            "maxHealthLeftLeg",
            CATEGORY_DAMAGE_SYSTEM,
            4,
            2,
            12,
            "Max health of the left leg (2 = 1 heart)",
            "firstaid.config.maxhealthleftleg");
        damageSystem.maxHealthLeftFoot = getInt(
            "maxHealthLeftFoot",
            CATEGORY_DAMAGE_SYSTEM,
            4,
            2,
            12,
            "Max health of the left foot (2 = 1 heart)",
            "firstaid.config.maxhealthleftfoot");
        damageSystem.maxHealthBody = getInt(
            "maxHealthBody",
            CATEGORY_DAMAGE_SYSTEM,
            6,
            2,
            12,
            "Max health of the body (2 = 1 heart)",
            "firstaid.config.maxhealthbody");
        damageSystem.maxHealthRightArm = getInt(
            "maxHealthRightArm",
            CATEGORY_DAMAGE_SYSTEM,
            4,
            2,
            12,
            "Max health of the right arm (2 = 1 heart)",
            "firstaid.config.maxhealthrightarm");
        damageSystem.maxHealthRightLeg = getInt(
            "maxHealthRightLeg",
            CATEGORY_DAMAGE_SYSTEM,
            4,
            2,
            12,
            "Max health of the right leg (2 = 1 heart)",
            "firstaid.config.maxhealthrightleg");
        damageSystem.maxHealthRightFoot = getInt(
            "maxHealthRightFoot",
            CATEGORY_DAMAGE_SYSTEM,
            4,
            2,
            12,
            "Max health of the right foot (2 = 1 heart)",
            "firstaid.config.maxhealthrightfoot");
        damageSystem.causeDeathHead = getBoolean(
            "causeDeathHead",
            CATEGORY_DAMAGE_SYSTEM,
            true,
            "True if the head dropping to 0 health causes death",
            "firstaid.config.causedeathhead");
        damageSystem.causeDeathBody = getBoolean(
            "causeDeathBody",
            CATEGORY_DAMAGE_SYSTEM,
            true,
            "True if the body dropping to 0 health causes death",
            "firstaid.config.causedeathbody");

        // Internal Healing
        String bandageCat = CATEGORY_INTERNAL_HEALING + ".bandage";
        configuration.setCategoryLanguageKey(bandageCat, "firstaid.config.bandage");
        internalHealing.bandage.totalHeals = getInt(
            "totalHeals",
            bandageCat,
            4,
            1,
            Byte.MAX_VALUE,
            "The total heals this item does when applied. 1 heal = half a heart",
            "firstaid.config.totalheals");
        internalHealing.bandage.secondsPerHeal = getInt(
            "secondsPerHeal",
            bandageCat,
            18,
            1,
            Short.MAX_VALUE,
            "The time it takes for a single heal to trigger",
            "firstaid.config.secondsperheal");
        internalHealing.bandage.applyTime = getInt(
            "applyTime",
            bandageCat,
            2500,
            0,
            16000,
            "The time it takes in the GUI to apply the item in milliseconds",
            "firstaid.config.applytime");

        String plasterCat = CATEGORY_INTERNAL_HEALING + ".plaster";
        configuration.setCategoryLanguageKey(plasterCat, "firstaid.config.plaster");
        internalHealing.plaster.totalHeals = getInt(
            "totalHeals",
            plasterCat,
            2,
            1,
            Byte.MAX_VALUE,
            "The total heals this item does when applied. 1 heal = half a heart",
            "firstaid.config.totalheals");
        internalHealing.plaster.secondsPerHeal = getInt(
            "secondsPerHeal",
            plasterCat,
            22,
            1,
            Short.MAX_VALUE,
            "The time it takes for a single heal to trigger",
            "firstaid.config.secondsperheal");
        internalHealing.plaster.applyTime = getInt(
            "applyTime",
            plasterCat,
            3000,
            0,
            16000,
            "The time it takes in the GUI to apply the item in milliseconds",
            "firstaid.config.applytime");

        // External Healing
        externalHealing.allowNaturalRegeneration = getBoolean(
            "allowNaturalRegeneration",
            CATEGORY_EXTERNAL_HEALING,
            false,
            "Allow vanilla's natural regeneration. Requires allowOtherHealingItems to be true. WARNING: Sets gamerule naturalRegeneration internally.",
            "firstaid.config.allownaturalregeneration");
        externalHealing.allowOtherHealingItems = getBoolean(
            "allowOtherHealingItems",
            CATEGORY_EXTERNAL_HEALING,
            true,
            "If false, healing potions and other healing items will have no effect",
            "firstaid.config.allowotherhealingitems");
        externalHealing.sleepHealPercentage = getDouble(
            "sleepHealPercentage",
            CATEGORY_EXTERNAL_HEALING,
            0.07D,
            0.0D,
            1.0D,
            "Specifies how much percent of the max health should be restored when sleeping",
            "firstaid.config.sleephealpercentage");
        externalHealing.otherRegenMultiplier = getDouble(
            "otherRegenMultiplier",
            CATEGORY_EXTERNAL_HEALING,
            0.75D,
            0.0D,
            20.0D,
            "The value external regen will be multiplied with. Has no effect if allowOtherHealingItems is disabled",
            "firstaid.config.otherregenmultiplier");
        externalHealing.naturalRegenMultiplier = getDouble(
            "naturalRegenMultiplier",
            CATEGORY_EXTERNAL_HEALING,
            0.5D,
            0.0D,
            20.0D,
            "The value vanilla's natural regeneration will be multiplied with. Has no effect if allowNaturalRegeneration is disabled",
            "firstaid.config.naturalregenmultiplier");
        externalHealing.resistanceReductionPercentPerLevel = getInt(
            "resistanceReductionPercentPerLevel",
            CATEGORY_EXTERNAL_HEALING,
            20,
            1,
            40,
            "Specifies the percentage of damage reduced per level of the Resistance potion effect (vanilla: 20)",
            "firstaid.config.resistancereductionpercentperlevel");

        // Locational Armor
        configuration.setCategoryRequiresWorldRestart(CATEGORY_DAMAGE_SYSTEM, true);
        configuration.setCategoryRequiresWorldRestart(CATEGORY_INTERNAL_HEALING, true);
        configuration.setCategoryRequiresWorldRestart(CATEGORY_EXTERNAL_HEALING, true);
        configuration.setCategoryRequiresWorldRestart(CATEGORY_LOCATIONAL_ARMOR, true);
        configuration.setCategoryRequiresWorldRestart(CATEGORY_ENCHANTMENT_HANDLING, true);
        configuration.setCategoryRequiresMcRestart(CATEGORY_DEBUFFS, true);

        locationalArmor.headArmorMultiplier = getDouble(
            "headArmorMultiplier",
            CATEGORY_LOCATIONAL_ARMOR,
            6.0D,
            1.0D,
            16.0D,
            "Armor multiplier for head",
            "firstaid.config.headarmormultiplier");
        locationalArmor.headArmorOffset = getDouble(
            "headArmorOffset",
            CATEGORY_LOCATIONAL_ARMOR,
            1.0D,
            0.0D,
            4.0D,
            "Armor offset for head",
            "firstaid.config.headarmoroffset");
        locationalArmor.chestArmorMultiplier = getDouble(
            "chestArmorMultiplier",
            CATEGORY_LOCATIONAL_ARMOR,
            2.5D,
            1.0D,
            16.0D,
            "Armor multiplier for chest",
            "firstaid.config.chestarmormultiplier");
        locationalArmor.chestArmorOffset = getDouble(
            "chestArmorOffset",
            CATEGORY_LOCATIONAL_ARMOR,
            0.0D,
            0.0D,
            4.0D,
            "Armor offset for chest",
            "firstaid.config.chestarmoroffset");
        locationalArmor.legsArmorMultiplier = getDouble(
            "legsArmorMultiplier",
            CATEGORY_LOCATIONAL_ARMOR,
            3.0D,
            1.0D,
            16.0D,
            "Armor multiplier for legs",
            "firstaid.config.legsarmormultiplier");
        locationalArmor.legsArmorOffset = getDouble(
            "legsArmorOffset",
            CATEGORY_LOCATIONAL_ARMOR,
            0.0D,
            0.0D,
            4.0D,
            "Armor offset for legs",
            "firstaid.config.legsarmoroffset");
        locationalArmor.feetArmorMultiplier = getDouble(
            "feetArmorMultiplier",
            CATEGORY_LOCATIONAL_ARMOR,
            6.0D,
            1.0D,
            16.0D,
            "Armor multiplier for feet",
            "firstaid.config.feetarmormultiplier");
        locationalArmor.feetArmorOffset = getDouble(
            "feetArmorOffset",
            CATEGORY_LOCATIONAL_ARMOR,
            0.0D,
            0.0D,
            4.0D,
            "Armor offset for feet",
            "firstaid.config.feetarmoroffset");

        // Enchantment Handling
        enchantmentHandling.armorEnchantmentMode = getEnum(
            "armorEnchantmentMode",
            CATEGORY_ENCHANTMENT_HANDLING,
            ArmorEnchantmentMode.LOCAL_ENCHANTMENTS,
            ArmorEnchantmentMode.class,
            "Specifies whether armor enchantments are calculated locally on the hit slot or globally like vanilla",
            "firstaid.config.armorenchantmentmode",
            true);
        enchantmentHandling.enchantmentMultiplier = getInt(
            "enchantmentMultiplier",
            CATEGORY_ENCHANTMENT_HANDLING,
            4,
            1,
            4,
            "Multiplier for local armor enchantment protection values",
            "firstaid.config.enchantmentmultiplier");
        Property overrideLocProp = configuration.get(
            CATEGORY_ENCHANTMENT_HANDLING,
            "overrideResourceLocations",
            new String[] { "minecraft:feather_falling" },
            "Enchantment names or IDs with custom local multipliers (e.g. minecraft:feather_falling or enchantment.protect.fall)");
        overrideLocProp.setLanguageKey("firstaid.config.overrideresourcelocations");
        enchantmentHandling.overrideEntries.resourceLocation = overrideLocProp.getStringList();
        Property overrideMultProp = configuration.get(
            CATEGORY_ENCHANTMENT_HANDLING,
            "overrideMultipliers",
            new int[] { 1 },
            "Custom multiplier values matching overrideResourceLocations",
            1,
            4);
        overrideMultProp.setLanguageKey("firstaid.config.overridemultipliers");
        enchantmentHandling.overrideEntries.multiplierOverride = clampIntArray(overrideMultProp.getIntList(), 1, 4);

        // Debuffs
        debuffs.enableDebuffs = getBoolean(
            "enableDebuffs",
            CATEGORY_DEBUFFS,
            true,
            "Master toggle for all body part debuffs",
            "firstaid.config.enabledebuffs");
        debuffs.head.blindness = getBoolean(
            "headBlindness",
            CATEGORY_DEBUFFS,
            true,
            "Enable blindness debuff on head damage",
            "firstaid.config.headblindness");
        debuffs.head.nausea = getBoolean(
            "headNausea",
            CATEGORY_DEBUFFS,
            true,
            "Enable nausea debuff on head damage",
            "firstaid.config.headnausea");
        debuffs.body.nausea = getBoolean(
            "bodyNausea",
            CATEGORY_DEBUFFS,
            true,
            "Enable nausea debuff on body damage",
            "firstaid.config.bodynausea");
        debuffs.body.weakness = getBoolean(
            "bodyWeakness",
            CATEGORY_DEBUFFS,
            true,
            "Enable weakness debuff on low body health",
            "firstaid.config.bodyweakness");
        debuffs.arms.miningFatigue = getBoolean(
            "armsMiningFatigue",
            CATEGORY_DEBUFFS,
            true,
            "Enable mining fatigue debuff on low arm health",
            "firstaid.config.armsminingfatigue");
        debuffs.legsAndFeet.slowness = getBoolean(
            "legsAndFeetSlowness",
            CATEGORY_DEBUFFS,
            true,
            "Enable slowness debuff on low leg/foot health",
            "firstaid.config.legsandfeetslowness");

        configuration.setCategoryLanguageKey(CATEGORY_DEBUFFS + ".head", "firstaid.config.debuffs.head");
        configuration.setCategoryLanguageKey(CATEGORY_DEBUFFS + ".body", "firstaid.config.debuffs.body");
        configuration.setCategoryLanguageKey(CATEGORY_DEBUFFS + ".arms", "firstaid.config.debuffs.arms");
        configuration.setCategoryLanguageKey(CATEGORY_DEBUFFS + ".legsandfeet", "firstaid.config.debuffs.legsandfeet");
        configuration
            .setCategoryLanguageKey(CATEGORY_DEBUFFS + ".head.blindness", "firstaid.config.debuffs.head.blindness");
        configuration.setCategoryLanguageKey(CATEGORY_DEBUFFS + ".head.nausea", "firstaid.config.debuffs.head.nausea");
        configuration.setCategoryLanguageKey(CATEGORY_DEBUFFS + ".body.nausea", "firstaid.config.debuffs.body.nausea");
        configuration
            .setCategoryLanguageKey(CATEGORY_DEBUFFS + ".body.weakness", "firstaid.config.debuffs.body.weakness");
        configuration.setCategoryLanguageKey(
            CATEGORY_DEBUFFS + ".arms.miningfatigue",
            "firstaid.config.debuffs.arms.miningfatigue");
        configuration.setCategoryLanguageKey(
            CATEGORY_DEBUFFS + ".legsandfeet.slowness",
            "firstaid.config.debuffs.legsandfeet.slowness");

        loadOnHitCondition(
            CATEGORY_DEBUFFS + ".head.blindness",
            debuffs.head.blindnessConditions,
            new double[] { 2.0D, 1.0D },
            new int[] { 8 * 20, 4 * 20 });
        loadOnHitCondition(
            CATEGORY_DEBUFFS + ".head.nausea",
            debuffs.head.nauseaConditions,
            new double[] { 3.0D, 2.0D },
            new int[] { 16 * 20, 12 * 20 });
        loadOnHitCondition(
            CATEGORY_DEBUFFS + ".body.nausea",
            debuffs.body.nauseaConditions,
            new double[] { 4.0D, 2.0D },
            new int[] { 16 * 20, 8 * 20 });
        loadConstantCondition(
            CATEGORY_DEBUFFS + ".body.weakness",
            debuffs.body.weaknessConditions,
            new double[] { 0.25D, 0.50D },
            new int[] { 2, 1 });
        loadConstantCondition(
            CATEGORY_DEBUFFS + ".arms.miningfatigue",
            debuffs.arms.miningFatigueConditions,
            new double[] { 0.25D, 0.50D, 0.75D },
            new int[] { 3, 2, 1 });
        loadConstantCondition(
            CATEGORY_DEBUFFS + ".legsandfeet.slowness",
            debuffs.legsAndFeet.slownessConditions,
            new double[] { 0.35D, 0.60D, 0.80D },
            new int[] { 3, 2, 1 });

        // Overlay
        overlay.vanillaHealthBarMode = getEnum(
            "vanillaHealthBarMode",
            CATEGORY_OVERLAY,
            Overlay.VanillaHealthbarMode.HIDE,
            Overlay.VanillaHealthbarMode.class,
            "Controls whether the vanilla health bar is hidden, normal, or highlights the lowest critical limb",
            "firstaid.config.vanillahealthbarmode");
        overlay.overlayMode = getEnum(
            "overlayMode",
            CATEGORY_OVERLAY,
            Overlay.OverlayMode.PLAYER_MODEL,
            Overlay.OverlayMode.class,
            "Selects the HUD overlay style",
            "firstaid.config.overlaymode");
        overlay.pos = getEnum(
            "position",
            CATEGORY_OVERLAY,
            Overlay.Position.TOP_LEFT,
            Overlay.Position.class,
            "The relative point of the overlay",
            "firstaid.config.position");
        overlay.displayMode.visibleDurationTicks = getInt(
            "visibleDurationTicks",
            CATEGORY_OVERLAY,
            -1,
            -1,
            600,
            "Specifies how many ticks the overlay stays visible after health changes (-1 = always visible)",
            "firstaid.config.visibledurationticks");
        overlay.displayMode.flash = getBoolean(
            "flash",
            CATEGORY_OVERLAY,
            true,
            "If true, the PLAYER_MODEL overlay flashes briefly on health change",
            "firstaid.config.flash");
        overlay.alpha = getInt(
            "alpha",
            CATEGORY_OVERLAY,
            50,
            0,
            200,
            "Determines the transparency of the overlay (0 = opaque, 200 = max transparency)",
            "firstaid.config.alpha");
        overlay.xOffset = getInt(
            "xOffset",
            CATEGORY_OVERLAY,
            0,
            -4096,
            4096,
            "The offset on the x axis",
            "firstaid.config.xoffset");
        overlay.yOffset = getInt(
            "yOffset",
            CATEGORY_OVERLAY,
            1,
            -4096,
            4096,
            "The offset on the y axis",
            "firstaid.config.yoffset");
        overlay.armorTooltipMode = getEnum(
            "armorTooltipMode",
            CATEGORY_OVERLAY,
            Overlay.TooltipMode.REPLACE,
            Overlay.TooltipMode.class,
            "Specifies how locational armor tooltips are displayed",
            "firstaid.config.armortooltipmode");
        overlay.enableEasterEggs = getBoolean(
            "enableEasterEggs",
            CATEGORY_OVERLAY,
            true,
            "Disables or enables visual easter eggs on special dates",
            "firstaid.config.enableeastereggs");
    }

    private static boolean getBoolean(String name, String category, boolean defaultValue, String comment,
        String langKey) {
        return getBoolean(name, category, defaultValue, comment, langKey, false);
    }

    private static boolean getBoolean(String name, String category, boolean defaultValue, String comment,
        String langKey, boolean requiresWorldRestart) {
        Property prop = configuration.get(category, name, defaultValue, comment);
        prop.setLanguageKey(langKey);
        if (requiresWorldRestart) {
            prop.setRequiresWorldRestart(true);
        }
        return prop.getBoolean(defaultValue);
    }

    private static int getInt(String name, String category, int defaultValue, int min, int max, String comment,
        String langKey) {
        return getInt(name, category, defaultValue, min, max, comment, langKey, false);
    }

    private static int getInt(String name, String category, int defaultValue, int min, int max, String comment,
        String langKey, boolean requiresMcRestart) {
        Property prop = configuration.get(category, name, defaultValue, comment, min, max);
        prop.setLanguageKey(langKey);
        if (requiresMcRestart) {
            prop.setRequiresMcRestart(true);
        }
        int val = prop.getInt(defaultValue);
        return Math.max(min, Math.min(max, val));
    }

    private static double getDouble(String name, String category, double defaultValue, double min, double max,
        String comment, String langKey) {
        Property prop = configuration.get(category, name, defaultValue, comment, min, max);
        prop.setLanguageKey(langKey);
        double val = prop.getDouble(defaultValue);
        return Math.max(min, Math.min(max, val));
    }

    private static <E extends Enum<E>> E getEnum(String name, String category, E defaultValue, Class<E> enumClass,
        String comment, String langKey) {
        return getEnum(name, category, defaultValue, enumClass, comment, langKey, false);
    }

    private static <E extends Enum<E>> E getEnum(String name, String category, E defaultValue, Class<E> enumClass,
        String comment, String langKey, boolean requiresWorldRestart) {
        E[] constants = enumClass.getEnumConstants();
        String[] validValues = new String[constants.length];
        for (int i = 0; i < constants.length; i++) {
            validValues[i] = constants[i].name();
        }
        Property prop = configuration.get(category, name, defaultValue.name(), comment, validValues);
        prop.setLanguageKey(langKey);
        if (requiresWorldRestart) {
            prop.setRequiresWorldRestart(true);
        }
        return parseEnum(prop.getString(), enumClass, defaultValue);
    }

    private static double clampDouble(double val, double min, double max) {
        return Math.max(min, Math.min(max, val));
    }

    private static int[] clampIntArray(int[] values, int min, int max) {
        int[] result = new int[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = Math.max(min, Math.min(max, values[i]));
        }
        return result;
    }

    private static float[] toClampedFloatArray(double[] values, double min, double max) {
        float[] result = new float[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = (float) clampDouble(values[i], min, max);
        }
        return result;
    }

    public static <E extends Enum<E>> E parseEnum(String value, Class<E> enumClass, E fallback) {
        if (value == null) {
            return fallback;
        }
        String trimmed = value.trim();
        for (E constant : enumClass.getEnumConstants()) {
            if (constant.name()
                .equalsIgnoreCase(trimmed)) {
                return constant;
            }
        }
        return fallback;
    }

    private static void loadOnHitCondition(String category, Debuffs.ConditionOnHit condition, double[] defaultTaken,
        int[] defaultLengths) {
        Property takenProp = configuration.get(
            category,
            "damageTaken",
            defaultTaken,
            "How much damage the user must have taken for the debuff to apply at the mapped length. Must be sorted descending. 2 = 1 heart",
            0.0D,
            10.0D);
        takenProp.setLanguageKey("firstaid.config.damagetaken");
        takenProp.setRequiresMcRestart(true);
        condition.damageTaken = toClampedFloatArray(takenProp.getDoubleList(), 0.0D, 10.0D);

        Property lengthProp = configuration.get(
            category,
            "debuffLength",
            defaultLengths,
            "How long the debuff should stay in ticks. Matches the corresponding entry in damageTaken",
            0,
            Short.MAX_VALUE);
        lengthProp.setLanguageKey("firstaid.config.debufflength");
        lengthProp.setRequiresMcRestart(true);
        condition.debuffLength = clampIntArray(lengthProp.getIntList(), 0, Short.MAX_VALUE);
    }

    private static void loadConstantCondition(String category, Debuffs.ConditionConstant condition,
        double[] defaultPercentages, int[] defaultStrengths) {
        Property pctProp = configuration.get(
            category,
            "healthPercentageLeft",
            defaultPercentages,
            "How much health ratio the user must have left for the debuff to apply. Must be sorted ascending (0.0 to 1.0)",
            0.0D,
            1.0D);
        pctProp.setLanguageKey("firstaid.config.healthpercentageleft");
        pctProp.setRequiresMcRestart(true);
        condition.healthPercentageLeft = toClampedFloatArray(pctProp.getDoubleList(), 0.0D, 1.0D);

        Property strProp = configuration.get(
            category,
            "debuffStrength",
            defaultStrengths,
            "How strong the potion effect should be (1 = level I). Matches the corresponding entry in healthPercentageLeft",
            0,
            Byte.MAX_VALUE);
        strProp.setLanguageKey("firstaid.config.debuffstrength");
        strProp.setRequiresMcRestart(true);
        condition.debuffStrength = clampIntArray(strProp.getIntList(), 0, Byte.MAX_VALUE);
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

    public enum VanillaHealthCalculationMode {
        AVERAGE_ALL,
        AVERAGE_CRITICAL,
        MIN_CRITICAL,
        CRITICAL_50_PERCENT_OTHER_50_PERCENT
    }

    public enum ArmorEnchantmentMode {
        GLOBAL_ENCHANTMENTS,
        LOCAL_ENCHANTMENTS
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

    public static class InternalHealing {

        public final ItemConfig bandage = new ItemConfig(4, 18, 2500);
        public final ItemConfig plaster = new ItemConfig(2, 22, 3000);

        public static class ItemConfig {

            public int totalHeals;
            public int secondsPerHeal;
            public int applyTime;

            public ItemConfig(int totalHeals, int secondsPerHeal, int applyTime) {
                this.totalHeals = totalHeals;
                this.secondsPerHeal = secondsPerHeal;
                this.applyTime = applyTime;
            }
        }
    }

    public static class ExternalHealing {

        public boolean allowNaturalRegeneration = false;
        public boolean allowOtherHealingItems = true;
        public double sleepHealPercentage = 0.07D;
        public double otherRegenMultiplier = 0.75D;
        public double naturalRegenMultiplier = 0.5D;
        public int resistanceReductionPercentPerLevel = 20;
    }

    public static class LocationalArmor {

        public double headArmorMultiplier = 6.0D;
        public double headArmorOffset = 1.0D;
        public double chestArmorMultiplier = 2.5D;
        public double chestArmorOffset = 0.0D;
        public double legsArmorMultiplier = 3.0D;
        public double legsArmorOffset = 0.0D;
        public double feetArmorMultiplier = 6.0D;
        public double feetArmorOffset = 0.0D;
    }

    public static class EnchantmentHandling {

        public ArmorEnchantmentMode armorEnchantmentMode = ArmorEnchantmentMode.LOCAL_ENCHANTMENTS;
        public int enchantmentMultiplier = 4;
        public final OverrideEntries overrideEntries = new OverrideEntries();

        public static class OverrideEntries {

            public String[] resourceLocation = new String[] { "minecraft:feather_falling" };
            public int[] multiplierOverride = new int[] { 1 };
        }
    }

    public static class Overlay {

        public VanillaHealthbarMode vanillaHealthBarMode = VanillaHealthbarMode.HIDE;
        public OverlayMode overlayMode = OverlayMode.PLAYER_MODEL;
        public Position pos = Position.TOP_LEFT;
        public final DisplayMode displayMode = new DisplayMode();
        public int alpha = 50;
        public int xOffset = 0;
        public int yOffset = 1;
        public TooltipMode armorTooltipMode = TooltipMode.REPLACE;
        public boolean enableEasterEggs = true;

        public static class DisplayMode {

            public int visibleDurationTicks = -1;
            public boolean flash = true;
        }

        public enum VanillaHealthbarMode {
            NORMAL,
            HIGHLIGHT_CRITICAL_PATH,
            HIDE
        }

        public enum OverlayMode {

            OFF,
            NUMBERS,
            HEARTS,
            PLAYER_MODEL,
            PLAYER_MODEL_4_COLORS,
            PLAYER_MODEL_OLD_COLORS,
            PLAYER_MODEL_OLD_4_COLORS;

            public boolean isPlayerModel() {
                return this == PLAYER_MODEL || this == PLAYER_MODEL_4_COLORS
                    || this == PLAYER_MODEL_OLD_COLORS
                    || this == PLAYER_MODEL_OLD_4_COLORS;
            }
        }

        public enum Position {
            TOP_LEFT,
            TOP_RIGHT,
            BOTTOM_RIGHT,
            BOTTOM_LEFT
        }

        public enum TooltipMode {
            REPLACE,
            APPEND,
            NONE
        }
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
