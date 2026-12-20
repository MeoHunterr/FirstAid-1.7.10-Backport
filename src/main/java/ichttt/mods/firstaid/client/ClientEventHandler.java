package ichttt.mods.firstaid.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.StringUtils;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import cpw.mods.fml.client.event.ConfigChangedEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.ClientProxy;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.client.gui.GuiHealthScreen;
import ichttt.mods.firstaid.client.util.EventCalendar;
import ichttt.mods.firstaid.client.util.HealthRenderUtils;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.apiimpl.RegistryManager;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.util.CommonUtils;

@SideOnly(Side.CLIENT)
public class ClientEventHandler {

    public static final ClientEventHandler INSTANCE = new ClientEventHandler();

    private int bedMeta;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (EventCalendar.isGuiFun() && mc.theWorld != null) {
            GuiHealthScreen.BED_ITEMSTACK.setItemDamage(bedMeta);
            if (mc.theWorld.getWorldTime() % 3 == 0) {
                bedMeta++;
                if (bedMeta > 15) {
                    bedMeta = 0;
                }
            }
        }
        if (!RegistryManager.debuffConfigErrors.isEmpty() && mc.theWorld != null && mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(
                new ChatComponentText("[FirstAid] FirstAid has detected invalid debuff config entries."));
            for (String s : RegistryManager.debuffConfigErrors) {
                mc.thePlayer.addChatMessage(new ChatComponentText("[FirstAid] " + s));
            }
            RegistryManager.debuffConfigErrors.clear();
        }

        if (mc.thePlayer != null) {
            ClientConfigurationHandler.flushPendingConfiguration(mc.thePlayer);
        }

        if (mc.thePlayer != null && !mc.isGamePaused()
            && FirstAidConfig.enableLowHealthHeartbeat
            && FirstAidConfig.enableSoundSystem
            && CommonUtils.isSurvivalOrAdventure(mc.thePlayer)) {
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(mc.thePlayer);
            if (damageModel != null && !damageModel.isTemp
                && !damageModel.isDead(mc.thePlayer)
                && damageModel.getMorphineTicks() == 0) {
                if (isCriticalPartLow(damageModel.HEAD) || isCriticalPartLow(damageModel.BODY)) {
                    DebuffTimedSound.playLowHealthHeartbeat();
                }
            }
        }
    }

    private static boolean isCriticalPartLow(AbstractDamageablePart part) {
        if (!part.canCauseDeath || part.currentHealth <= 0F || part.getMaxHealth() <= 0) {
            return false;
        }
        return (part.currentHealth / (float) part.getMaxHealth()) <= 0.25F;
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.currentScreen != null) {
            return;
        }
        if (ClientProxy.showWounds.isPressed()) {
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(mc.thePlayer);
            if (damageModel != null) {
                GuiHealthScreen.INSTANCE = new GuiHealthScreen(damageModel);
                mc.displayGuiScreen(GuiHealthScreen.INSTANCE);
            }
        }
    }

    @SubscribeEvent
    public void onPreRenderOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.type == RenderGameOverlayEvent.ElementType.HEALTH && !FirstAidConfig.overlay.showVanillaHealthBar) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onPostRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type == RenderGameOverlayEvent.ElementType.ALL
            || (event.type == RenderGameOverlayEvent.ElementType.TEXT && FirstAidConfig.overlay.position == 2)) {
            GuiIngameForge.renderHealth = FirstAidConfig.overlay.showVanillaHealthBar;
            HUDHandler.renderOverlay(event.resolution);
        }
    }

    @SubscribeEvent
    public void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.itemStack;
        if (stack == null || stack.getItem() == null) {
            return;
        }
        if (stack.getItem() == FirstAidItems.MORPHINE) {
            event.toolTip.add(I18n.format("firstaid.tooltip.morphine", "3:30-4:30"));
            return;
        }
        AbstractPartHealer healer = FirstAidRegistryImpl.INSTANCE.getPartHealer(stack);
        if (healer != null) {
            event.toolTip.add(
                I18n.format(
                    "firstaid.tooltip.healer",
                    healer.maxHeal,
                    StringUtils.ticksToElapsedTime(healer.ticksPerHeal)));
        }
    }

    @SubscribeEvent
    public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (FirstAid.MODID.equals(event.modID)) {
            FirstAidConfig.reloadConfiguration();
            GuiIngameForge.renderHealth = FirstAidConfig.overlay.showVanillaHealthBar;
        }
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        DebuffTimedSound.clearActiveSounds();
        HealthRenderUtils.clearState();
        GuiHealthScreen.INSTANCE = null;
        GuiHealthScreen.isOpen = false;
        FirstAid.activeDamageConfig = null;
        FirstAid.activeHealingConfig = null;
        ClientConfigurationHandler.clearPendingConfiguration();
    }
}
