package ichttt.mods.firstaid;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLLoadCompleteEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.relauncher.Side;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.DebugDamageCommand;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.RegistryManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.network.MessageAddHealth;
import ichttt.mods.firstaid.common.network.MessageApplyAbsorption;
import ichttt.mods.firstaid.common.network.MessageApplyHealingItem;
import ichttt.mods.firstaid.common.network.MessageClientUpdate;
import ichttt.mods.firstaid.common.network.MessagePlayHurtSound;
import ichttt.mods.firstaid.common.network.MessageReceiveConfiguration;
import ichttt.mods.firstaid.common.network.MessageReceiveDamage;
import ichttt.mods.firstaid.common.network.MessageResync;

public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        FirstAidConfig.synchronizeConfiguration(event.getSuggestedConfigurationFile());
        FirstAidItems.init();
        FirstAidItems.registerRecipes();
        RegistryManager.setupRegistries();

        MinecraftForge.EVENT_BUS.register(EventHandler.INSTANCE);
        FMLCommonHandler.instance()
            .bus()
            .register(EventHandler.INSTANCE);

        FirstAid.LOG.info("FirstAid version {} pre-initialized (items and recipes registered)", Tags.VERSION);
    }

    public void init(FMLInitializationEvent event) {
        int id = 0;
        FirstAid.NETWORKING = NetworkRegistry.INSTANCE.newSimpleChannel(FirstAid.MODID);
        FirstAid.NETWORKING
            .registerMessage(MessageReceiveDamage.Handler.class, MessageReceiveDamage.class, ++id, Side.CLIENT);
        FirstAid.NETWORKING
            .registerMessage(MessageApplyHealingItem.Handler.class, MessageApplyHealingItem.class, ++id, Side.SERVER);
        FirstAid.NETWORKING.registerMessage(
            MessageReceiveConfiguration.Handler.class,
            MessageReceiveConfiguration.class,
            ++id,
            Side.CLIENT);
        FirstAid.NETWORKING
            .registerMessage(MessageApplyAbsorption.Handler.class, MessageApplyAbsorption.class, ++id, Side.CLIENT);
        FirstAid.NETWORKING.registerMessage(MessageAddHealth.Handler.class, MessageAddHealth.class, ++id, Side.CLIENT);
        FirstAid.NETWORKING
            .registerMessage(MessagePlayHurtSound.Handler.class, MessagePlayHurtSound.class, ++id, Side.CLIENT);
        FirstAid.NETWORKING
            .registerMessage(MessageClientUpdate.Handler.class, MessageClientUpdate.class, ++id, Side.SERVER);
        FirstAid.NETWORKING.registerMessage(MessageResync.Handler.class, MessageResync.class, ++id, Side.CLIENT);
        MessageReceiveConfiguration.validate();
        FirstAidItems.registerLoot();
        RegistryManager.registerDefaults();
        FirstAid.LOG.info("FirstAid initialized (networking, ChestGenHooks loot, and default registries registered)");
    }

    public void postInit(FMLPostInitializationEvent event) {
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

    public void showGuiApplyHealth() {}

    public void handleResync(NBTTagCompound damageModelTag) {}

    public void handleReceiveConfiguration(NBTTagCompound damageModelTag, FirstAidConfig.ExternalHealing healingCfg,
        FirstAidConfig.DamageSystem damageCfg, boolean scaleMaxHealth, boolean capMaxHealth) {}

    public void handleReceiveDamage(EnumPlayerPart part, float damageAmount, float minHealth) {}

    public void handleAddHealth(float[] table) {}

    public void handleApplyAbsorption(float amount) {}

    public void handlePlayHurtSound(String soundName, int duration) {}
}
