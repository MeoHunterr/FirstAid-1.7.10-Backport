package ichttt.mods.firstaid;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.client.gui.Gui;
import net.minecraft.world.World;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.event.entity.player.PlayerEvent;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.client.gui.FirstaidIngameGui;
import ichttt.mods.firstaid.client.tutorial.TextWrapper;
import ichttt.mods.firstaid.client.tutorial.TutorialAction;
import ichttt.mods.firstaid.common.EventHandler;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageClientRequest;

/**
 * Phase 8B headless tests for:
 * - TutorialAction / TextWrapper state machine, first-time 'H' tutorial flow & TUTORIAL_COMPLETE sync
 * - Full 1.12.2 FirstAidConfig round-trip, default preservation on reload, clamping, restart flags, unique langKeys
 * - Client UI / HUD / Config GUI / Tutorial audit traps (zLevel, F3+B minY, SP reload, HUD right align,
 * GuiTutorial pause, GuiConfigScreen ADVANCED_OPTIONS, GuiIngameForge.renderHealth)
 * - Static audit: client package / @SideOnly(Side.CLIENT) isolation & Angelica OpenGL try/finally safety.
 */
public class Parity1122UiTutorialConfigAndOpenGLTest {

    private static final Path MAIN_JAVA_ROOT = Paths.get("src/main/java");

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private World serverWorld;

    @Before
    public void setUp() {
        TestHarness.resetState();
        serverWorld = TestHarness.createWorld(false);
    }

    // --- 1. Tutorial State Machine & TUTORIAL_COMPLETE Sync ---

