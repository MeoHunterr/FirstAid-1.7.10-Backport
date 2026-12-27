package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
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
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.junit.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Phase 8B strict integrity tests for all 5 language files (en_US, de_DE, zh_CN, fr_FR, ru_RU),
 * Java translation key coverage, textures, sounds.json, heartbeat.ogg, and mcmod.info.
 */
public class Parity1122LangAndAssetsIntegrityTest {

    private static final Path MAIN_JAVA_ROOT = Paths.get("src/main/java");
    private static final Path MAIN_RES_ROOT = Paths.get("src/main/resources");
    private static final Path REF1122_RES_ROOT = Paths.get("ref1.12.2/src/main/resources");
    private static final Path REF1112_RES_ROOT = Paths.get("ref/FirstAid-1.11.2/src/main/resources");

    private static final Pattern MOD_LANG_KEY_LITERAL = Pattern.compile(
        "\"(firstaid\\.(?:config|tooltip|tutorial|specificarmor)[A-Za-z0-9_.-]*|gui\\.(?:head|body|left_arm|right_arm|left_leg|right_leg|left_foot|right_foot|apply_hint|morphine_left|active_item|next_heal|no_sleep_heal|sleep_heal_amount)|keybinds\\.[A-Za-z0-9_.-]+|itemGroup\\.firstaid)\"");
    private static final Pattern FORMAT_SPECIFIER = Pattern.compile("%[0-9.$]*[sdfoxeg]");

    @Test
    public void testEveryTranslationKeyReferencedInJavaExistsInEnUsLang() throws IOException {
        Map<String, String> enUs = parseStrictUtf8Lang(MAIN_RES_ROOT.resolve("assets/firstaid/lang/en_US.lang"));
        final Set<String> referencedKeys = new TreeSet<String>();

        Files.walkFileTree(MAIN_JAVA_ROOT, new SimpleFileVisitor<Path>() {

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (!file.toString()
                    .endsWith(".java")) {
                    return FileVisitResult.CONTINUE;
                }
                String src = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                Matcher m = MOD_LANG_KEY_LITERAL.matcher(src);
                while (m.find()) {
                    String key = m.group(1);
                    if (!key.endsWith(".")) {
                        referencedKeys.add(key);
                    }
                }
                return FileVisitResult.CONTINUE;
            }
        });

