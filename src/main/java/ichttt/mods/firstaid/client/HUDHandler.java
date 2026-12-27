package ichttt.mods.firstaid.client;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.client.gui.FlashStateManager;
import ichttt.mods.firstaid.client.gui.GuiHealthScreen;
import ichttt.mods.firstaid.client.util.HealthRenderUtils;
import ichttt.mods.firstaid.client.util.PlayerModelRenderer;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.util.CommonUtils;

@SideOnly(Side.CLIENT)
public class HUDHandler implements IResourceManagerReloadListener {

    public static final HUDHandler INSTANCE = new HUDHandler();
    private static final int FADE_TIME = 30;

    private final Map<EnumPlayerPart, String> translationMap = new EnumMap<EnumPlayerPart, String>(
        EnumPlayerPart.class);
    private final FlashStateManager flashStateManager = new FlashStateManager();
    private int maxLength;
    public int ticker = -1;

    @Override
    public void onResourceManagerReload(IResourceManager resourceManager) {
        buildTranslationTable();
    }

    public static void rebuildTranslationTable() {
        INSTANCE.buildTranslationTable();
    }

    public synchronized void buildTranslationTable() {
        FirstAid.LOG.debug("Building FirstAid HUD translation table");
        translationMap.clear();
        maxLength = 0;
        Minecraft mc = Minecraft.getMinecraft();
        for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
            String translated = I18n.format(
                "gui." + part.toString()
                    .toLowerCase(Locale.ENGLISH));
            int width = mc != null && mc.fontRenderer != null ? mc.fontRenderer.getStringWidth(translated)
                : translated.length() * 6;
            maxLength = Math.max(maxLength, width);
            translationMap.put(part, translated);
        }
    }

    public int getMaxLength() {
        if (translationMap.isEmpty()) {
            buildTranslationTable();
        }
        return maxLength;
    }

    public void renderOverlay(ScaledResolution scaledResolution, float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.mcProfiler.startSection("firstaid_prepare");
        try {
            if (mc.thePlayer == null) {
                return;
            }
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(mc.thePlayer);
            if (damageModel == null || damageModel.isTemp || !FirstAid.isSynced) {
                return;
            }

            if (translationMap.isEmpty()) {
                buildTranslationTable();
            }

            int visibleTicks = FirstAidConfig.overlay.displayMode.visibleDurationTicks;
            if (visibleTicks != -1) {
                visibleTicks += FADE_TIME;
            }
            boolean playerDead = damageModel.isDead(mc.thePlayer);
            for (AbstractDamageablePart damageablePart : damageModel) {
                if (HealthRenderUtils.healthChanged(damageablePart, playerDead)) {
                    if (visibleTicks != -1) {
                        ticker = Math.max(ticker, visibleTicks);
                    }
                    if (FirstAidConfig.overlay.displayMode.flash) {
                        flashStateManager.setActive(Minecraft.getSystemTime());
                    }
                }
            }

            if (FirstAidConfig.overlay.overlayMode == FirstAidConfig.Overlay.OverlayMode.OFF
                || (GuiHealthScreen.isOpen && !FirstAidConfig.overlay.overlayMode.isPlayerModel())
                || !CommonUtils.isSurvivalOrAdventure(mc.thePlayer)) {
                return;
            }

            if (visibleTicks != -1 && ticker < 0) {
                return;
            }

            if (mc.currentScreen instanceof GuiChat
                && FirstAidConfig.overlay.pos == FirstAidConfig.Overlay.Position.BOTTOM_LEFT) {
                return;
            }
            if (mc.gameSettings.showDebugInfo
                && FirstAidConfig.overlay.pos == FirstAidConfig.Overlay.Position.TOP_LEFT) {
                return;
            }

            int xOffset = FirstAidConfig.overlay.xOffset;
            int yOffset = FirstAidConfig.overlay.yOffset;
            boolean playerModel = FirstAidConfig.overlay.overlayMode.isPlayerModel();
            switch (FirstAidConfig.overlay.pos) {
                case TOP_LEFT:
                    if (playerModel) {
                        xOffset += 1;
                    }
                    break;
                case TOP_RIGHT:
                    xOffset = scaledResolution.getScaledWidth() - xOffset
                        - (playerModel ? 34 : damageModel.getMaxRenderSize() + maxLength);
                    break;
                case BOTTOM_LEFT:
                    if (playerModel) {
                        xOffset += 1;
                    }
                    yOffset = scaledResolution.getScaledHeight() - yOffset - (playerModel ? 66 : 80);
                    break;
                case BOTTOM_RIGHT:
                    xOffset = scaledResolution.getScaledWidth() - xOffset
                        - (playerModel ? 34 : damageModel.getMaxRenderSize() + maxLength);
                    yOffset = scaledResolution.getScaledHeight() - yOffset - (playerModel ? 62 : 80);
                    break;
                default:
                    break;
            }

            boolean enableAlphaBlend = visibleTicks != -1 && ticker < FADE_TIME;
            int alpha = enableAlphaBlend ? MathHelper
                .clamp_int((int) ((FADE_TIME - ticker) * 255.0F / (float) FADE_TIME), FirstAidConfig.overlay.alpha, 250)
                : FirstAidConfig.overlay.alpha;

            boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
            boolean wasLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
            boolean wasAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);

            mc.mcProfiler.endStartSection("firstaid_render");
            GL11.glPushMatrix();
            try {
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glEnable(GL11.GL_ALPHA_TEST);
                GL11.glEnable(GL11.GL_BLEND);
                OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glTranslatef(xOffset, yOffset, 0.0F);

                mc.getTextureManager()
                    .bindTexture(Gui.icons);
                Gui gui = mc.ingameGUI;

                if (playerModel) {
                    boolean fourColors = FirstAidConfig.overlay.overlayMode
                        == FirstAidConfig.Overlay.OverlayMode.PLAYER_MODEL_4_COLORS
                        || FirstAidConfig.overlay.overlayMode
                            == FirstAidConfig.Overlay.OverlayMode.PLAYER_MODEL_OLD_4_COLORS;
                    boolean oldModel = FirstAidConfig.overlay.overlayMode
                        == FirstAidConfig.Overlay.OverlayMode.PLAYER_MODEL_OLD_4_COLORS
                        || FirstAidConfig.overlay.overlayMode
                            == FirstAidConfig.Overlay.OverlayMode.PLAYER_MODEL_OLD_COLORS;
                    PlayerModelRenderer.renderPlayerHealth(
                        damageModel,
                        fourColors,
                        oldModel,
                        gui,
                        flashStateManager.update(Minecraft.getSystemTime()),
                        alpha,
                        partialTicks);
                } else {
                    int xTranslation = maxLength;
                    int textColor = (Math.max(5, 255 - alpha) << 24) | 0xFFFFFF;
                    for (AbstractDamageablePart part : damageModel) {
                        String label = translationMap.get(part.part);
                        if (label != null) {
                            mc.fontRenderer.drawStringWithShadow(label, 0, 0, textColor);
                        }
                        if (FirstAidConfig.overlay.overlayMode == FirstAidConfig.Overlay.OverlayMode.NUMBERS) {
                            HealthRenderUtils.drawHealthString(part, xTranslation, 0, false, alpha);
                        } else {
                            HealthRenderUtils.drawHealth(part, xTranslation, 0, gui, false, alpha);
                        }
                        GL11.glTranslatef(0.0F, 10.0F, 0.0F);
                    }
                }
            } finally {
                GL11.glPopMatrix();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                if (wasBlend) {
                    GL11.glEnable(GL11.GL_BLEND);
                    OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
                } else {
                    GL11.glDisable(GL11.GL_BLEND);
                }
                if (wasLighting) {
                    GL11.glEnable(GL11.GL_LIGHTING);
                } else {
                    GL11.glDisable(GL11.GL_LIGHTING);
                }
                if (wasAlpha) {
                    GL11.glEnable(GL11.GL_ALPHA_TEST);
                } else {
                    GL11.glDisable(GL11.GL_ALPHA_TEST);
                }
                mc.getTextureManager()
                    .bindTexture(Gui.icons);
            }
        } finally {
            mc.mcProfiler.endSection();
        }
    }
}