    @Test
    @SuppressWarnings("unchecked")
    public void testTutorialActionFullStateMachineAndTextWrapperAndServerSync() throws IOException {
        // Drive TutorialAction headlessly (passing null GuiTutorial avoids GuiScreen.<clinit> LWJGL dependency)
        TutorialAction action = new TutorialAction(null);

        final int[] callbackRuns = new int[] { 0 };
        List<Object> queue = (List<Object>) TestHarness.getField(TutorialAction.class, action, "queue");
        queue.add(new TextWrapper("Short first line."));
        action.addActionCallable(g -> callbackRuns[0]++);
        queue.add(
            new TextWrapper(
                "This is a deliberately long tutorial paragraph designed to wrap across at least three lines cleanly."));
        action.addActionCallable(g -> callbackRuns[0]++);
        queue.add(new TextWrapper("Final page."));

        assertTrue(action.hasNext());
        // Step 1: single-line entry
        action.next();
        assertEquals("Short first line.", TestHarness.getField(TutorialAction.class, action, "s1"));
        assertEquals(null, TestHarness.getField(TutorialAction.class, action, "s2"));
        assertEquals(0, callbackRuns[0]);

        // Step 2: runs callback #1 and automatically advances to the first 2 lines of the long paragraph
        action.next();
        assertEquals(1, callbackRuns[0]);
        assertNotNull(TestHarness.getField(TutorialAction.class, action, "s1"));
        assertNotNull(TestHarness.getField(TutorialAction.class, action, "s2"));
        assertTrue(action.hasNext());

        // Drain remaining steps until exhausted
        int guard = 0;
        while (action.hasNext() && guard < 20) {
            action.next();
            guard++;
        }
        assertFalse("TutorialAction must terminate cleanly", action.hasNext());
        assertEquals("Both tutorial callbacks must execute", 2, callbackRuns[0]);
        assertEquals("Final page.", TestHarness.getField(TutorialAction.class, action, "s1"));

        // Verify ClientEventHandler.onKeyInput triggers GuiTutorial only when !damageModel.hasTutorial
        String clientEvt = readSource("src/main/java/ichttt/mods/firstaid/client/ClientEventHandler.java");
        assertTrue(
            "Pressing showWounds with !hasTutorial must open GuiTutorial",
            clientEvt.contains("!damageModel.hasTutorial") && clientEvt.contains("new GuiTutorial()"));

        // Verify server-side TUTORIAL_COMPLETE sync (MessageClientRequest) persists across NBT & death clone
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(serverWorld, "TutorialCompleter");
        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        assertFalse("New player starts with hasTutorial == false", model.hasTutorial);

        MessageContext ctx = TestHarness.createServerContext(player);
        new MessageClientRequest.Handler()
            .onMessage(new MessageClientRequest(MessageClientRequest.Type.TUTORIAL_COMPLETE), ctx);
        EventHandler.INSTANCE.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));

        assertTrue("TUTORIAL_COMPLETE packet must set model.hasTutorial = true", model.hasTutorial);
        assertTrue(
            "TUTORIAL_COMPLETE packet must record player in PlayerDataManager.tutorialDone",
            PlayerDataManager.tutorialDone.contains(player.getCommandSenderName()));

        // Death clone must keep hasTutorial == true so tutorial is never shown again
        TestHarness.TestPlayerMP reborn = TestHarness.createServerPlayer(serverWorld, "TutorialCompleter");
        EventHandler.INSTANCE.onPlayerClone(new PlayerEvent.Clone(reborn, player, true));
        AbstractPlayerDamageModel rebornModel = PlayerDataManager.getDamageModel(reborn);
        assertNotNull(rebornModel);
        assertTrue("Completed tutorial must never re-trigger after death", rebornModel.hasTutorial);
    }

    @Test
    public void testAuditMed20_guiTutorialPausesSingleplayerGame() throws IOException {
        String src = readSource("src/main/java/ichttt/mods/firstaid/client/tutorial/GuiTutorial.java");
        Pattern falsePause = Pattern
            .compile("boolean\\s+doesGuiPauseGame\\s*\\(\\s*\\)\\s*\\{\\s*return\\s+false\\s*;");
        assertFalse(
            "Audit #20 (Medium): GuiTutorial.doesGuiPauseGame() must NOT return false (in 1.12.2 it pauses SP so mobs cannot kill the player during the tutorial)",
            falsePause.matcher(src)
                .find());
    }

    // --- 2. Full 1.12.2 FirstAidConfig Round-Trip, Reload Defaults, Clamping & Metadata ---

    @Test
    public void testFirstAidConfigFull1122RoundTrip() throws IOException {
        File cfgFile = tempFolder.newFile("firstaid_1122_roundtrip.cfg");
        FirstAidConfig.synchronizeConfiguration(cfgFile);

        String content = new String(Files.readAllBytes(cfgFile.toPath()), StandardCharsets.UTF_8);
        content = content.replace("B:hardMode=false", "B:hardMode=true")
            .replace("B:watchSetHealth=true", "B:watchSetHealth=false")
            .replace("B:scaleMaxHealth=false", "B:scaleMaxHealth=true")
            .replace("B:capMaxHealth=true", "B:capMaxHealth=false")
            .replace("S:vanillaHealthCalculation=AVERAGE_ALL", "S:vanillaHealthCalculation=MIN_CRITICAL")
            .replace("B:useFriendlyRandomDistribution=false", "B:useFriendlyRandomDistribution=true")
            .replace("B:debug=false", "B:debug=true")
            .replace("D:sleepHealPercentage=0.07", "D:sleepHealPercentage=0.25")
            .replace("I:resistanceReductionPercentPerLevel=20", "I:resistanceReductionPercentPerLevel=15")
            .replace("D:headArmorMultiplier=6.0", "D:headArmorMultiplier=5.0")
            .replace("D:headArmorOffset=1.0", "D:headArmorOffset=2.0")
            .replace("D:chestArmorMultiplier=2.5", "D:chestArmorMultiplier=3.5")
            .replace("D:legsArmorMultiplier=3.0", "D:legsArmorMultiplier=4.0")
            .replace("D:feetArmorMultiplier=6.0", "D:feetArmorMultiplier=5.5")
            .replace("S:armorEnchantmentMode=LOCAL_ENCHANTMENTS", "S:armorEnchantmentMode=GLOBAL_ENCHANTMENTS")
            .replace("I:enchantmentMultiplier=4", "I:enchantmentMultiplier=2")
            .replace("I:totalHeals=4", "I:totalHeals=6")
            .replace("I:applyTime=3000", "I:applyTime=1500")
            .replace("S:overlayMode=PLAYER_MODEL", "S:overlayMode=HEARTS")
            .replace("S:vanillaHealthBarMode=HIDE", "S:vanillaHealthBarMode=HIGHLIGHT_CRITICAL_PATH")
            .replace("I:visibleDurationTicks=-1", "I:visibleDurationTicks=120");
        Files.write(cfgFile.toPath(), content.getBytes(StandardCharsets.UTF_8));

        FirstAidConfig.synchronizeConfiguration(cfgFile);

        assertTrue(FirstAidConfig.hardMode);
        assertFalse(FirstAidConfig.watchSetHealth);
        assertTrue(FirstAidConfig.scaleMaxHealth);
        assertFalse(FirstAidConfig.capMaxHealth);
        assertEquals(FirstAidConfig.VanillaHealthCalculationMode.MIN_CRITICAL, FirstAidConfig.vanillaHealthCalculation);
        assertTrue(FirstAidConfig.useFriendlyRandomDistribution);
        assertTrue(FirstAidConfig.debug);
        assertEquals(0.25D, FirstAidConfig.externalHealing.sleepHealPercentage, 0.0001D);
        assertEquals(15, FirstAidConfig.externalHealing.resistanceReductionPercentPerLevel);
        assertEquals(5.0D, FirstAidConfig.locationalArmor.headArmorMultiplier, 0.0001D);
        assertEquals(2.0D, FirstAidConfig.locationalArmor.headArmorOffset, 0.0001D);
        assertEquals(3.5D, FirstAidConfig.locationalArmor.chestArmorMultiplier, 0.0001D);
        assertEquals(4.0D, FirstAidConfig.locationalArmor.legsArmorMultiplier, 0.0001D);
        assertEquals(5.5D, FirstAidConfig.locationalArmor.feetArmorMultiplier, 0.0001D);
        assertEquals(
            FirstAidConfig.ArmorEnchantmentMode.GLOBAL_ENCHANTMENTS,
            FirstAidConfig.enchantmentHandling.armorEnchantmentMode);
        assertEquals(2, FirstAidConfig.enchantmentHandling.enchantmentMultiplier);
        assertEquals(6, FirstAidConfig.internalHealing.bandage.totalHeals);
        assertEquals(1500, FirstAidConfig.internalHealing.plaster.applyTime);
        assertEquals(FirstAidConfig.Overlay.OverlayMode.HEARTS, FirstAidConfig.overlay.overlayMode);
        assertEquals(
            FirstAidConfig.Overlay.VanillaHealthbarMode.HIGHLIGHT_CRITICAL_PATH,
            FirstAidConfig.overlay.vanillaHealthBarMode);
        assertEquals(120, FirstAidConfig.overlay.displayMode.visibleDurationTicks);
    }

    @Test
    public void testAuditMed15_configReloadPreservesDebuffDefaultsAndClampsOutOfRangeValues() throws IOException {
        File cfgFile = tempFolder.newFile("firstaid_reload_clamp.cfg");
        FirstAidConfig.synchronizeConfiguration(cfgFile);

        String content = new String(Files.readAllBytes(cfgFile.toPath()), StandardCharsets.UTF_8);
        content = content.replace("D:headArmorMultiplier=6.0", "D:headArmorMultiplier=999.0");
        content = content.replace(
            "D:damageTaken <\n        2.0\n        1.0\n     >",
            "D:damageTaken <\n        5.0\n        3.0\n     >");
        Files.write(cfgFile.toPath(), content.getBytes(StandardCharsets.UTF_8));

        FirstAidConfig.synchronizeConfiguration(cfgFile);
        FirstAidConfig.reloadConfiguration();

        assertTrue(
            "Audit #15b (Medium): headArmorMultiplier=999.0 in .cfg must be clamped to <= 16.0 (got "
                + FirstAidConfig.locationalArmor.headArmorMultiplier
                + ")",
            FirstAidConfig.locationalArmor.headArmorMultiplier <= 16.0D);

        Property dmgTakenProp = FirstAidConfig.configuration.getCategory("debuffs.head.blindness")
            .get("damageTaken");
        assertNotNull(dmgTakenProp);
        assertArrayEquals(
            "Audit #15a (Medium): reloadConfiguration() must NOT overwrite Property default values with user's modified array",
            new String[] { "2.0", "1.0" },
            dmgTakenProp.getDefaults());
    }

    @Test
    public void testAuditMed16AndLow28_configRestartFlagsAndUniqueLangKeys() throws IOException {
        File cfgFile = tempFolder.newFile("firstaid_meta.cfg");
        FirstAidConfig.synchronizeConfiguration(cfgFile);

        Property hardModeProp = FirstAidConfig.configuration.getCategory(FirstAidConfig.CATEGORY_GENERAL)
            .get("hardMode");
        assertNotNull(hardModeProp);
        assertTrue(
            "Audit #16 (Medium): hardMode must set requiresWorldRestart or requiresMcRestart",
            hardModeProp.requiresWorldRestart() || hardModeProp.requiresMcRestart());

        Property debugProp = FirstAidConfig.configuration.getCategory(FirstAidConfig.CATEGORY_GENERAL)
            .get("debug");
        assertNotNull(debugProp);
        assertTrue(
            "Audit #16 (Medium): debug must set requiresWorldRestart or requiresMcRestart",
            debugProp.requiresWorldRestart() || debugProp.requiresMcRestart());

        // Audit #28 (Low): no duplicate langKeys within the same category, and no property reusing its category's
        // langKey
        List<String> duplicates = new ArrayList<String>();
        for (String catName : FirstAidConfig.configuration.getCategoryNames()) {
            ConfigCategory cat = FirstAidConfig.configuration.getCategory(catName);
            Map<String, String> seenInCategory = new HashMap<String, String>();
            for (Map.Entry<String, Property> entry : cat.entrySet()) {
                String lk = entry.getValue()
                    .getLanguageKey();
                if (lk != null && lk.startsWith("firstaid.config.")) {
                    String propId = catName + "." + entry.getKey();
                    if (seenInCategory.containsKey(lk)) {
                        duplicates.add(
                            lk + " duplicated in category "
                                + catName
                                + ": "
                                + seenInCategory.get(lk)
                                + " & "
                                + entry.getKey());
                    } else {
                        seenInCategory.put(lk, entry.getKey());
                    }
                    if (lk.equals(cat.getLanguagekey())) {
                        duplicates.add(propId + " reuses its own category language key " + lk);
                    }
                }
            }
        }
        assertTrue("Audit #28 (Low): Duplicate config langKeys found: " + duplicates, duplicates.isEmpty());
    }

    // --- 3. High & Medium UI / HUD / Config GUI / OpenGL Audit Traps ---

    @Test
    public void testAuditHigh04_firstaidIngameGuiZLevelSafeFromNearClippingPlane() {
        float baseZ = ((Float) TestHarness.getField(Gui.class, FirstaidIngameGui.INSTANCE, "zLevel")).floatValue();
        assertTrue(
            "Audit #4 (High): FirstaidIngameGui.zLevel (" + baseZ
                + ") + 1000.0F hits the glOrtho near clipping plane (+1000.0F); must be initialized to -90.0F like GuiIngame",
            baseZ + 1000.0F < 999.0F);
    }

    @Test
    public void testAuditHigh05_f3bHitboxesUseBoundingBoxMinYNotEyePosY() throws IOException {
        String src = readSource("src/main/java/ichttt/mods/firstaid/client/ClientEventHandler.java");
        int start = src.indexOf("public void onLivingRender");
        assertTrue(start >= 0);
        int end = src.indexOf("private static void drawDebugAABB", start);
        String body = src.substring(start, end);

        assertFalse(
            "Audit #5 (High): onLivingRender must NOT use 'event.y - entity.posY' (shifts local 1.7.10 player F3+B hitboxes 1.62 blocks underground); use entity.boundingBox.minY",
            body.contains("event.y - entity.posY"));
        assertTrue(
            "Audit #5 (High): onLivingRender must offset Y using entity.boundingBox.minY (or aabb.minY)",
            body.contains("boundingBox.minY") || body.contains("aabb.minY"));
    }

    @Test
    public void testAuditHigh06_singleplayerConfigReloadNotBlockedByIsSynced() throws IOException {
        String src = readSource("src/main/java/ichttt/mods/firstaid/client/ClientEventHandler.java");
        int start = src.indexOf("public void onConfigChanged");
        assertTrue(start >= 0);
        int end = src.indexOf("@SubscribeEvent", start + 1);
        String body = end > start ? src.substring(start, end) : src.substring(start);

        String serverEvt = readSource("src/main/java/ichttt/mods/firstaid/common/EventHandler.java");
        int loginStart = serverEvt.indexOf("public void onPlayerLoggedIn");
        int loginEnd = serverEvt.indexOf("@SubscribeEvent", loginStart + 1);
        String loginBody = serverEvt.substring(loginStart, loginEnd);

        boolean handlesSingleplayer = body.contains("isSingleplayer()") || loginBody.contains("isLocalChannel()")
            || loginBody.contains("isSinglePlayer()");
        assertTrue(
            "Audit #6 (High): Singleplayer Config GUI changes must update FirstAid.active* immediately (handle isSingleplayer / isLocalChannel instead of blocking behind !FirstAid.isSynced)",
            handlesSingleplayer);
    }

    @Test
    public void testAuditMed17_hudHandlerRightAlignmentMatchesXTranslation() throws IOException {
        String src = readSource("src/main/java/ichttt/mods/firstaid/client/HUDHandler.java");
        boolean usesPlus4 = src.contains("int xTranslation = maxLength + 4;");
        if (usesPlus4) {
            assertTrue(
                "Audit #17 (Medium): HUDHandler adds +4 to xTranslation without reserving +4 in TOP_RIGHT / BOTTOM_RIGHT width",
                src.contains("maxLength + 4") && src.indexOf("maxLength + 4") < src.indexOf("int xTranslation"));
        }
    }

    @Test
    public void testAuditMed21_guiConfigScreenAdvancedOptionsMatch1122() throws IOException {
        // Parse ADVANCED_OPTIONS from source to avoid GuiScreen.<clinit> LWJGL loading in headless JUnit
        String src = readSource("src/main/java/ichttt/mods/firstaid/client/config/GuiConfigScreen.java");
        int start = src.indexOf("ADVANCED_OPTIONS");
        assertTrue("GuiConfigScreen must define ADVANCED_OPTIONS", start >= 0);
        int end = src.indexOf(");", start);
        String block = src.substring(start, end);

        Set<String> adv = new HashSet<String>();
        Matcher m = Pattern.compile("\"([a-z0-9_]+)\"")
            .matcher(block);
        while (m.find()) {
            adv.add(m.group(1));
        }

        List<String> requiredFrom1122 = Arrays.asList(
            "debuffs",
            "enablesoundsystem",
            "otherregenmultiplier",
            "naturalregenmultiplier",
            "xoffset",
            "yoffset",
            "overrideresourcelocations",
            "overridemultipliers",
            "locationalarmor",
            "enchantmenthandling",
            "watchsethealth",
            "debug",
            "enableeastereggs",
            "alpha",
            "armortooltipmode");
        List<String> missing = new ArrayList<String>();
        for (String key : requiredFrom1122) {
            if (!adv.contains(key)) {
                missing.add(key);
            }
        }
        assertTrue(
            "Audit #21 (Medium): GuiConfigScreen.ADVANCED_OPTIONS missing 1.12.2 @ExtraConfig.Advanced entries: "
                + missing,
            missing.isEmpty());
        assertFalse(
            "Audit #21 (Medium): capmaxhealth is NOT @ExtraConfig.Advanced in 1.12.2 and should not be hidden",
            adv.contains("capmaxhealth"));
    }

    @Test
    public void testAuditMed22_clientDoesNotMutateGlobalGuiIngameForgeRenderHealth() throws IOException {
        String clientEvt = readSource("src/main/java/ichttt/mods/firstaid/client/ClientEventHandler.java");
        String clientProxy = readSource("src/main/java/ichttt/mods/firstaid/ClientProxy.java");
        assertFalse(
            "Audit #22 (Medium): ClientEventHandler must not overwrite global GuiIngameForge.renderHealth (rely on cancelling RenderGameOverlayEvent.Pre(HEALTH) like 1.12.2)",
            clientEvt.contains("GuiIngameForge.renderHealth ="));
        assertFalse(
            "Audit #22 (Medium): ClientProxy must not overwrite global GuiIngameForge.renderHealth",
            clientProxy.contains("GuiIngameForge.renderHealth ="));
    }

    // --- 4. Static Audit: Client Package / @SideOnly Isolation & Angelica OpenGL try/finally Safety ---

    @Test
    public void testStaticAuditClientPackageAndSideOnlyIsolation() throws IOException {
        final List<String> clientAnnotationViolations = new ArrayList<String>();
        final List<String> glPlacementViolations = new ArrayList<String>();

        Files.walkFileTree(MAIN_JAVA_ROOT, new SimpleFileVisitor<Path>() {

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                String pathStr = file.toString()
                    .replace(File.separatorChar, '/');
                if (!pathStr.endsWith(".java")) {
                    return FileVisitResult.CONTINUE;
                }
                String src = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);

                boolean inClientPkg = pathStr.contains("/ichttt/mods/firstaid/client/");
                boolean isClientProxy = pathStr.endsWith("/ClientProxy.java");

                if (inClientPkg && !src.contains("@SideOnly(Side.CLIENT)")) {
                    clientAnnotationViolations.add(pathStr + " is in client/ but missing @SideOnly(Side.CLIENT)");
                }
                if (src.contains("GL11.") && !inClientPkg && !isClientProxy) {
                    glPlacementViolations.add(pathStr + " uses GL11 outside client package!");
                }
                return FileVisitResult.CONTINUE;
            }
        });

        assertTrue("GL11 outside client package:\n" + glPlacementViolations, glPlacementViolations.isEmpty());
        assertTrue(
            "Client classes missing @SideOnly(Side.CLIENT):\n" + clientAnnotationViolations,
            clientAnnotationViolations.isEmpty());
    }

    @Test
    public void testAuditMed18And19_angelicaOpenGLTryFinallyAndStateRestoration() throws IOException {
        final List<String> glViolations = new ArrayList<String>();
        Files.walkFileTree(MAIN_JAVA_ROOT, new SimpleFileVisitor<Path>() {

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                String pathStr = file.toString()
                    .replace(File.separatorChar, '/');
                if (!pathStr.endsWith(".java")) {
                    return FileVisitResult.CONTINUE;
                }
                String src = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                if (src.contains("GL11.")) {
                    if (!src.contains("try") || !src.contains("finally")) {
                        glViolations.add(pathStr + " uses GL11 without try/finally state cleanup!");
                    }
                    if (!src.contains("GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F)")
                        && !src.contains("GL11.glColor4f(1F, 1F, 1F, 1F)")) {
                        glViolations.add(pathStr + " uses GL11 without resetting glColor4f(1F, 1F, 1F, 1F)!");
                    }
                }
                return FileVisitResult.CONTINUE;
            }
        });
        assertTrue("Angelica OpenGL try/finally violations:\n" + glViolations, glViolations.isEmpty());

        // Audit #18 (Medium): GuiHealthScreen must disable item lighting & GL_LIGHTING after drawHoveringText(...)
        String healthScreen = readSource("src/main/java/ichttt/mods/firstaid/client/gui/GuiHealthScreen.java");
        Matcher hoverMatcher = Pattern.compile("drawHoveringText\\([^;]+;")
            .matcher(healthScreen);
        int hoverCount = 0;
        while (hoverMatcher.find()) {
            hoverCount++;
            String after = healthScreen
                .substring(hoverMatcher.end(), Math.min(healthScreen.length(), hoverMatcher.end() + 260));
            assertTrue(
                "Audit #18 (Medium): GuiHealthScreen must disableStandardItemLighting & GL_LIGHTING immediately after drawHoveringText #"
                    + hoverCount
                    + " (1.7.10 drawHoveringText re-enables lighting)",
                after.contains("disableStandardItemLighting()") && after.contains("GL11.glDisable(GL11.GL_LIGHTING)"));
        }
        assertTrue("GuiHealthScreen must have hovering tooltips", hoverCount >= 2);

        // Audit #19 (Medium): ClientFirstAidPotion.renderInventoryEffect must save & restore GL_BLEND, GL_ALPHA_TEST,
        // GL_DEPTH_TEST
        String potionClient = readSource("src/main/java/ichttt/mods/firstaid/client/ClientFirstAidPotion.java");
        assertTrue(
            "Audit #19 (Medium): ClientFirstAidPotion must save & restore GL_BLEND around renderItemAndEffectIntoGUI",
            potionClient.contains("GL11.GL_BLEND"));
        assertTrue(
            "Audit #19 (Medium): ClientFirstAidPotion must save & restore GL_ALPHA_TEST around renderItemAndEffectIntoGUI",
            potionClient.contains("GL11.GL_ALPHA_TEST"));
        assertTrue(
            "Audit #19 (Medium): ClientFirstAidPotion must save & restore GL_DEPTH_TEST around renderItemAndEffectIntoGUI",
            potionClient.contains("GL11.GL_DEPTH_TEST"));
    }

    private static String readSource(String relativePath) throws IOException {
        return new String(Files.readAllBytes(Paths.get(relativePath)), StandardCharsets.UTF_8);
    }
}
