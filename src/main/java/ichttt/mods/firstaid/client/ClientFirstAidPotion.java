package ichttt.mods.firstaid.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.potion.FirstAidPotion;

/**
 * Client-side Morphine potion subclass that draws the Morphine item icon in the inventory effect list.
 * Kept strictly in the client package so common/ has zero client imports.
 */
@SideOnly(Side.CLIENT)
public class ClientFirstAidPotion extends FirstAidPotion {

    private static final RenderItem ITEM_RENDERER = new RenderItem();
    private ItemStack cachedMorphineStack;

    public ClientFirstAidPotion(int id, boolean isBadEffect, int liquidColor, String name) {
        super(id, isBadEffect, liquidColor, name);
    }

    @Override
    public boolean hasStatusIcon() {
        return false;
    }

    @Override
    public void renderInventoryEffect(int x, int y, PotionEffect effect, Minecraft mc) {
        if (FirstAidItems.MORPHINE == null || mc == null) {
            return;
        }
        if (cachedMorphineStack == null) {
            cachedMorphineStack = new ItemStack(FirstAidItems.MORPHINE, 1);
        }
        boolean wasLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean wasAlphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        boolean wasDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        GL11.glPushMatrix();
        try {
            RenderHelper.enableGUIStandardItemLighting();
            GL11.glScalef(1.2F, 1.2F, 1.2F);
            ITEM_RENDERER.renderItemAndEffectIntoGUI(
                mc.fontRenderer,
                mc.getTextureManager(),
                cachedMorphineStack,
                Math.round(x / 1.2F) + 4,
                Math.round(y / 1.2F) + 5);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            if (wasLighting) {
                GL11.glEnable(GL11.GL_LIGHTING);
            } else {
                GL11.glDisable(GL11.GL_LIGHTING);
            }
            if (wasBlend) {
                GL11.glEnable(GL11.GL_BLEND);
            } else {
                GL11.glDisable(GL11.GL_BLEND);
            }
            if (wasAlphaTest) {
                GL11.glEnable(GL11.GL_ALPHA_TEST);
            } else {
                GL11.glDisable(GL11.GL_ALPHA_TEST);
            }
            if (wasDepthTest) {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            } else {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopMatrix();
        }
    }
}
