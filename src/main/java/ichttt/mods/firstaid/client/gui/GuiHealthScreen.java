package ichttt.mods.firstaid.client.gui;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.StringUtils;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.ClientProxy;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.client.HUDHandler;
import ichttt.mods.firstaid.client.util.EventCalendar;
import ichttt.mods.firstaid.client.util.HealthRenderUtils;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.network.MessageApplyHealingItem;
import ichttt.mods.firstaid.common.network.MessageClientRequest;

@SideOnly(Side.CLIENT)
public class GuiHealthScreen extends GuiScreen {

    public static GuiHealthScreen INSTANCE;
    public static final int X_SIZE = 256;
    public static final int Y_SIZE = 137;
    public static final ItemStack BED_ITEMSTACK = new ItemStack(Items.bed);
    public static boolean isOpen = false;

    private static final DecimalFormat FORMAT = new DecimalFormat("##.#");

    public int guiLeft;
    public int guiTop;

    private GuiButton head;
    private GuiButton leftArm;
    private GuiButton leftLeg;
    private GuiButton leftFoot;
    private GuiButton body;
    private GuiButton rightArm;
    private GuiButton rightLeg;
    private GuiButton rightFoot;

    private final AbstractPlayerDamageModel damageModel;
    private final List<GuiHoldButton> holdButtons = new ArrayList<GuiHoldButton>();
    private final float bedScaleFactor = EventCalendar.isGuiFun() ? 1.5F : 1.25F;
    private final boolean applyMode;
    private final boolean disableButtons;
    private final boolean tutorialPreview;

    public GuiHealthScreen(AbstractPlayerDamageModel damageModel) {
        this(damageModel, false, false);
    }

    public GuiHealthScreen(AbstractPlayerDamageModel damageModel, boolean applyMode) {
        this(damageModel, applyMode, false);
    }

    public GuiHealthScreen(AbstractPlayerDamageModel damageModel, boolean applyMode, boolean tutorialPreview) {
        this.damageModel = damageModel;
        this.applyMode = applyMode;
        this.disableButtons = !applyMode;
        this.tutorialPreview = tutorialPreview;
    }

    @SuppressWarnings("unchecked")
    @Override
    public void initGui() {
        isOpen = true;
        this.guiLeft = (this.width - X_SIZE) / 2;
        this.guiTop = (this.height - Y_SIZE) / 2;
        this.buttonList.clear();

        head = new GuiHoldButton(1, this.guiLeft + 4, this.guiTop + 8, 52, 20, I18n.format("gui.head"), false);
        this.buttonList.add(head);

        leftArm = new GuiHoldButton(2, this.guiLeft + 4, this.guiTop + 33, 52, 20, I18n.format("gui.left_arm"), false);
        this.buttonList.add(leftArm);
        leftLeg = new GuiHoldButton(3, this.guiLeft + 4, this.guiTop + 58, 52, 20, I18n.format("gui.left_leg"), false);
        this.buttonList.add(leftLeg);
        leftFoot = new GuiHoldButton(
            4,
            this.guiLeft + 4,
            this.guiTop + 83,
            52,
            20,
            I18n.format("gui.left_foot"),
            false);
        this.buttonList.add(leftFoot);

        body = new GuiHoldButton(5, this.guiLeft + 199, this.guiTop + 8, 52, 20, I18n.format("gui.body"), true);
        this.buttonList.add(body);

        rightArm = new GuiHoldButton(
            6,
            this.guiLeft + 199,
            this.guiTop + 33,
            52,
            20,
            I18n.format("gui.right_arm"),
            true);
        this.buttonList.add(rightArm);
        rightLeg = new GuiHoldButton(
            7,
            this.guiLeft + 199,
            this.guiTop + 58,
            52,
            20,
            I18n.format("gui.right_leg"),
            true);
        this.buttonList.add(rightLeg);
        rightFoot = new GuiHoldButton(
            8,
            this.guiLeft + 199,
            this.guiTop + 83,
            52,
            20,
            I18n.format("gui.right_foot"),
            true);
        this.buttonList.add(rightFoot);

        if (disableButtons) {
            head.enabled = false;
            leftArm.enabled = false;
            leftLeg.enabled = false;
            leftFoot.enabled = false;
            body.enabled = false;
            rightArm.enabled = false;
            rightLeg.enabled = false;
            rightFoot.enabled = false;
        }

        GuiButton buttonCancel = new GuiButton(
            9,
            this.width / 2 - 100,
            this.height - 50,
            I18n.format(disableButtons ? "gui.done" : "gui.cancel"));
        this.buttonList.add(buttonCancel);

        if (this.mc.gameSettings.showDebugInfo && !this.tutorialPreview) {
            GuiButton refresh = new GuiButton(10, this.guiLeft + 218, this.guiTop + 115, 36, 20, "resync");
            this.buttonList.add(refresh);
        }

        holdButtons.clear();
        int maxLen = Math.max(1, HUDHandler.INSTANCE.getMaxLength());
        ItemStack heldStack = this.mc.thePlayer != null ? this.mc.thePlayer.getCurrentEquippedItem() : null;
        Integer holdTime = null;
        if (applyMode && heldStack != null && heldStack.getItem() != null) {
            holdTime = FirstAidRegistryImpl.INSTANCE.getPartHealingTime(heldStack);
        }
        int effectiveHoldTime = holdTime != null ? holdTime.intValue() : Integer.MAX_VALUE;

        for (Object obj : this.buttonList) {
            if (obj instanceof GuiHoldButton) {
                GuiHoldButton holdButton = (GuiHoldButton) obj;
                holdButton.setup(effectiveHoldTime, (float) holdButton.width / (float) maxLen);
                holdButtons.add(holdButton);
            }
        }

        super.initGui();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();
        this.drawGradientRect(
            this.guiLeft,
            this.guiTop,
            this.guiLeft + X_SIZE,
            this.guiTop + Y_SIZE,
            -16777216,
            -16777216);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager()
            .bindTexture(HealthRenderUtils.GUI_LOCATION);
        this.drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, X_SIZE, Y_SIZE);