        assertTrue("Must discover referenced mod lang keys in src/main/java", referencedKeys.size() >= 45);
        List<String> missingInEn = new ArrayList<String>();
        for (String key : referencedKeys) {
            if (!enUs.containsKey(key) || enUs.get(key)
                .trim()
                .isEmpty()) {
                missingInEn.add(key);
            }
            if (key.startsWith("firstaid.config.") && !key.endsWith(".tooltip")) {
                String tt = key + ".tooltip";
                if (!enUs.containsKey(tt) || enUs.get(tt)
                    .trim()
                    .isEmpty()) {
                    missingInEn.add(tt);
                }
            }
        }
        assertTrue("Java references translation key(s) missing in en_US.lang: " + missingInEn, missingInEn.isEmpty());
    }

    @Test
    public void testAllFiveLangFilesValidUtf8NonEmptyNoLostZhCnKeysAndCompleteParity() throws IOException {
        String[][] locales = new String[][] { { "en_US.lang", "en_us.lang" }, { "de_DE.lang", "de_de.lang" },
            { "zh_CN.lang", "zh_cn.lang" }, { "fr_FR.lang", "fr_fr.lang" }, { "ru_RU.lang", "ru_ru.lang" } };

        Map<String, String> enUs = parseStrictUtf8Lang(MAIN_RES_ROOT.resolve("assets/firstaid/lang/en_US.lang"));
        assertFalse("en_US.lang must not be empty", enUs.isEmpty());

        List<String> missingAcrossLocales = new ArrayList<String>();

        for (String[] pair : locales) {
            String srcName = pair[0];
            String refName = pair[1];
            Path srcPath = MAIN_RES_ROOT.resolve("assets/firstaid/lang/" + srcName);
            assertTrue(srcName + " must exist", Files.isRegularFile(srcPath));

            Map<String, String> entries = parseStrictUtf8Lang(srcPath);
            assertFalse(srcName + " must not be empty", entries.isEmpty());

            // 1. Must have 0 keys missing vs corresponding ref1.12.2 locale file
            Path refPath = REF1122_RES_ROOT.resolve("assets/firstaid/lang/" + refName);
            if (Files.isRegularFile(refPath)) {
                Map<String, String> refEntries = parseStrictUtf8Lang(refPath);
                List<String> missingVsRef = new ArrayList<String>();
                for (String refKey : refEntries.keySet()) {
                    if (!entries.containsKey(refKey)) {
                        missingVsRef.add(refKey);
                    }
                }
                assertTrue(
                    srcName + " missing keys from ref1.12.2/" + refName + ": " + missingVsRef,
                    missingVsRef.isEmpty());
            }

            // 2. Format specifier (%s, %d, etc.) count/order parity vs en_US.lang
            for (Map.Entry<String, String> e : entries.entrySet()) {
                assertFalse(
                    "Empty value in " + srcName + " for " + e.getKey(),
                    e.getValue()
                        .trim()
                        .isEmpty());
                if (enUs.containsKey(e.getKey())) {
                    List<String> enSpecs = extractFormatSpecs(enUs.get(e.getKey()));
                    List<String> locSpecs = extractFormatSpecs(e.getValue());
                    assertEquals(
                        "Format specifier mismatch in " + srcName + " for key " + e.getKey(),
                        enSpecs,
                        locSpecs);
                }
            }

            // 3. Check completeness vs en_US.lang (tracks Audit #37 Low [MISSING] untranslated Config GUI keys)
            List<String> missingVsEn = new ArrayList<String>();
            for (String enKey : enUs.keySet()) {
                if (!entries.containsKey(enKey)) {
                    missingVsEn.add(enKey);
                }
            }
            if (!missingVsEn.isEmpty()) {
                missingAcrossLocales
                    .add(srcName + " missing " + missingVsEn.size() + " key(s) vs en_US.lang: " + missingVsEn);
            }
        }

        // 4. zh_CN.lang must NOT lose any still-valid key from ref/FirstAid-1.11.2/zh_cn.lang
        Path zhSrc = MAIN_RES_ROOT.resolve("assets/firstaid/lang/zh_CN.lang");
        Path zhOld = REF1112_RES_ROOT.resolve("assets/firstaid/lang/zh_cn.lang");
        if (Files.isRegularFile(zhOld)) {
            Map<String, String> zhEntries = parseStrictUtf8Lang(zhSrc);
            Map<String, String> oldZhEntries = parseStrictUtf8Lang(zhOld);
            List<String> lostOldZh = new ArrayList<String>();
            for (String oldKey : oldZhEntries.keySet()) {
                if (enUs.containsKey(oldKey) && !zhEntries.containsKey(oldKey)) {
                    lostOldZh.add(oldKey);
                }
            }
            assertTrue("zh_CN.lang lost valid v1.0.0/1.11.2 keys: " + lostOldZh, lostOldZh.isEmpty());
        }

        assertTrue(
            "Audit #37 (Low): Non-English lang files missing keys defined in en_US.lang:\n" + missingAcrossLocales,
            missingAcrossLocales.isEmpty());
    }

    @Test
    public void testAllTexturesAudioSoundsJsonAndMcmodInfoIntegrity() throws IOException {
        // 1. Pixel-exact texture verification against ref1.12.2 + dimensions
        Object[][] pngSpecs = new Object[][] { { "assets/firstaid/logo.png", 400, 400 },
            { "assets/firstaid/textures/gui/show_wounds.png", 256, 256 },
            { "assets/firstaid/textures/gui/simple_health.png", 128, 128 },
            { "assets/firstaid/textures/gui/simple_health_old.png", 128, 128 },
            { "assets/firstaid/textures/items/bandage.png", 16, 16 },
            { "assets/firstaid/textures/items/morphine.png", 16, 16 },
            { "assets/firstaid/textures/items/plaster.png", 16, 16 } };

        for (Object[] spec : pngSpecs) {
            String rel = (String) spec[0];
            int expW = ((Integer) spec[1]).intValue();
            int expH = ((Integer) spec[2]).intValue();
            Path srcPng = MAIN_RES_ROOT.resolve(rel);
            assertTrue("Missing texture: " + rel, Files.isRegularFile(srcPng));

            BufferedImage img = ImageIO.read(srcPng.toFile());
            assertNotNull("Unreadable PNG: " + rel, img);
            assertEquals("Width mismatch for " + rel, expW, img.getWidth());
            assertEquals("Height mismatch for " + rel, expH, img.getHeight());

            Path refPng = REF1122_RES_ROOT.resolve(rel);
            if (Files.isRegularFile(refPng)) {
                BufferedImage refImg = ImageIO.read(refPng.toFile());
                assertNotNull(refImg);
                assertEquals(refImg.getWidth(), img.getWidth());
                assertEquals(refImg.getHeight(), img.getHeight());
                for (int y = 0; y < expH; y++) {
                    for (int x = 0; x < expW; x++) {
                        assertEquals(
                            "Pixel mismatch at (" + x + "," + y + ") in " + rel,
                            refImg.getRGB(x, y),
                            img.getRGB(x, y));
                    }
                }
            }
        }

        // 2. heartbeat.ogg byte-exact match
        Path srcOgg = MAIN_RES_ROOT.resolve("assets/firstaid/sounds/heartbeat.ogg");
        Path refOgg = REF1122_RES_ROOT.resolve("assets/firstaid/sounds/heartbeat.ogg");
        assertTrue("heartbeat.ogg must exist", Files.isRegularFile(srcOgg));
        if (Files.isRegularFile(refOgg)) {
            assertTrue(
                "heartbeat.ogg must match ref1.12.2 byte-for-byte",
                Arrays.equals(Files.readAllBytes(srcOgg), Files.readAllBytes(refOgg)));
        }

        // 3. sounds.json valid 1.7.10 schema with category="player"
        Path soundsJson = MAIN_RES_ROOT.resolve("assets/firstaid/sounds.json");
        JsonObject root = new JsonParser().parse(new String(Files.readAllBytes(soundsJson), StandardCharsets.UTF_8))
            .getAsJsonObject();
        JsonObject hb = root.getAsJsonObject("debuff.heartbeat");
        assertNotNull(hb);
        assertEquals(
            "player",
            hb.get("category")
                .getAsString());
        JsonArray sounds = hb.getAsJsonArray("sounds");
        assertEquals(1, sounds.size());
        assertEquals(
            "firstaid:heartbeat",
            sounds.get(0)
                .getAsString());

        // 4. mcmod.info references logo.png cleanly
        Path mcmod = MAIN_RES_ROOT.resolve("mcmod.info");
        JsonObject mcmodRoot = new JsonParser().parse(new String(Files.readAllBytes(mcmod), StandardCharsets.UTF_8))
            .getAsJsonObject();
        JsonObject modEntry = mcmodRoot.getAsJsonArray("modList")
            .get(0)
            .getAsJsonObject();
        assertEquals(
            "assets/firstaid/logo.png",
            modEntry.get("logoFile")
                .getAsString());
    }

    private static Map<String, String> parseStrictUtf8Lang(Path path) throws IOException {
        byte[] raw = Files.readAllBytes(path);
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);
        String decoded;
        try {
            decoded = decoder.decode(ByteBuffer.wrap(raw))
                .toString();
        } catch (CharacterCodingException e) {
            throw new AssertionError("Invalid UTF-8 encoding in " + path + ": " + e.getMessage(), e);
        }
        assertFalse("UTF-8 replacement character found in " + path, decoded.contains("\uFFFD"));

        Map<String, String> map = new HashMap<String, String>();
        Set<String> duplicates = new HashSet<String>();
        for (String rawLine : decoded.split("\\r?\\n")) {
            String line = rawLine.trim();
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
        assertTrue("Duplicate keys in " + path + ": " + duplicates, duplicates.isEmpty());
        return map;
    }

    private static List<String> extractFormatSpecs(String text) {
        List<String> specs = new ArrayList<String>();
        String withoutEscapedPercent = text.replace("%%", "");
        Matcher m = FORMAT_SPECIFIER.matcher(withoutEscapedPercent);
        while (m.find()) {
            specs.add(m.group());
        }
        return specs;
    }
}
