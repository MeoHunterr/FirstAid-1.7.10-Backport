package ichttt.mods.firstaid.client.util;

import java.text.DecimalFormat;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.potion.Potion;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.client.gui.FlashStateManager;

@SideOnly(Side.CLIENT)
public class HealthRenderUtils {

    public static final ResourceLocation GUI_LOCATION = new ResourceLocation(
        FirstAid.MODID,
        "textures/gui/show_wounds.png");
    public static final DecimalFormat TEXT_FORMAT = new DecimalFormat("0.0");

    private static final Random RAND = new Random();
    private static final Map<EnumPlayerPart, Integer> PREV_HEALTH = new EnumMap<EnumPlayerPart, Integer>(
        EnumPlayerPart.class);
    private static final Map<EnumPlayerPart, FlashStateManager> FLASH_STATES = new EnumMap<EnumPlayerPart, FlashStateManager>(
        EnumPlayerPart.class);

    static {
        for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
            FLASH_STATES.put(part, new FlashStateManager());
        }
    }

    public static void clearState() {
        PREV_HEALTH.clear();
        for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
            FLASH_STATES.put(part, new FlashStateManager());
        }
    }

    public static void drawHealthString(AbstractDamageablePart damageablePart, int xTranslation, int yTranslation,
        boolean allowSecondLine) {
        drawHealthString(damageablePart, xTranslation, yTranslation, allowSecondLine, 0);
    }

    public static void drawHealthString(AbstractDamageablePart damageablePart, int xTranslation, int yTranslation,
        boolean allowSecondLine, int alpha) {
        Minecraft mc = Minecraft.getMinecraft();
        int opacity = Math.max(5, Math.min(255, 255 - alpha));
        int color = (opacity << 24) | 0xFFFFFF;
        float absorption = damageablePart.getAbsorption();
        String text = TEXT_FORMAT.format(damageablePart.currentHealth) + "/" + damageablePart.getMaxHealth();
        if (absorption > 0F) {
            String line2 = "+ " + TEXT_FORMAT.format(absorption);
            if (allowSecondLine) {
                mc.fontRenderer.drawStringWithShadow(line2, xTranslation, yTranslation + 5, color);
                yTranslation -= 5;
            } else {
                text += " " + line2;
            }
        }
        mc.fontRenderer.drawStringWithShadow(text, xTranslation, yTranslation, color);
    }

    private static void updatePrev(EnumPlayerPart part, int current, boolean playerDead) {
        if (!playerDead) {
            PREV_HEALTH.put(part, Integer.valueOf(current));
        } else {
            PREV_HEALTH.clear();
        }
    }

    public static boolean healthChanged(AbstractDamageablePart damageablePart, boolean playerDead) {
        int current = (int) Math.ceil(damageablePart.currentHealth);
        FlashStateManager activeFlashState = Objects.requireNonNull(FLASH_STATES.get(damageablePart.part));
        Integer prev = PREV_HEALTH.get(damageablePart.part);
        if (prev != null) {
            updatePrev(damageablePart.part, current, playerDead);
            if (prev.intValue() != current) {
                activeFlashState.setActive(Minecraft.getSystemTime());
                return true;
            }
            return false;
        }
        activeFlashState.setActive(Minecraft.getSystemTime());
        updatePrev(damageablePart.part, current, playerDead);
        return true;
    }

    public static boolean drawAsString(AbstractDamageablePart damageablePart, boolean allowSecondLine) {
        int maxHealth = getMaxHearts(damageablePart.getMaxHealth());
        int maxExtraHealth = getMaxHearts(damageablePart.getAbsorption());
        return (maxHealth + maxExtraHealth > 8 && allowSecondLine) || ((maxHealth + maxExtraHealth) > 12);
    }

    public static void drawHealth(AbstractDamageablePart damageablePart, int xTranslation, int yTranslation, Gui gui,
        boolean allowSecondLine) {
        drawHealth(damageablePart, xTranslation, yTranslation, gui, allowSecondLine, 0);
    }

    public static void drawHealth(AbstractDamageablePart damageablePart, int xTranslation, int yTranslation, Gui gui,
        boolean allowSecondLine, int alpha) {
        int maxHealth = getMaxHearts(damageablePart.getMaxHealth());
        int maxExtraHealth = getMaxHearts(damageablePart.getAbsorption());
        int current = (int) Math.ceil(damageablePart.currentHealth);
        FlashStateManager activeFlashState = Objects.requireNonNull(FLASH_STATES.get(damageablePart.part));

        if (drawAsString(damageablePart, allowSecondLine)) {
            drawHealthString(damageablePart, xTranslation, yTranslation, allowSecondLine, alpha);
            return;
        }

        int yTexture = damageablePart.canCauseDeath ? 45 : 0;
        int absorption = (int) Math.ceil(damageablePart.getAbsorption());
        boolean highlight = activeFlashState.update(Minecraft.getSystemTime());

        Minecraft mc = Minecraft.getMinecraft();
        int regen = -1;
        if (FirstAid.activeHealingConfig != null && FirstAid.activeHealingConfig.allowOtherHealingItems
            && mc.thePlayer != null
            && mc.thePlayer.isPotionActive(Potion.regeneration)) {
            regen = (mc.ingameGUI.getUpdateCounter() / 2) % 15;
        }
        boolean low = (current + absorption) < 1.25F;

        float effectiveAlpha = Math.max(5, Math.min(255, 255 - alpha)) / 255.0F;
        mc.getTextureManager()
            .bindTexture(Gui.icons);
        GL11.glPushMatrix();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, effectiveAlpha);
            GL11.glTranslatef(xTranslation, yTranslation, 0.0F);

            boolean drawSecondLine = allowSecondLine && (maxHealth + maxExtraHealth) > 4;
            if (drawSecondLine) {
                int maxHealth2 = 0;
                if (maxHealth > 4) {
                    maxHealth2 = maxHealth - 4;
                    maxHealth = 4;
                }

                int maxExtraHealth2 = Math.max(0, maxExtraHealth - (4 - maxHealth));
                maxExtraHealth -= maxExtraHealth2;

                int current2 = 0;
                if (current > 8) {
                    current2 = current - 8;
                    current = 8;
                }

                int absorption2 = Math.max(0, absorption - maxExtraHealth * 2);
                absorption -= absorption2;

                GL11.glTranslatef(0.0F, 5.0F, 0.0F);
                GL11.glPushMatrix();
                try {
                    renderLine(
                        regen,
                        low,
                        yTexture,
                        maxHealth2,
                        maxExtraHealth2,
                        current2,
                        absorption2,
                        gui,
                        highlight);
                    regen -= (maxHealth2 + maxExtraHealth);
                } finally {
                    GL11.glPopMatrix();
                }
                GL11.glTranslatef(0.0F, -10.0F, 0.0F);
            }

            renderLine(regen, low, yTexture, maxHealth, maxExtraHealth, current, absorption, gui, highlight);
        } finally {
            GL11.glPopMatrix();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void renderLine(int regen, boolean low, int yTexture, int maxHealth, int maxExtraHearts, int current,
        int absorption, Gui gui, boolean highlight) {
        int totalSlots = Math.max(0, maxHealth + maxExtraHearts);
        int[] shakeOffsets = new int[totalSlots];
        if (low) {
            for (int i = 0; i < totalSlots; i++) {
                shakeOffsets[i] = RAND.nextInt(2);
            }
        }

        GL11.glPushMatrix();
        try {
            renderMax(regen, shakeOffsets, maxHealth, yTexture, gui, highlight);
            if (maxExtraHearts > 0) {
                if (maxHealth != 0) {
                    GL11.glTranslatef(2.0F + 9.0F * maxHealth, 0.0F, 0.0F);
                }
                renderMax(regen - maxHealth, shakeOffsets, maxExtraHearts, yTexture, gui, false);
            }
        } finally {
            GL11.glPopMatrix();
        }

        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0.0F, 0.0F, 1.0F);
            renderCurrentHealth(regen, shakeOffsets, current, yTexture, gui);
            if (absorption > 0) {
                int offset = maxHealth * 9 + (maxHealth == 0 ? 0 : 2);
                GL11.glTranslatef(offset, 0.0F, 0.0F);
                renderAbsorption(regen - maxHealth, shakeOffsets, absorption, yTexture, gui);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    public static int getMaxHearts(float value) {
        int maxCurrentHearts = (int) Math.ceil(value);
        if (maxCurrentHearts % 2 != 0) {
            maxCurrentHearts++;
        }
        return maxCurrentHearts >> 1;
    }

    private static void renderMax(int regen, int[] shakeOffsets, int max, int yTexture, Gui gui, boolean highlight) {
        int background = highlight ? 25 : 16;
        renderTexturedModalRects(regen, shakeOffsets, max, false, background, background, yTexture, gui);
    }

    private static void renderCurrentHealth(int regen, int[] shakeOffsets, int current, int yTexture, Gui gui) {
        boolean renderLastHalf = false;
        int render = current >> 1;
        if (current % 2 != 0) {
            renderLastHalf = true;
            render++;
        }
        renderTexturedModalRects(regen, shakeOffsets, render, renderLastHalf, 61, 52, yTexture, gui);
    }

    private static void renderAbsorption(int regen, int[] shakeOffsets, int absorption, int yTexture, Gui gui) {
        boolean renderLastHalf = false;
        int render = absorption >> 1;
        if (absorption % 2 != 0) {
            renderLastHalf = true;
            render++;
        }
        if (render > 0) {
            renderTexturedModalRects(regen, shakeOffsets, render, renderLastHalf, 169, 160, yTexture, gui);
        }
    }

    private static void renderTexturedModalRects(int regen, int[] shakeOffsets, int toDraw, boolean lastOneHalf,
        int halfTextureX, int textureX, int textureY, Gui gui) {
        if (toDraw <= 0) {
            return;
        }
        for (int i = 0; i < toDraw; i++) {
            boolean renderHalf = lastOneHalf && i + 1 == toDraw;
            int shake = i < shakeOffsets.length ? shakeOffsets[i] : 0;
            gui.drawTexturedModalRect(
                9 * i,
                (i == regen ? -2 : 0) - shake,
                renderHalf ? halfTextureX : textureX,
                textureY,
                9,
                9);
        }
    }
}