        if (this.mc.thePlayer != null) {
            int entityLookX = this.guiLeft + (X_SIZE / 2) - mouseX;
            int entityLookY = this.guiTop + 20 - mouseY;
            if (EventCalendar.isGuiFun()) {
                entityLookX = -entityLookX;
                entityLookY = -entityLookY;
            }
            GuiInventory.func_147046_a(
                this.width / 2,
                this.height / 2 + 30,
                45,
                (float) entityLookX,
                (float) entityLookY,
                this.mc.thePlayer);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);

        int morphineTicks = this.tutorialPreview ? damageModel.getMorphineTicks()
            : damageModel.getMorphineTicks(this.mc.thePlayer);
        if (morphineTicks > 0) {
            drawCenteredString(
                this.fontRendererObj,
                I18n.format("gui.morphine_left", StringUtils.ticksToElapsedTime(morphineTicks)),
                this.guiLeft + (X_SIZE / 2),
                this.guiTop + Y_SIZE - (this.applyMode ? 29 : 21),
                0xFFFFFF);
        }
        if (this.applyMode) {
            drawCenteredString(
                this.fontRendererObj,
                I18n.format("gui.apply_hint"),
                this.guiLeft + (X_SIZE / 2),
                this.guiTop + Y_SIZE - (morphineTicks == 0 ? 21 : 11),
                0xFFFFFF);
        }

        this.mc.getTextureManager()
            .bindTexture(Gui.icons);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (this.tutorialPreview || (FirstAid.isSynced && !damageModel.isTemp)) {
            GL11.glPushMatrix();
            try {
                drawHealth(damageModel.HEAD, false, 14);
                drawHealth(damageModel.LEFT_ARM, false, 39);
                drawHealth(damageModel.LEFT_LEG, false, 64);
                drawHealth(damageModel.LEFT_FOOT, false, 89);
                drawHealth(damageModel.BODY, true, 14);
                drawHealth(damageModel.RIGHT_ARM, true, 39);
                drawHealth(damageModel.RIGHT_LEG, true, 64);
                drawHealth(damageModel.RIGHT_FOOT, true, 89);
            } finally {
                GL11.glPopMatrix();
            }
        }

        GL11.glPushMatrix();
        try {
            tooltipButton(head, damageModel.HEAD, mouseX, mouseY);
            tooltipButton(leftArm, damageModel.LEFT_ARM, mouseX, mouseY);
            tooltipButton(leftLeg, damageModel.LEFT_LEG, mouseX, mouseY);
            tooltipButton(leftFoot, damageModel.LEFT_FOOT, mouseX, mouseY);
            tooltipButton(body, damageModel.BODY, mouseX, mouseY);
            tooltipButton(rightArm, damageModel.RIGHT_ARM, mouseX, mouseY);
            tooltipButton(rightLeg, damageModel.RIGHT_LEG, mouseX, mouseY);
            tooltipButton(rightFoot, damageModel.RIGHT_FOOT, mouseX, mouseY);
        } finally {
            GL11.glPopMatrix();
        }

        double sleepHealing = FirstAid.activeHealingConfig != null ? FirstAid.activeHealingConfig.sleepHealPercentage
            : FirstAidConfig.externalHealing.sleepHealPercentage;
        int renderBedX = Math.round(guiLeft / bedScaleFactor) + 2;
        int renderBedY = Math.round((guiTop + Y_SIZE) / bedScaleFactor) - 18;
        int bedX = (int) (renderBedX * bedScaleFactor);
        int bedY = (int) (renderBedY * bedScaleFactor);

