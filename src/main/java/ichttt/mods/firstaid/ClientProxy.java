package ichttt.mods.firstaid;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.client.ClientConfigurationHandler;
import ichttt.mods.firstaid.client.ClientEventHandler;
import ichttt.mods.firstaid.client.DebuffTimedSound;
import ichttt.mods.firstaid.client.HUDHandler;
import ichttt.mods.firstaid.client.gui.GuiHealthScreen;
import ichttt.mods.firstaid.client.util.EventCalendar;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;

@SideOnly(Side.CLIENT)
public class ClientProxy extends CommonProxy {

    public static final KeyBinding showWounds = new KeyBinding("keybinds.show_wounds", Keyboard.KEY_H, FirstAid.NAME);

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        super.preInit(event);
    }

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
        FirstAid.LOG.debug("Initializing FirstAid ClientProxy");
        MinecraftForge.EVENT_BUS.register(ClientEventHandler.INSTANCE);
        FMLCommonHandler.instance()
            .bus()
            .register(ClientEventHandler.INSTANCE);
        ClientRegistry.registerKeyBinding(showWounds);
        GuiIngameForge.renderHealth = FirstAidConfig.overlay.showVanillaHealthBar;
        if (Minecraft.getMinecraft()
            .getResourceManager() instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) Minecraft.getMinecraft()
                .getResourceManager()).registerReloadListener(manager -> HUDHandler.rebuildTranslationTable());
        }
        EventCalendar.checkDate();
    }

    @Override
    public void postInit(FMLPostInitializationEvent event) {
        super.postInit(event);
    }

    @Override
    public void showGuiApplyHealth() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) {
            return;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(mc.thePlayer);
        if (damageModel != null) {
            GuiHealthScreen.INSTANCE = new GuiHealthScreen(damageModel, true);
            mc.displayGuiScreen(GuiHealthScreen.INSTANCE);
        }
    }

    @Override
    public void handleResync(NBTTagCompound damageModelTag) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player == null || damageModelTag == null) {
            return;
        }
        AbstractPlayerDamageModel damageModel = FirstAid.activeDamageConfig != null ? PlayerDamageModel.create()
            : PlayerDamageModel.createTemp();
        damageModel.deserializeNBT(damageModelTag);
        PlayerDataManager.setDamageModel(player, damageModel);
    }

    @Override
    public void handleReceiveConfiguration(NBTTagCompound damageModelTag, FirstAidConfig.ExternalHealing healingCfg,
        FirstAidConfig.DamageSystem damageCfg, boolean scaleMaxHealth, boolean capMaxHealth) {
        ClientConfigurationHandler.handleReceiveConfiguration(
            damageModelTag,
            healingCfg,
            damageCfg,
            scaleMaxHealth,
            capMaxHealth,
            Minecraft.getMinecraft().thePlayer);
    }

    @Override
    public void handleReceiveDamage(EnumPlayerPart part, float damageAmount, float minHealth) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player == null || part == null) {
            return;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return;
        }
        AbstractDamageablePart damageablePart = damageModel.getFromEnum(part);
        damageablePart.damage(damageAmount, null, false, minHealth);
    }

    @Override
    public void handleAddHealth(float[] table) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player == null || table == null || table.length < 8) {
            return;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return;
        }
        for (int i = 0; i < 8; i++) {
            EnumPlayerPart part = EnumPlayerPart.fromID(i + 1);
            damageModel.getFromEnum(part)
                .heal(table[i], player, false);
        }
    }

    @Override
    public void handleApplyAbsorption(float amount) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player == null) {
            return;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel != null) {
            damageModel.setAbsorption(amount);
        }
    }

    @Override
    public void handlePlayHurtSound(String soundName, int duration) {
        DebuffTimedSound.playHurtSound(soundName, duration);
    }
}
