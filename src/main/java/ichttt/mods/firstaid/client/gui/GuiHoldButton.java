package ichttt.mods.firstaid.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.OpenGlHelper;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.FirstAid;

@SideOnly(Side.CLIENT)
public class GuiHoldButton extends GuiButton {

    public final boolean isRightSide;
    private int holdTime = Integer.MAX_VALUE;
    private float textScaleFactor = 1.0F;
    private long pressStart = -1L;

    public GuiHoldButton(int buttonId, int x, int y, int widthIn, int heightIn, String buttonText,
        boolean isRightSide) {
        super(buttonId, x, y, widthIn, heightIn, buttonText);
        this.isRightSide = isRightSide;
    }

    public void setup(int holdTime, float textScaleFactor) {
        this.holdTime = holdTime;
        if (textScaleFactor > 0.95F) {
            textScaleFactor = 1.0F;
        }
        if (textScaleFactor < 0.8F) {
            textScaleFactor = 0.8F;
        }
        this.textScaleFactor = textScaleFactor;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!Mouse.isCreated()) {
            FirstAid.LOG.warn("Mouse is not created!");
            return;
        }

        boolean pressed = Mouse.isButtonDown(0);
        if (pressed) {
            pressed = super.mousePressed(mc, mouseX, mouseY);
        }

        if (!pressed) {
            pressStart = -1L;
        } else if (pressStart == -1L) {
            pressStart = Minecraft.getSystemTime();
        }

        drawScaledTextButton(mc, mouseX, mouseY);
    }

    private void drawScaledTextButton(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible) {
            return;
        }
        FontRenderer fontRenderer = mc.fontRenderer;
        mc.getTextureManager()
            .bindTexture(buttonTextures);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.field_146123_n = mouseX >= this.xPosition && mouseY >= this.yPosition
            && mouseX < this.xPosition + this.width
            && mouseY < this.yPosition + this.height;
        int hoverState = this.getHoverState(this.field_146123_n);
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        try {
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            this.drawTexturedModalRect(
                this.xPosition,
                this.yPosition,
                0,
                46 + hoverState * 20,
                this.width / 2,
                this.height);
            this.drawTexturedModalRect(
                this.xPosition + this.width / 2,
                this.yPosition,
                200 - this.width / 2,
                46 + hoverState * 20,
                this.width / 2,
                this.height);
            this.mouseDragged(mc, mouseX, mouseY);

            int textColor = 14737632;
            if (packedFGColour != 0) {
                textColor = packedFGColour;
            } else if (!this.enabled) {
                textColor = 10526880;
            } else if (this.field_146123_n) {
                textColor = 16777120;
            }

            if (textScaleFactor != 1.0F) {
                GL11.glPushMatrix();
                try {
                    GL11.glScalef(textScaleFactor, textScaleFactor, 1.0F);
                    this.drawCenteredString(
                        fontRenderer,
                        this.displayString,
                        Math.round((this.xPosition + this.width / 2) / textScaleFactor),
                        Math.round((this.yPosition + (this.height - 8) / 2) / textScaleFactor),
                        textColor);
                } finally {
                    GL11.glPopMatrix();
                }
            } else {
                this.drawCenteredString(
                    fontRenderer,
                    this.displayString,
                    this.xPosition + this.width / 2,
                    this.yPosition + (this.height - 8) / 2,
                    textColor);
            }
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            if (!wasBlend) {
                GL11.glDisable(GL11.GL_BLEND);
            }
        }
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        boolean result = pressStart != -1L && (pressStart + holdTime) <= Minecraft.getSystemTime()
            && super.mousePressed(mc, mouseX, mouseY);
        if (result) {
            pressStart = -1L;
        }
        return result;
    }

    public int getTimeLeft() {
        if (pressStart == -1L || holdTime == Integer.MAX_VALUE) {
            return -1;
        }
        return (int) Math.max(0L, holdTime - (Minecraft.getSystemTime() - pressStart));
    }
}