        boolean wasDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean wasAlphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        boolean wasLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);

        GL11.glPushMatrix();
        try {
            if (sleepHealing > 0.0D) {
                RenderHelper.enableGUIStandardItemLighting();
            }
            GL11.glScalef(bedScaleFactor, bedScaleFactor, bedScaleFactor);
            itemRender.renderItemAndEffectIntoGUI(
                this.fontRendererObj,
                this.mc.getTextureManager(),
                BED_ITEMSTACK,
                renderBedX,
                renderBedY);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            if (wasLighting) {
                GL11.glEnable(GL11.GL_LIGHTING);
            } else {
                GL11.glDisable(GL11.GL_LIGHTING);
            }
            if (wasDepthTest) {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            } else {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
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
            GL11.glPopMatrix();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }

        if (mouseX >= bedX && mouseY >= bedY
            && mouseX < bedX + (16 * bedScaleFactor)
            && mouseY < bedY + (16 * bedScaleFactor)) {
            String text = sleepHealing <= 0.0D ? I18n.format("gui.no_sleep_heal")
                : I18n.format("gui.sleep_heal_amount", FORMAT.format(sleepHealing * 100.0D));
            drawHoveringText(Collections.singletonList(text), mouseX, mouseY, this.fontRendererObj);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }

        holdButtonMouseCallback(mouseX, mouseY, true);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void tooltipButton(GuiButton button, AbstractDamageablePart part, int mouseX, int mouseY) {
        boolean enabled = part.activeHealer == null;
        if (!enabled && button.func_146115_a() && part.activeHealer.stack != null) {
            int secondsToNext = Math
                .max(0, Math.round((part.activeHealer.ticksPerHeal - part.activeHealer.getTicksPassed()) / 20.0F));
            List<String> lines = Arrays.asList(
                I18n.format("gui.active_item") + ": "
                    + I18n.format(part.activeHealer.stack.getUnlocalizedName() + ".name"),
                I18n.format("gui.next_heal", Integer.valueOf(secondsToNext)));
            drawHoveringText(lines, mouseX, mouseY, this.fontRendererObj);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        if (!disableButtons) {
            button.enabled = enabled;
        }
    }

    public void drawHealth(AbstractDamageablePart damageablePart, boolean right, int yOffset) {
        GL11.glPushMatrix();
        try {
            int xTranslation = guiLeft + (right ? getRightOffset(damageablePart) : 57);
            HealthRenderUtils.drawHealth(damageablePart, xTranslation, guiTop + yOffset, this, true);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static int getRightOffset(AbstractDamageablePart damageablePart) {
        if (HealthRenderUtils.drawAsString(damageablePart, true)) {
            return 200 - 40;
        }
        return 200 - Math.min(
            40,
            HealthRenderUtils.getMaxHearts(damageablePart.getMaxHealth()) * 9
                + HealthRenderUtils.getMaxHearts(damageablePart.getAbsorption()) * 9
                + 2);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == ClientProxy.showWounds.getKeyCode()) {
            this.mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id >= 1 && button.id <= 8) {
            EnumPlayerPart playerPart = EnumPlayerPart.fromID(button.id);
            FirstAid.NETWORKING.sendToServer(new MessageApplyHealingItem(playerPart));
            if (this.mc.thePlayer != null) {
                ItemStack held = this.mc.thePlayer.getCurrentEquippedItem();
                if (held != null) {
                    AbstractDamageablePart part = damageModel.getFromEnum(playerPart);
                    part.activeHealer = FirstAidRegistryImpl.INSTANCE.getPartHealer(held);
                }
            }
        } else if (button.id == 10) {
            FirstAid.NETWORKING.sendToServer(new MessageClientRequest(MessageClientRequest.Type.REQUEST_REFRESH));
            FirstAid.LOG.info("Requesting health resync from server");
            if (this.mc.thePlayer != null) {
                this.mc.thePlayer.addChatMessage(new ChatComponentText("Re-downloading health data from server..."));
            }
        }
        this.mc.displayGuiScreen(null);
    }

    protected void holdButtonMouseCallback(int mouseX, int mouseY, boolean renderPass) {
        for (GuiHoldButton button : this.holdButtons) {
            if (button.mousePressed(this.mc, mouseX, mouseY)) {
                button.func_146113_a(this.mc.getSoundHandler());
                this.actionPerformed(button);
                return;
            } else if (renderPass) {
                int timeLeft = button.getTimeLeft();
                if (timeLeft != -1) {
                    float timeInSecs = Math.max(0.0F, timeLeft / 1000.0F);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    this.mc.getTextureManager()
                        .bindTexture(HealthRenderUtils.GUI_LOCATION);
                    this.drawTexturedModalRect(
                        button.xPosition + (button.isRightSide ? 56 : -25),
                        button.yPosition - 2,
                        button.isRightSide ? 2 : 0,
                        169,
                        22,
                        24);
                    this.fontRendererObj.drawString(
                        HealthRenderUtils.TEXT_FORMAT.format(timeInSecs),
                        button.xPosition + (button.isRightSide ? 60 : -20),
                        button.yPosition + 6,
                        0xFFFFFF);
                }
            }
        }
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int state) {
        super.mouseMovedOrUp(mouseX, mouseY, state);
        holdButtonMouseCallback(mouseX, mouseY, false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void onGuiClosed() {
        INSTANCE = null;
        isOpen = false;
        super.onGuiClosed();
    }

    @SuppressWarnings("unchecked")
    public List<GuiButton> getButtons() {
        return this.buttonList;
    }
}
