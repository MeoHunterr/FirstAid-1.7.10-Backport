package ichttt.mods.firstaid.client;

import java.text.DecimalFormat;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.util.StringUtils;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.common.ISpecialArmor;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.world.WorldEvent;

import org.lwjgl.opengl.GL11;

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
import ichttt.mods.firstaid.client.gui.FirstaidIngameGui;
import ichttt.mods.firstaid.client.gui.GuiHealthScreen;
import ichttt.mods.firstaid.client.tutorial.GuiTutorial;
import ichttt.mods.firstaid.client.util.EventCalendar;
import ichttt.mods.firstaid.client.util.HealthRenderUtils;
import ichttt.mods.firstaid.client.util.PlayerModelRenderer;
import ichttt.mods.firstaid.common.AABBAlignedBoundingBox;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.FirstAidRegistryImpl;
import ichttt.mods.firstaid.common.apiimpl.RegistryManager;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.items.FirstAidItems;
import ichttt.mods.firstaid.common.util.ArmorUtils;
import ichttt.mods.firstaid.common.util.CommonUtils;
import ichttt.mods.firstaid.common.util.PlayerSizeHelper;

@SideOnly(Side.CLIENT)
public class ClientEventHandler {

    public static final ClientEventHandler INSTANCE = new ClientEventHandler();
    private static final DecimalFormat FORMAT = new DecimalFormat("#.##");

    private int bedMeta;
    private volatile boolean pendingDisconnectCleanup = false;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        if (pendingDisconnectCleanup) {
            pendingDisconnectCleanup = false;
            cleanupClientState();
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null) {
            ClientConfigurationHandler.flushPendingConfiguration(mc.thePlayer);
        }
        if (mc.theWorld == null || mc.thePlayer == null || mc.isGamePaused()) {
            return;
        }

        if (EventCalendar.isGuiFun()) {
            GuiHealthScreen.BED_ITEMSTACK.setItemDamage(bedMeta);
            if (mc.theWorld.getWorldTime() % 3 == 0) {
                bedMeta++;
                if (bedMeta > 15) {
                    bedMeta = 0;
                }
            }
            PlayerModelRenderer.tickFun();
        }

        if (!RegistryManager.debuffConfigErrors.isEmpty()) {
            mc.thePlayer.addChatMessage(
                new ChatComponentText("[FirstAid] FirstAid has detected invalid debuff config entries."));
            for (String s : RegistryManager.debuffConfigErrors) {
                mc.thePlayer.addChatMessage(new ChatComponentText("[FirstAid] " + s));
            }
            RegistryManager.debuffConfigErrors.clear();
        }

        if (HUDHandler.INSTANCE.ticker >= 0) {
            HUDHandler.INSTANCE.ticker--;
        }

