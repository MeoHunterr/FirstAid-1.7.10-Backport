package ichttt.mods.firstaid;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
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
import ichttt.mods.firstaid.client.ClientFirstAidPotion;
import ichttt.mods.firstaid.client.DebuffTimedSound;
import ichttt.mods.firstaid.client.HUDHandler;
import ichttt.mods.firstaid.client.gui.GuiHealthScreen;
import ichttt.mods.firstaid.client.util.EventCalendar;
import ichttt.mods.firstaid.client.util.HealthRenderUtils;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageConfiguration;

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
        if (Minecraft.getMinecraft()
            .getResourceManager() instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) Minecraft.getMinecraft()
                .getResourceManager()).registerReloadListener(HUDHandler.INSTANCE);
        }
        EventCalendar.checkDate();
    }

    @Override
    public void postInit(FMLPostInitializationEvent event) {
        super.postInit(event);
    }

    @Override
    public Potion createMorphinePotion(int id) {
        return new ClientFirstAidPotion(id, false, 0xDDDDDD, "morphine");
    }

    @Override
    public int getMaxRenderSize(AbstractPlayerDamageModel damageModel) {
        int max = 0;
        Minecraft mc = Minecraft.getMinecraft();
        for (AbstractDamageablePart part : damageModel) {
            int newMax;
            if (FirstAidConfig.overlay.overlayMode == FirstAidConfig.Overlay.OverlayMode.NUMBERS) {
                String text = HealthRenderUtils.TEXT_FORMAT.format(part.currentHealth) + "/" + part.getMaxHealth();
                newMax = (mc != null && mc.fontRenderer != null ? mc.fontRenderer.getStringWidth(text)
                    : text.length() * 6) + 1;
            } else {
                newMax = (int) ((((int) (part.getMaxHealth() + part.getAbsorption() + 0.9999F)) + 1) / 2F * 9F);
            }
            max = Math.max(max, newMax);
        }
        return max;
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
    public void handleSyncDamageModel(NBTTagCompound damageModelTag, boolean scaleMaxHealth) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player == null || damageModelTag == null) {
            return;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return;
        }
        if (scaleMaxHealth) {
            damageModel.runScaleLogic(player);
        }
        damageModel.deserializeNBT(damageModelTag);
    }

    @Override
    public void handleReceiveConfiguration(MessageConfiguration message) {
        ClientConfigurationHandler.handleReceiveConfiguration(message, Minecraft.getMinecraft().thePlayer);
    }

    @Override
    public void handleUpdatePart(EnumPlayerPart part, int maxHealth, float absorption, float currentHealth) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player == null || part == null
            || maxHealth <= 0
            || Float.isNaN(absorption)
            || Float.isInfinite(absorption)
            || absorption < 0F
            || Float.isNaN(currentHealth)
            || Float.isInfinite(currentHealth)
            || currentHealth < 0F) {
            return;
        }
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            return;
        }
        AbstractDamageablePart damageablePart = damageModel.getFromEnum(part);
        damageablePart.setMaxHealth(maxHealth);
        damageablePart.setAbsorption(absorption);
        damageablePart.currentHealth = Math.min(damageablePart.getMaxHealth(), currentHealth);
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
