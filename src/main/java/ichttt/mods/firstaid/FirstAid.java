package ichttt.mods.firstaid;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.potion.Potion;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLLoadCompleteEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;

@Mod(
    modid = FirstAid.MODID,
    version = Tags.VERSION,
    name = FirstAid.NAME,
    acceptedMinecraftVersions = "[1.7.10]",
    guiFactory = "ichttt.mods.firstaid.client.config.GuiFactory")
public class FirstAid {

    public static final String MODID = "firstaid";
    public static final String NAME = "First Aid";
    public static final Logger LOG = LogManager.getLogger(MODID);

    public static SimpleNetworkWrapper NETWORKING;
    public static CreativeTabs creativeTab;
    public static Potion MORPHINE;

    public static FirstAidConfig.DamageSystem activeDamageConfig;
    public static FirstAidConfig.InternalHealing activeInternalHealingConfig;
    public static FirstAidConfig.ExternalHealing activeHealingConfig;
    public static FirstAidConfig.LocationalArmor activeLocationalArmorConfig;
    public static FirstAidConfig.EnchantmentHandling activeEnchantmentConfig;
    public static boolean scaleMaxHealth;
    public static boolean capMaxHealth;
    public static FirstAidConfig.VanillaHealthCalculationMode vanillaHealthCalculation = FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_ALL;
    public static boolean useFriendlyRandomDistribution;
    public static boolean isSynced = false;

    @SidedProxy(clientSide = "ichttt.mods.firstaid.ClientProxy", serverSide = "ichttt.mods.firstaid.CommonProxy")
    public static CommonProxy proxy;

    public static void initServerConfig() {
        activeDamageConfig = FirstAidConfig.damageSystem;
        activeInternalHealingConfig = FirstAidConfig.internalHealing;
        activeHealingConfig = FirstAidConfig.externalHealing;
        activeLocationalArmorConfig = FirstAidConfig.locationalArmor;
        activeEnchantmentConfig = FirstAidConfig.enchantmentHandling;
        scaleMaxHealth = FirstAidConfig.scaleMaxHealth;
        capMaxHealth = FirstAidConfig.capMaxHealth;
        vanillaHealthCalculation = FirstAidConfig.vanillaHealthCalculation;
        useFriendlyRandomDistribution = FirstAidConfig.useFriendlyRandomDistribution;
        isSynced = false;
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        creativeTab = new CreativeTabs(FirstAid.MODID) {

            @Override
            @SideOnly(Side.CLIENT)
            public Item getTabIconItem() {
                return FirstAidItems.BANDAGE;
            }
        };
        proxy.preInit(event);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init(event);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        proxy.postInit(event);
    }

    @Mod.EventHandler
    public void loadComplete(FMLLoadCompleteEvent event) {
        proxy.loadComplete(event);
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        proxy.serverStarting(event);
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        LOG.debug("Cleaning up server player state");
        PlayerDataManager.tutorialDone.clear();
        EventHandler.INSTANCE.clearPendingDeathRespawns();
        EventHandler.INSTANCE.clearServerTasks();
        isSynced = false;
    }
}
