package ichttt.mods.firstaid;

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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class DedicatedServerSafetyAndAssetsTest {

    private static final Path MAIN_JAVA_ROOT = Paths.get("src/main/java");
    private static final Path MAIN_RES_ROOT = Paths.get("src/main/resources");
    private static final Path REF_EN_US = Paths.get("ref1.12.2/src/main/resources/assets/firstaid/lang/en_us.lang");

    private static final String[] FORBIDDEN_SERVER_TOKENS = new String[] { "net.minecraft.client.", "org.lwjgl.",
        "GuiScreen", "KeyBinding", "Minecraft.getMinecraft()", "net.minecraftforge.client." };

    private static final Pattern BLOCK_COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern LINE_COMMENT = Pattern.compile("//[^\\r\\n]*");

    @Test
    public void testZeroClientReferencesInCommonAndServerJavaSources() throws IOException {
        assertTrue("src/main/java directory must exist", Files.isDirectory(MAIN_JAVA_ROOT));

        final List<String> violations = new ArrayList<String>();
        final int[] scannedCommonFiles = new int[] { 0 };

        Files.walkFileTree(MAIN_JAVA_ROOT, new SimpleFileVisitor<Path>() {

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                String pathStr = file.toString()
                    .replace(File.separatorChar, '/');
                if (!pathStr.endsWith(".java")) {
                    return FileVisitResult.CONTINUE;
                }
                if (isClientOnlySource(pathStr)) {
                    return FileVisitResult.CONTINUE;
                }

                scannedCommonFiles[0]++;
                String source = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                String stripped = LINE_COMMENT.matcher(
                    BLOCK_COMMENT.matcher(source)
                        .replaceAll(""))
                    .replaceAll("");

                for (String token : FORBIDDEN_SERVER_TOKENS) {
                    if (stripped.contains(token)) {
                        violations.add(pathStr + " contains forbidden client token: " + token);
                    }
                }
                return FileVisitResult.CONTINUE;
            }
        });

        assertTrue("Must scan at least 20 common/server Java files", scannedCommonFiles[0] >= 20);
        assertTrue("Dedicated Server Safety violation(s) found:\n" + joinLines(violations), violations.isEmpty());
    }

    private static boolean isClientOnlySource(String normalizedPath) {
        return normalizedPath.endsWith("/ClientProxy.java") || normalizedPath.contains("/ichttt/mods/firstaid/client/");
    }

    private static String joinLines(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            sb.append(" - ")
                .append(line)
                .append('\n');
        }
        return sb.toString();
    }

    @Test
    public void testLangFilesContainAllRequiredKeys() throws IOException {
        Path enUs = MAIN_RES_ROOT.resolve("assets/firstaid/lang/en_US.lang");
        Path deDe = MAIN_RES_ROOT.resolve("assets/firstaid/lang/de_DE.lang");
        Path zhCn = MAIN_RES_ROOT.resolve("assets/firstaid/lang/zh_CN.lang");
        Path frFr = MAIN_RES_ROOT.resolve("assets/firstaid/lang/fr_FR.lang");
        Path ruRu = MAIN_RES_ROOT.resolve("assets/firstaid/lang/ru_RU.lang");

        assertTrue("en_US.lang must exist", Files.isRegularFile(enUs));
        assertTrue("de_DE.lang must exist", Files.isRegularFile(deDe));
        assertTrue("zh_CN.lang must exist", Files.isRegularFile(zhCn));
        assertTrue("fr_FR.lang must exist", Files.isRegularFile(frFr));
        assertTrue("ru_RU.lang must exist", Files.isRegularFile(ruRu));

        Map<String, String> entries = parseLangFile(enUs);
        assertFalse("en_US.lang must not be empty", entries.isEmpty());

        String[] coreRequiredKeys = new String[] { "itemGroup.firstaid", "item.bandage.name", "item.plaster.name",
            "item.morphine.name", "gui.head", "gui.left_arm", "gui.left_leg", "gui.left_foot", "gui.body",
            "gui.right_arm", "gui.right_leg", "gui.right_foot", "gui.apply_hint", "gui.morphine_left",
            "gui.active_item", "gui.no_sleep_heal", "gui.sleep_heal_amount", "firstaid.tooltip.morphine",
            "firstaid.tooltip.healer", "keybinds.show_wounds" };
        for (String key : coreRequiredKeys) {
            assertTrue("Missing required lang key: " + key, entries.containsKey(key));
            assertFalse(
                "Empty value for lang key: " + key,
                entries.get(key)
                    .trim()
                    .isEmpty());
        }

        // Verify parity with all 1.11.2 reference en_us.lang keys when reference directory is present
        if (Files.isRegularFile(REF_EN_US)) {
            Map<String, String> refEntries = parseLangFile(REF_EN_US);
            List<String> missingFromRef = new ArrayList<String>();
            for (String refKey : refEntries.keySet()) {
                if (!entries.containsKey(refKey)) {
                    missingFromRef.add(refKey);
                }
            }
            assertTrue("en_US.lang is missing keys from 1.11.2 reference: " + missingFromRef, missingFromRef.isEmpty());
        }
    }

    private static Map<String, String> parseLangFile(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        Map<String, String> map = new HashMap<String, String>();
        Set<String> duplicates = new HashSet<String>();
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int idx = line.indexOf('=');
            assertTrue("Malformed lang line in " + path + ": " + line, idx > 0);
            String key = line.substring(0, idx)
                .trim();
            String val = line.substring(idx + 1)
                .trim();
            if (map.containsKey(key)) {
                duplicates.add(key);
            }
            map.put(key, val);
        }
        assertTrue("Duplicate lang keys in " + path + ": " + duplicates, duplicates.isEmpty());
        return map;
    }

    @Test
    public void testMcmodInfoIsValidJsonWithRequiredMetadata() throws IOException {
        Path mcmodInfo = MAIN_RES_ROOT.resolve("mcmod.info");
        assertTrue("mcmod.info must exist", Files.isRegularFile(mcmodInfo));

        String raw = new String(Files.readAllBytes(mcmodInfo), StandardCharsets.UTF_8);
        JsonObject root = new JsonParser().parse(raw)
            .getAsJsonObject();
        assertEquals(
            2,
            root.get("modListVersion")
                .getAsInt());

        JsonArray modList = root.getAsJsonArray("modList");
        assertNotNull(modList);
        assertEquals(1, modList.size());

        JsonObject mod = modList.get(0)
            .getAsJsonObject();
        assertFalse(
            mod.get("modid")
                .getAsString()
                .trim()
                .isEmpty());
        assertFalse(
            mod.get("name")
                .getAsString()
                .trim()
                .isEmpty());
        assertFalse(
            mod.get("description")
                .getAsString()
                .trim()
                .isEmpty());
        assertFalse(
            mod.get("version")
                .getAsString()
                .trim()
                .isEmpty());
        assertFalse(
            mod.get("mcversion")
                .getAsString()
                .trim()
                .isEmpty());
        assertTrue(
            mod.getAsJsonArray("authorList")
                .size() > 0);
    }

    @Test
    public void testAllRequiredTexturesExistAndAreValidPngs() throws IOException {
        String[] requiredTextures = new String[] { "assets/firstaid/textures/gui/show_wounds.png",
            "assets/firstaid/textures/gui/simple_health.png", "assets/firstaid/textures/gui/simple_health_old.png",
            "assets/firstaid/logo.png", "assets/firstaid/textures/items/bandage.png",
            "assets/firstaid/textures/items/plaster.png", "assets/firstaid/textures/items/morphine.png" };
        byte[] pngMagic = new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A };

        for (String rel : requiredTextures) {
            Path p = MAIN_RES_ROOT.resolve(rel);
            assertTrue("Missing texture: " + rel, Files.isRegularFile(p));
            byte[] data = Files.readAllBytes(p);
            assertTrue("Texture too small / empty: " + rel, data.length > 8);
            for (int i = 0; i < pngMagic.length; i++) {
                assertEquals("Invalid PNG magic header in " + rel + " at byte " + i, pngMagic[i], data[i]);
            }
        }
    }

    @Test
    public void testSoundsJsonAndHeartbeatOggAreValid1710Assets() throws IOException {
        Path soundsJson = MAIN_RES_ROOT.resolve("assets/firstaid/sounds.json");
        assertTrue("sounds.json must exist", Files.isRegularFile(soundsJson));

        String raw = new String(Files.readAllBytes(soundsJson), StandardCharsets.UTF_8);
        JsonObject root = new JsonParser().parse(raw)
            .getAsJsonObject();
        assertTrue("sounds.json must define debuff.heartbeat", root.has("debuff.heartbeat"));

        JsonObject heartbeat = root.getAsJsonObject("debuff.heartbeat");
        assertEquals(
            "1.7.10 sounds.json must specify category 'player'",
            "player",
            heartbeat.get("category")
                .getAsString());

        JsonArray sounds = heartbeat.getAsJsonArray("sounds");
        assertNotNull(sounds);
        boolean foundHeartbeatSound = false;
        for (JsonElement el : sounds) {
            if ("firstaid:heartbeat".equals(el.getAsString())) {
                foundHeartbeatSound = true;
                break;
            }
        }
        assertTrue("debuff.heartbeat must reference 'firstaid:heartbeat'", foundHeartbeatSound);

        Path ogg = MAIN_RES_ROOT.resolve("assets/firstaid/sounds/heartbeat.ogg");
        assertTrue("heartbeat.ogg must exist", Files.isRegularFile(ogg));
        byte[] data = Files.readAllBytes(ogg);
        assertTrue("heartbeat.ogg must not be empty", data.length > 4);
        assertEquals(
            "heartbeat.ogg must start with OggS magic header",
            "OggS",
            new String(data, 0, 4, StandardCharsets.US_ASCII));
    }
}
