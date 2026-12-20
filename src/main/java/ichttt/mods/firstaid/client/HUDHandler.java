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

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.client.gui.GuiHealthScreen;
import ichttt.mods.firstaid.client.util.HealthRenderUtils;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.util.CommonUtils;

@SideOnly(Side.CLIENT)
public class HUDHandler {

    private static final Map<EnumPlayerPart, String> TRANSLATION_MAP = new EnumMap<>(EnumPlayerPart.class);
    private static int maxLength;

    public static void rebuildTranslationTable() {
        FirstAid.LOG.debug("Building FirstAid HUD translation table");
        TRANSLATION_MAP.clear();
        maxLength = 0;
        for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
            String translated = I18n.format(
                "gui." + part.toString()
                    .toLowerCase(Locale.ENGLISH));
            maxLength = Math.max(maxLength, translated.length());
            TRANSLATION_MAP.put(part, translated);
        }
    }

    public static int getMaxLength() {
        if (TRANSLATION_MAP.isEmpty()) {
            rebuildTranslationTable();
        }
        return maxLength;
    }

    public static void renderOverlay(ScaledResolution scaledResolution) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!FirstAidConfig.overlay.showOverlay || mc.thePlayer == null
            || GuiHealthScreen.isOpen
            || !CommonUtils.isSurvivalOrAdventure(mc.thePlayer)) {
            return;
        }

        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(mc.thePlayer);
        if (damageModel == null || damageModel.isTemp) {
            return;
        }

        if (TRANSLATION_MAP.isEmpty()) {
            rebuildTranslationTable();
        }

        int position = FirstAidConfig.overlay.position;
        if (mc.currentScreen instanceof GuiChat && position == 2) {
            return;
        }
        if (mc.gameSettings.showDebugInfo && position == 0) {
            return;
        }

        int xOffset = FirstAidConfig.overlay.xOffset;
        int yOffset = FirstAidConfig.overlay.yOffset;
        int xTranslation = maxLength * 5 + 6;
        switch (position) {
            case 0:
                break;
            case 1:
                xOffset = scaledResolution.getScaledWidth() - xOffset - damageModel.getMaxRenderSize() - xTranslation;
                break;
            case 2:
                yOffset = scaledResolution.getScaledHeight() - yOffset - 80;
                break;
            case 3:
                xOffset = scaledResolution.getScaledWidth() - xOffset - damageModel.getMaxRenderSize() - xTranslation;
                yOffset = scaledResolution.getScaledHeight() - yOffset - 80;
                break;
            default:
                break;
        }

        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean wasLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);

        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

            float scale = FirstAidConfig.overlay.hudScale;
            GL11.glScalef(scale, scale, 1.0F);
            GL11.glTranslatef(xOffset, yOffset, 0.0F);

            Gui gui = mc.ingameGUI;
            boolean playerDead = damageModel.isDead(mc.thePlayer);
            mc.getTextureManager()
                .bindTexture(Gui.icons);

            for (AbstractDamageablePart part : damageModel) {
                String label = TRANSLATION_MAP.get(part.part);
                if (label != null) {
                    mc.fontRenderer.drawStringWithShadow(label, 0, 0, 0xFFFFFF);
                }
                if (FirstAidConfig.overlay.displayHealthAsNumber) {
                    HealthRenderUtils.drawHealthString(part, xTranslation, 0, false);
                } else {
                    HealthRenderUtils.drawHealth(part, xTranslation, 0, gui, false, playerDead);
                }
                GL11.glTranslatef(0.0F, 10.0F, 0.0F);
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
            mc.getTextureManager()
                .bindTexture(Gui.icons);
        }
    }
}
