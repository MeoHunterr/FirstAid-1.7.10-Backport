package ichttt.mods.firstaid;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLLoadCompleteEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.relauncher.Side;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.DebugDamageCommand;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.RegistryManager;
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
import ichttt.mods.firstaid.common.potion.PotionPoisonPatched;
import ichttt.mods.firstaid.common.util.MorpheusHelper;

public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        FirstAidConfig.synchronizeConfiguration(event.getSuggestedConfigurationFile());
        if (FirstAidConfig.debug) {
            FirstAid.LOG.warn("DEBUG MODE ENABLED");
            FirstAid.LOG
                .warn("FirstAid may be slower than usual and will produce much noisier logs if debug mode is enabled");
            FirstAid.LOG.warn("Disable debug in firstaid config");
        }
        FirstAid.initServerConfig();
        RegistryManager.setupRegistries();
        FirstAidItems.init();
        FirstAidItems.registerRecipes();

        MinecraftForge.EVENT_BUS.register(EventHandler.INSTANCE);
        FMLCommonHandler.instance()
            .bus()
            .register(EventHandler.INSTANCE);

        FirstAid.LOG.info("FirstAid version {} pre-initialized (items and recipes registered)", Tags.VERSION);
    }

    public void init(FMLInitializationEvent event) {
        int morphineId = FirstAidPotion.allocateMorphinePotionId();
        if (morphineId >= 0) {
            FirstAid.MORPHINE = createMorphinePotion(morphineId);
            FirstAid.LOG.info("Registered FirstAid Morphine potion at ID {}", morphineId);
        }
        PotionPoisonPatched.install();

        int id = 0;
        FirstAid.NETWORKING = NetworkRegistry.INSTANCE.newSimpleChannel(FirstAid.MODID);
        FirstAid.NETWORKING
            .registerMessage(MessageUpdatePart.Handler.class, MessageUpdatePart.class, ++id, Side.CLIENT);
        FirstAid.NETWORKING
            .registerMessage(MessageApplyHealingItem.Handler.class, MessageApplyHealingItem.class, ++id, Side.SERVER);
        FirstAid.NETWORKING
            .registerMessage(MessageConfiguration.Handler.class, MessageConfiguration.class, ++id, Side.CLIENT);
        FirstAid.NETWORKING
            .registerMessage(MessageApplyAbsorption.Handler.class, MessageApplyAbsorption.class, ++id, Side.CLIENT);
        FirstAid.NETWORKING.registerMessage(MessageAddHealth.Handler.class, MessageAddHealth.class, ++id, Side.CLIENT);
        FirstAid.NETWORKING
            .registerMessage(MessagePlayHurtSound.Handler.class, MessagePlayHurtSound.class, ++id, Side.CLIENT);
        FirstAid.NETWORKING
            .registerMessage(MessageClientRequest.Handler.class, MessageClientRequest.class, ++id, Side.SERVER);
        FirstAid.NETWORKING
            .registerMessage(MessageSyncDamageModel.Handler.class, MessageSyncDamageModel.class, ++id, Side.CLIENT);

        FirstAidItems.registerDungeonLoot();
        RegistryManager.registerDefaults();
        FirstAid.LOG.info("FirstAid initialized (potions, networking, loot, and default registries registered)");
    }

    public void postInit(FMLPostInitializationEvent event) {
        if (Loader.isModLoaded("Morpheus")) {
            MorpheusHelper.register();
        }
        FirstAid.LOG.info("FirstAid post-initialized");
    }

    public void loadComplete(FMLLoadCompleteEvent event) {
        RegistryManager.finalizeRegistries();
        FirstAid.LOG.info("FirstAid load complete (registries finalized)");
    }

    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new DebugDamageCommand());
        FirstAid.LOG.info("FirstAid serverStarting registered command: /damagePlayerPart");
    }

    public Potion createMorphinePotion(int id) {
        return new FirstAidPotion(id, false, 0xDDDDDD, "morphine");
    }

    public int getMaxRenderSize(AbstractPlayerDamageModel damageModel) {
        return 0;
    }

    public void showGuiApplyHealth() {}

    public void handleSyncDamageModel(NBTTagCompound damageModelTag, boolean scaleMaxHealth) {}

    public void handleReceiveConfiguration(MessageConfiguration message) {}

    public void handleUpdatePart(EnumPlayerPart part, int maxHealth, float absorption, float currentHealth) {}

    public void handleAddHealth(float[] table) {}

    public void handleApplyAbsorption(float amount) {}

    public void handlePlayHurtSound(String soundName, int duration) {}
}
