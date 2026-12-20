package ichttt.mods.firstaid.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.FirstAidConfig;

@SideOnly(Side.CLIENT)
public class PlayerModelRenderer {

    private static final ResourceLocation HEALTH_RENDER_LOCATION = new ResourceLocation(
        FirstAid.MODID,
        "textures/gui/simple_health.png");
    private static final ResourceLocation HEALTH_RENDER_LOCATION_OLD = new ResourceLocation(
        FirstAid.MODID,
        "textures/gui/simple_health_old.png");
    private static final int SIZE = 32;

    private static int angle = 0;
    private static boolean otherWay = false;
    private static int cooldown = 0;

    public static void renderPlayerHealth(AbstractPlayerDamageModel damageModel, boolean fourColors, boolean oldModel,
        Gui gui, boolean flashState, float alpha, float partialTicks) {
        int yOffset = flashState ? 64 : 0;
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);

        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            float effectiveAlpha = Math.max(0.0F, Math.min(1.0F, 1.0F - (alpha / 255.0F)));
            GL11.glColor4f(1.0F, 1.0F, 1.0F, effectiveAlpha);

            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(oldModel ? HEALTH_RENDER_LOCATION_OLD : HEALTH_RENDER_LOCATION);

            if (FirstAidConfig.overlay.enableEasterEggs && (EventCalendar.isAFDay() || EventCalendar.isHalloween())) {
                float renderAngle = PlayerModelRenderer.angle;
                if (cooldown == 0) {
                    renderAngle += ((otherWay ? -partialTicks : partialTicks) * 2.0F);
                }
                if (FirstAidConfig.overlay.pos == FirstAidConfig.Overlay.Position.BOTTOM_LEFT
                    || FirstAidConfig.overlay.pos == FirstAidConfig.Overlay.Position.TOP_LEFT) {
                    GL11.glTranslatef(renderAngle * 1.5F, 0.0F, 0.0F);
                } else {
                    GL11.glTranslatef(renderAngle * 0.5F, 0.0F, 0.0F);
                }
                GL11.glRotatef(renderAngle, 0.0F, 0.0F, 1.0F);
            }

            if (yOffset != 0) {
                GL11.glTranslatef(0.0F, -yOffset, 0.0F);
            }

            drawPart(gui, fourColors, damageModel.HEAD, 8, yOffset, 16, 16);
            drawPart(gui, fourColors, damageModel.BODY, 8, yOffset + 16, 16, 24);
            drawPart(gui, fourColors, damageModel.LEFT_ARM, 0, yOffset + 16, 8, 24);
            drawPart(gui, fourColors, damageModel.RIGHT_ARM, 24, yOffset + 16, 8, 24);
            drawPart(gui, fourColors, damageModel.LEFT_LEG, 8, yOffset + 40, 8, 16);
            drawPart(gui, fourColors, damageModel.RIGHT_LEG, 16, yOffset + 40, 8, 16);
            drawPart(gui, fourColors, damageModel.LEFT_FOOT, 8, yOffset + 56, 8, 8);
            drawPart(gui, fourColors, damageModel.RIGHT_FOOT, 16, yOffset + 56, 8, 8);
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            if (!wasBlend) {
                GL11.glDisable(GL11.GL_BLEND);
            }
            GL11.glPopMatrix();
        }
    }

    private static void drawPart(Gui gui, boolean fourColors, AbstractDamageablePart part, int texX, int texY,
        int sizeX, int sizeY) {
        int rawTexX = texX;
        texX += SIZE * getState(part, fourColors);
        gui.drawTexturedModalRect(rawTexX, texY, texX, texY, sizeX, sizeY);
    }

    public static int getState(AbstractDamageablePart part, boolean fourColors) {
        if (part.currentHealth <= 0.001F) {
            return 5;
        }
        int maxHealth = part.getMaxHealth();
        if (maxHealth <= 0 || part.currentHealth >= maxHealth - 0.001F) {
            return 0;
        }
        float healthPercentage = part.currentHealth / (float) maxHealth;
        if (!fourColors && healthPercentage > 0.75F) {
            return 1;
        }
        if (healthPercentage > 0.5F) {
            return 2;
        }
        if (!fourColors && healthPercentage > 0.25F) {
            return 3;
        }
        return 4;
    }

    public static void tickFun() {
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        angle += otherWay ? -2 : 2;
        if (angle >= 90 || angle <= 0) {
            otherWay = !otherWay;
            cooldown = otherWay ? 30 : 200;
        }
    }
}
