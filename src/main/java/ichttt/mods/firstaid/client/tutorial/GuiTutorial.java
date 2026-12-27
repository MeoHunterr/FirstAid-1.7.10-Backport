package ichttt.mods.firstaid.client.tutorial;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.ClientProxy;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.client.gui.GuiHealthScreen;
import ichttt.mods.firstaid.client.util.HealthRenderUtils;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.PlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageClientRequest;

@SideOnly(Side.CLIENT)
public class GuiTutorial extends GuiScreen {

    private final GuiHealthScreen parent;
    private final AbstractPlayerDamageModel demoModel;
    private int guiTop;
    private final TutorialAction action;
    private boolean tutorialCompleted = false;

    @SuppressWarnings("deprecation")
    public GuiTutorial() {
        this.demoModel = FirstAid.activeDamageConfig != null ? PlayerDamageModel.create()
            : PlayerDamageModel.createTemp();
        this.parent = new GuiHealthScreen(demoModel, false, true);
        this.action = new TutorialAction(this);

        this.action.addTextWrapper("firstaid.tutorial.welcome");
        this.action.addTextWrapper("firstaid.tutorial.line1");
        this.action.addTextWrapper("firstaid.tutorial.line2");
        this.action.addActionCallable(guiTutorial -> guiTutorial.demoModel.LEFT_FOOT.damage(4F, null, false));
        this.action.addTextWrapper("firstaid.tutorial.line3");
        this.action.addActionCallable(guiTutorial -> guiTutorial.demoModel.applyMorphine());
        this.action.addTextWrapper("firstaid.tutorial.line4");
        this.action.addTextWrapper("firstaid.tutorial.line5");
        this.action.addActionCallable(guiTutorial -> guiTutorial.demoModel.LEFT_FOOT.heal(3F, null, false));
        double sleepPct = FirstAid.activeHealingConfig != null ? FirstAid.activeHealingConfig.sleepHealPercentage
            : FirstAidConfig.externalHealing.sleepHealPercentage;
        if (sleepPct != 0.0D) {
            this.action.addTextWrapper("firstaid.tutorial.sleephint");
        }
        this.action.addTextWrapper("firstaid.tutorial.line6");
        this.action.addActionCallable(guiTutorial -> guiTutorial.demoModel.HEAD.damage(16F, null, false));
        this.action.addTextWrapper("firstaid.tutorial.line7");
        this.action.addTextWrapper(
            "firstaid.tutorial.line8",
            GameSettings.getKeyDisplayString(ClientProxy.showWounds.getKeyCode()));
        this.action.addTextWrapper("firstaid.tutorial.end");

        this.action.next();
    }

    @SuppressWarnings("unchecked")
    @Override
    public void initGui() {
        parent.setWorldAndResolution(this.mc, this.width, this.height);
        this.guiTop = parent.guiTop - 30;
        this.buttonList.clear();
        this.buttonList
            .add(new GuiButton(0, parent.guiLeft + GuiHealthScreen.X_SIZE - 34, this.guiTop + 4, 32, 20, ">"));
        this.buttonList.addAll(parent.getButtons());
        parent.getButtons()
            .clear();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 9) {
            completeTutorial();
            this.mc.displayGuiScreen(null);
        } else if (button.id == 0) {
            if (action.hasNext()) {
                this.action.next();
            } else {
                completeTutorial();
                if (this.mc.thePlayer != null) {
                    AbstractPlayerDamageModel realModel = PlayerDataManager.getDamageModel(this.mc.thePlayer);
                    if (realModel != null) {
                        GuiHealthScreen.INSTANCE = new GuiHealthScreen(realModel);
                        this.mc.displayGuiScreen(GuiHealthScreen.INSTANCE);
                        return;
                    }
                }
                this.mc.displayGuiScreen(null);
            }
        }
    }

    private void completeTutorial() {
        if (this.tutorialCompleted) {
            return;
        }
        this.tutorialCompleted = true;
        if (this.mc != null && this.mc.thePlayer != null) {
            AbstractPlayerDamageModel realModel = PlayerDataManager.getDamageModel(this.mc.thePlayer);
            if (realModel != null) {
                realModel.hasTutorial = true;
            }
            String name = this.mc.thePlayer.getCommandSenderName();
            if (name != null) {
                PlayerDataManager.tutorialDone.add(name);
            }
        }
        if (FirstAid.NETWORKING != null) {
            FirstAid.NETWORKING.sendToServer(new MessageClientRequest(MessageClientRequest.Type.TUTORIAL_COMPLETE));
        }
    }

    public void drawOffsetString(String s, int yOffset) {
        if (s != null) {
            drawString(this.fontRendererObj, s, parent.guiLeft + 30, this.guiTop + yOffset, 0xFFFFFF);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        GL11.glPushMatrix();
        try {
            parent.drawScreen(mouseX, mouseY, partialTicks);
        } finally {
            GL11.glPopMatrix();
        }

        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            this.mc.getTextureManager()
                .bindTexture(HealthRenderUtils.GUI_LOCATION);
            drawTexturedModalRect(parent.guiLeft, this.guiTop, 0, 139, GuiHealthScreen.X_SIZE, 28);
        } finally {
            if (wasBlend) {
                GL11.glEnable(GL11.GL_BLEND);
            } else {
                GL11.glDisable(GL11.GL_BLEND);
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }

        GL11.glPushMatrix();
        try {
            this.action.draw();
        } finally {
            GL11.glPopMatrix();
        }

        drawCenteredString(
            this.fontRendererObj,
            I18n.format("firstaid.tutorial.notice"),
            parent.guiLeft + (GuiHealthScreen.X_SIZE / 2),
            parent.guiTop + 128,
            0xFFFFFF);
        super.drawScreen(mouseX, mouseY, partialTicks);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    public void onGuiClosed() {
        completeTutorial();
        GuiHealthScreen.isOpen = false;
        super.onGuiClosed();
    }
}
