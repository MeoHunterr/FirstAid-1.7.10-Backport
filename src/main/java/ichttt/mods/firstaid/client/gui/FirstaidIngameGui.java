package ichttt.mods.firstaid.client.gui;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;

/**
 * Custom vanilla health bar renderer for VanillaHealthbarMode.HIGHLIGHT_CRITICAL_PATH.
 * Maintains its own flash/shake state and zLevel (extends Gui) to avoid Access Transformers.
 */
@SideOnly(Side.CLIENT)
public class FirstaidIngameGui extends Gui {

    public static final FirstaidIngameGui INSTANCE = new FirstaidIngameGui();

    private final Random rand = new Random();
    private int playerHealth = 0;
    private int lastPlayerHealth = 0;
    private long lastSystemTime = 0L;
    private long healthUpdateCounter = 0L;

    public FirstaidIngameGui() {
        this.zLevel = -90.0F;
    }

    public void resetState() {
        this.playerHealth = 0;
        this.lastPlayerHealth = 0;
        this.lastSystemTime = 0L;
        this.healthUpdateCounter = 0L;
        this.zLevel = -90.0F;
    }

    public void renderHealth(RenderGameOverlayEvent.Pre preEvent, int width, int height) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!(mc.renderViewEntity instanceof EntityPlayer) || mc.thePlayer == null) {
            return;
        }
        mc.mcProfiler.startSection("firstaid_health");
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean wasLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        try {
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(mc.thePlayer);
            int criticalHalfHearts = 0;
            if (damageModel != null && damageModel.getCurrentMaxHealth() > 0) {
                float criticalHealth = Float.MAX_VALUE;
                for (AbstractDamageablePart part : damageModel) {
                    if (part.canCauseDeath) {
                        criticalHealth = Math.min(criticalHealth, part.currentHealth);
                    }
                }
                if (criticalHealth < Float.MAX_VALUE) {
                    criticalHealth = (criticalHealth / (float) damageModel.getCurrentMaxHealth())
                        * mc.thePlayer.getMaxHealth();
                    criticalHalfHearts = MathHelper.ceiling_float_int(criticalHealth);
                }
            }

            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            mc.getTextureManager()
                .bindTexture(Gui.icons);

            EntityPlayer player = (EntityPlayer) mc.renderViewEntity;
            int updateCounter = mc.ingameGUI.getUpdateCounter();
            int health = MathHelper.ceiling_float_int(player.getHealth());
            boolean highlight = this.healthUpdateCounter > (long) updateCounter
                && (this.healthUpdateCounter - (long) updateCounter) / 3L % 2L == 1L;

            if (health < this.playerHealth && player.hurtResistantTime > 0) {
                this.lastSystemTime = Minecraft.getSystemTime();
                this.healthUpdateCounter = (long) (updateCounter + 20);
            } else if (health > this.playerHealth && player.hurtResistantTime > 0) {
                this.lastSystemTime = Minecraft.getSystemTime();
                this.healthUpdateCounter = (long) (updateCounter + 10);
            }

            if (Minecraft.getSystemTime() - this.lastSystemTime > 1000L) {
                this.playerHealth = health;
                this.lastPlayerHealth = health;
                this.lastSystemTime = Minecraft.getSystemTime();
            }

            this.playerHealth = health;
            int healthLast = this.lastPlayerHealth;

            IAttributeInstance attrMaxHealth = player.getEntityAttribute(SharedMonsterAttributes.maxHealth);
            float healthMax = (float) attrMaxHealth.getAttributeValue();
            float absorb = MathHelper.ceiling_float_int(player.getAbsorptionAmount());

            int healthRows = MathHelper.ceiling_float_int((healthMax + absorb) / 2.0F / 10.0F);
            int rowHeight = Math.max(10 - (healthRows - 2), 3);

            this.rand.setSeed((long) (updateCounter * 312871));

            int left = width / 2 - 91;
            int top = height - GuiIngameForge.left_height;
            GuiIngameForge.left_height += (healthRows * rowHeight);
            if (rowHeight != 10) {
                GuiIngameForge.left_height += 10 - rowHeight;
            }

            int regen = -1;
            if (player.isPotionActive(Potion.regeneration)) {
                regen = updateCounter % 25;
            }

            final int background = highlight ? 25 : 16;
            int margin = 16;
            if (player.isPotionActive(Potion.poison)) {
                margin += 36;
            } else if (player.isPotionActive(Potion.wither)) {
                margin += 72;
            }
            float absorbRemaining = absorb;

            for (int i = MathHelper.ceiling_float_int((healthMax + absorb) / 2.0F) - 1; i >= 0; --i) {
                boolean thisHalfCritical = (i * 2) + 1 == criticalHalfHearts;
                final int topV = 9 * ((i * 2 < criticalHalfHearts && !thisHalfCritical) ? 5 : 0);
                int row = MathHelper.ceiling_float_int((float) (i + 1) / 10.0F) - 1;
                int x = left + i % 10 * 8;
                int y = top - row * rowHeight;

                if (health <= 4) {
                    y += this.rand.nextInt(2);
                }
                if (i == regen) {
                    y -= 2;
                }

                this.drawTexturedModalRect(x, y, background, topV, 9, 9);

                if (highlight) {
                    if (thisHalfCritical) {
                        float oldZ = this.zLevel;
                        this.zLevel += 1000.0F;
                        try {
                            this.drawTexturedModalRect(x, y, margin + 63, 9 * 5, 9, 9);
                        } finally {
                            this.zLevel = oldZ;
                        }
                    }
                    if (i * 2 + 1 < healthLast) {
                        this.drawTexturedModalRect(
                            x + (thisHalfCritical ? 5 : 0),
                            y,
                            margin + 54 + (thisHalfCritical ? 5 : 0),
                            topV,
                            9 - (thisHalfCritical ? 5 : 0),
                            9);
                    } else if (i * 2 + 1 == healthLast) {
                        this.drawTexturedModalRect(x, y, margin + 63, topV, 9, 9);
                    }
                }

                if (absorbRemaining > 0.0F) {
                    if (absorbRemaining == absorb && absorb % 2.0F == 1.0F) {
                        this.drawTexturedModalRect(x, y, margin + 153, topV, 9, 9);
                        absorbRemaining -= 1.0F;
                    } else {
                        this.drawTexturedModalRect(x, y, margin + 144, topV, 9, 9);
                        absorbRemaining -= 2.0F;
                    }
                } else {
                    if (thisHalfCritical) {
                        float oldZ = this.zLevel;
                        this.zLevel += 1000.0F;
                        try {
                            this.drawTexturedModalRect(x, y, margin + 45, 9 * 5, 9, 9);
                        } finally {
                            this.zLevel = oldZ;
                        }
                    }
                    if (i * 2 + 1 < health) {
                        this.drawTexturedModalRect(
                            x + (thisHalfCritical ? 5 : 0),
                            y,
                            margin + 36 + (thisHalfCritical ? 5 : 0),
                            topV,
                            9 - (thisHalfCritical ? 5 : 0),
                            9);
                    } else if (i * 2 + 1 == health && !thisHalfCritical) {
                        this.drawTexturedModalRect(x, y, margin + 45, topV, 9, 9);
                    }
                }
            }
        } finally {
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
            mc.mcProfiler.endSection();
        }

        if (preEvent != null) {
            MinecraftForge.EVENT_BUS
                .post(new RenderGameOverlayEvent.Post(preEvent, RenderGameOverlayEvent.ElementType.HEALTH));
        }
    }
}