        if (FirstAidConfig.enableLowHealthHeartbeat && FirstAidConfig.enableSoundSystem
            && CommonUtils.isSurvivalOrAdventure(mc.thePlayer)) {
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(mc.thePlayer);
            if (damageModel != null && !damageModel.isTemp
                && !damageModel.isDead(mc.thePlayer)
                && damageModel.getMorphineTicks(mc.thePlayer) == 0) {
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
                if (!damageModel.hasTutorial) {
                    damageModel.hasTutorial = true;
                    PlayerDataManager.tutorialDone.add(mc.thePlayer.getCommandSenderName());
                    mc.displayGuiScreen(new GuiTutorial());
                } else {
                    GuiHealthScreen.INSTANCE = new GuiHealthScreen(damageModel);
                    mc.displayGuiScreen(GuiHealthScreen.INSTANCE);
                }
            }
        }
    }

    public static boolean shouldCancelVanillaHealth(FirstAidConfig.Overlay.VanillaHealthbarMode mode,
        FirstAidConfig.VanillaHealthCalculationMode calcMode) {
        return mode == FirstAidConfig.Overlay.VanillaHealthbarMode.HIDE
            || (mode == FirstAidConfig.Overlay.VanillaHealthbarMode.HIGHLIGHT_CRITICAL_PATH
                && calcMode == FirstAidConfig.VanillaHealthCalculationMode.AVERAGE_ALL);
    }

    public static boolean shouldRenderOverlayPass(RenderGameOverlayEvent.ElementType type,
        FirstAidConfig.Overlay.OverlayMode overlayMode, FirstAidConfig.Overlay.Position pos) {
        boolean isBottomLeft = overlayMode != FirstAidConfig.Overlay.OverlayMode.OFF
            && pos == FirstAidConfig.Overlay.Position.BOTTOM_LEFT;
        return (isBottomLeft && type == RenderGameOverlayEvent.ElementType.TEXT)
            || (!isBottomLeft && type == RenderGameOverlayEvent.ElementType.ALL);
    }

    @SubscribeEvent
    public void onPreRenderOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.type == RenderGameOverlayEvent.ElementType.HEALTH) {
            FirstAidConfig.Overlay.VanillaHealthbarMode mode = FirstAidConfig.overlay.vanillaHealthBarMode;
            FirstAidConfig.VanillaHealthCalculationMode calcMode = FirstAid.vanillaHealthCalculation != null
                ? FirstAid.vanillaHealthCalculation
                : FirstAidConfig.vanillaHealthCalculation;
            if (shouldCancelVanillaHealth(mode, calcMode)) {
                event.setCanceled(true);
                if (mode == FirstAidConfig.Overlay.VanillaHealthbarMode.HIGHLIGHT_CRITICAL_PATH) {
                    FirstaidIngameGui.INSTANCE
                        .renderHealth(event, event.resolution.getScaledWidth(), event.resolution.getScaledHeight());
                }
            }
        }
    }

    @SubscribeEvent
    public void onPostRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (shouldRenderOverlayPass(event.type, FirstAidConfig.overlay.overlayMode, FirstAidConfig.overlay.pos)) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.thePlayer == null || !mc.thePlayer.isEntityAlive()) {
                return;
            }
            mc.mcProfiler.startSection("FirstAidOverlay");
            try {
                HUDHandler.INSTANCE.renderOverlay(event.resolution, event.partialTicks);
            } finally {
                mc.mcProfiler.endSection();
            }
        }
    }

    @SubscribeEvent
    public void onLivingRender(RenderLivingEvent.Post event) {
        EntityLivingBase entity = event.entity;
        if (!(entity instanceof EntityPlayer) || !RenderManager.debugBoundingBox || entity.boundingBox == null) {
            return;
        }
        boolean wasTexture2D = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean wasLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean wasDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GL11.glDepthMask(false);
            GL11.glLineWidth(2.0F);

            double ySneakOffset = (entity.isSneaking() && !(entity instanceof EntityPlayerSP)) ? 0.125D : 0.0D;
            AxisAlignedBB aabb = entity.boundingBox;
            Collection<AABBAlignedBoundingBox> allBoxes = PlayerSizeHelper.getBoxes(entity)
                .values();
            float r = 0.25F;
            float g = 1.0F;
            float b = 1.0F;
            for (AABBAlignedBoundingBox box : allBoxes) {
                AxisAlignedBB bbox = box.createAABB(aabb)
                    .expand(0.02D, 0.02D, 0.02D)
                    .getOffsetBoundingBox(
                        event.x - entity.posX,
                        event.y - aabb.minY + ySneakOffset,
                        event.z - entity.posZ);
                drawDebugAABB(bbox, r, g, b, 1.0F);
                r = (r + 0.25F) % 1.0F;
                g = (g + 0.5F) % 1.0F;
                b = (b + 0.1F) % 1.0F;
            }
        } finally {
            GL11.glDepthMask(wasDepthMask);
            GL11.glLineWidth(1.0F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            if (wasTexture2D) {
                GL11.glEnable(GL11.GL_TEXTURE_2D);
            } else {
                GL11.glDisable(GL11.GL_TEXTURE_2D);
            }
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
            GL11.glPopMatrix();
        }
    }

    private static void drawDebugAABB(AxisAlignedBB bb, float r, float g, float b, float a) {
        Tessellator t = Tessellator.instance;
        t.startDrawing(GL11.GL_LINE_STRIP);
        t.setColorRGBA_F(r, g, b, a);
        t.addVertex(bb.minX, bb.minY, bb.minZ);
        t.addVertex(bb.maxX, bb.minY, bb.minZ);
        t.addVertex(bb.maxX, bb.minY, bb.maxZ);
        t.addVertex(bb.minX, bb.minY, bb.maxZ);
        t.addVertex(bb.minX, bb.minY, bb.minZ);
        t.draw();

        t.startDrawing(GL11.GL_LINE_STRIP);
        t.setColorRGBA_F(r, g, b, a);
        t.addVertex(bb.minX, bb.maxY, bb.minZ);
        t.addVertex(bb.maxX, bb.maxY, bb.minZ);
        t.addVertex(bb.maxX, bb.maxY, bb.maxZ);
        t.addVertex(bb.minX, bb.maxY, bb.maxZ);
        t.addVertex(bb.minX, bb.maxY, bb.minZ);
        t.draw();

        t.startDrawing(GL11.GL_LINES);
        t.setColorRGBA_F(r, g, b, a);
        t.addVertex(bb.minX, bb.minY, bb.minZ);
        t.addVertex(bb.minX, bb.maxY, bb.minZ);
        t.addVertex(bb.maxX, bb.minY, bb.minZ);
        t.addVertex(bb.maxX, bb.maxY, bb.minZ);
        t.addVertex(bb.maxX, bb.minY, bb.maxZ);
        t.addVertex(bb.maxX, bb.maxY, bb.maxZ);
        t.addVertex(bb.minX, bb.minY, bb.maxZ);
        t.addVertex(bb.minX, bb.maxY, bb.maxZ);
        t.draw();
    }

    private static String makeArmorMsg(double value) {
        if (value >= 0.0D) {
            return EnumChatFormatting.BLUE + I18n.format("firstaid.specificarmor", FORMAT.format(value))
                + EnumChatFormatting.RESET;
        }
        return EnumChatFormatting.RED + I18n.format("firstaid.specificarmor.take", FORMAT.format(-value))
            + EnumChatFormatting.RESET;
    }

    private static void replaceOrAppend(List<String> list, String search, String replace) {
        int index = search != null ? list.indexOf(search) : -1;
        if (FirstAidConfig.overlay.armorTooltipMode == FirstAidConfig.Overlay.TooltipMode.REPLACE && index >= 0) {
            list.set(index, replace);
        } else {
            list.add(replace);
        }
    }

    private static String buildOriginalText(double val, String attribute) {
        String plusOrTake = "plus";
        EnumChatFormatting startFormatting = EnumChatFormatting.BLUE;
        if (val < 0.0D) {
            val = -val;
            plusOrTake = "take";
            startFormatting = EnumChatFormatting.RED;
        }
        return startFormatting + " "
            + StatCollector.translateToLocalFormatted(
                "attribute.modifier." + plusOrTake + ".0",
                FORMAT.format(val),
                StatCollector.translateToLocal("attribute.name.generic." + attribute));
    }

    @SuppressWarnings("unchecked")
    @SubscribeEvent
    public void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.itemStack;
        if (stack == null || stack.getItem() == null) {
            return;
        }
        Item item = stack.getItem();
        if (item == FirstAidItems.MORPHINE) {
            event.toolTip.add(I18n.format("firstaid.tooltip.morphine", "3:30-4:30"));
            return;
        }

        if (FirstAidConfig.overlay.armorTooltipMode != FirstAidConfig.Overlay.TooltipMode.NONE) {
            boolean set = false;
            if (item instanceof ISpecialArmor) {
                ISpecialArmor specialArmor = (ISpecialArmor) item;
                EntityPlayer player = event.entityPlayer;
                if (player != null) {
                    int slot = -1;
                    for (int i = 0; i < player.inventory.armorInventory.length; i++) {
                        if (player.inventory.armorInventory[i] == stack) {
                            slot = i;
                            break;
                        }
                    }
                    if (slot == -1 && item instanceof ItemArmor) {
                        slot = 3 - ((ItemArmor) item).armorType;
                    }
                    if (CommonUtils.isValidArmorSlot(slot)) {
                        int displayArmor = specialArmor.getArmorDisplay(player, stack, slot);
                        if (displayArmor != 0) {
                            set = true;
                            double totalArmor = ArmorUtils.applyArmorModifier(slot, displayArmor);
                            replaceOrAppend(
                                event.toolTip,
                                buildOriginalText(displayArmor, "armor"),
                                makeArmorMsg(totalArmor));
                        }
                    }
                }
            }
            if (item instanceof ItemArmor && !set) {
                ItemArmor armor = (ItemArmor) item;
                int slot = 3 - armor.armorType;
                if (CommonUtils.isValidArmorSlot(slot)) {
                    double normalArmor = armor.damageReduceAmount;
                    double totalArmor = ArmorUtils.applyArmorModifier(slot, normalArmor);
                    if (totalArmor > 0.0D) {
                        replaceOrAppend(
                            event.toolTip,
                            buildOriginalText(normalArmor, "armor"),
                            makeArmorMsg(totalArmor));
                    }
                }
            }
        }

        if (item instanceof ItemPotion) {
            List<?> effects = ((ItemPotion) item).getEffects(stack);
            int resPct = FirstAid.activeHealingConfig != null
                ? FirstAid.activeHealingConfig.resistanceReductionPercentPerLevel
                : FirstAidConfig.externalHealing.resistanceReductionPercentPerLevel;
            if (effects != null && resPct != 20) {
                for (Object obj : effects) {
                    if (obj instanceof PotionEffect) {
                        PotionEffect pe = (PotionEffect) obj;
                        if (pe.getPotionID() == Potion.resistance.id) {
                            Map<IAttribute, AttributeModifier> map = Potion.resistance.func_111186_k();
                            if (map != null && !map.isEmpty()) {
                                for (Map.Entry<IAttribute, AttributeModifier> entry : map.entrySet()) {
                                    AttributeModifier falseMod = entry.getValue();
                                    double amt = Potion.resistance.func_111183_a(pe.getAmplifier(), falseMod);
                                    double d1 = (falseMod.getOperation() != 1 && falseMod.getOperation() != 2) ? amt
                                        : amt * 100.0D;
                                    String attrLoc = StatCollector.translateToLocal(
                                        "attribute.name." + entry.getKey()
                                            .getAttributeUnlocalizedName());
                                    String raw = EnumChatFormatting.BLUE + StatCollector.translateToLocalFormatted(
                                        "attribute.modifier.plus." + falseMod.getOperation(),
                                        ItemStack.field_111284_a.format(d1),
                                        attrLoc);
                                    String replacement = EnumChatFormatting.BLUE
                                        + StatCollector.translateToLocalFormatted(
                                            "attribute.modifier.plus." + falseMod.getOperation(),
                                            ItemStack.field_111284_a.format(d1 * ((float) resPct / 20.0F)),
                                            attrLoc);
                                    int idx = event.toolTip.indexOf(raw);
                                    if (idx != -1) {
                                        event.toolTip.set(idx, replacement);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AbstractPartHealer healer = FirstAidRegistryImpl.INSTANCE.getPartHealer(stack);
        if (healer != null) {
            event.toolTip.add(
                I18n.format(
                    "firstaid.tooltip.healer",
                    FORMAT.format(healer.maxHeal / 2.0F),
                    StringUtils.ticksToElapsedTime(healer.ticksPerHeal)));
        }
    }

    @SubscribeEvent
    public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (FirstAid.MODID.equals(event.modID)) {
            FirstAidConfig.reloadConfiguration();
            Minecraft mc = Minecraft.getMinecraft();
            if (!FirstAid.isSynced || (mc != null && mc.isSingleplayer())) {
                boolean wasSynced = FirstAid.isSynced;
                FirstAid.initServerConfig();
                if (wasSynced && mc != null && mc.isSingleplayer()) {
                    FirstAid.isSynced = true;
                }
            }
        }
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        pendingDisconnectCleanup = true;
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world != null && event.world.isRemote) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.theWorld == event.world) {
                pendingDisconnectCleanup = false;
                cleanupClientState();
            }
        }
    }

    public void cleanupClientState() {
        DebuffTimedSound.clearActiveSounds();
        HealthRenderUtils.clearState();
        FirstaidIngameGui.INSTANCE.resetState();
        GuiHealthScreen.INSTANCE = null;
        GuiHealthScreen.isOpen = false;
        HUDHandler.INSTANCE.ticker = -1;
        PlayerDataManager.tutorialDone.clear();
        FirstAid.initServerConfig();
        ClientConfigurationHandler.clearPendingConfiguration();
    }
}
