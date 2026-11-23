package icu.ringona.maxinjury;

import static org.junit.Assert.*;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.I18NBundle;
import java.awt.Font;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.BeforeClass;
import org.junit.Test;

public class GameTextTest {
    private static final FileHandle BUNDLE = new FileHandle("assets/i18n/game");
    private static GameData data;
    private static GameText chinese, english;

    @BeforeClass public static void loadCatalog() throws Exception {
        Path assets = Path.of("assets", "game");
        data = new GameData(Files.readString(assets.resolve("levels.json")),
                Files.readString(assets.resolve("effects.json")));
        chinese = new GameText(BUNDLE, GameText.Language.CHINESE);
        english = new GameText(BUNDLE, GameText.Language.ENGLISH);
    }

    @Test public void bothLanguagesCoverTheCatalogAndKeepScoreIds() throws Exception {
        for (GameData.Level level : data.levels) {
            String id = level.id();
            assertChinese(id, chinese.levelName(level));
            assertEquals(id, english.levelName(level));
            assertChinese(level.mode, chinese.modeName(level.mode));
            assertNotEquals(level.mode, english.modeName(level.mode));
            if (level.mode.equals("tutorial")) {
                assertChinese(id, chinese.tutorialHint(level));
                assertFalse(id, english.tutorialHint(level).isEmpty());
            }
            assertEquals(id, level.id());
            assertEquals(id, level.json().getString("name"));
        }
        assertChinese("custom", chinese.modeName("custom"));
        assertEquals("Custom Levels", english.modeName("custom"));
        for (String kind : data.props.keySet()) {
            assertChinese(kind, chinese.propName(kind));
            assertNotEquals(kind, english.propName(kind));
        }
    }

    @Test public void bothBundlesCoverTheInterfaceAndFitTheDisplayFont() throws Exception {
        Font face = Font.createFont(Font.TRUETYPE_FONT, Path.of("assets/fonts/CrashcutSC-Display.ttf").toFile());
        assertEquals("CrashcutSC-Display", face.getPSName());
        assertEquals(-1, face.canDisplayUpTo("○ ● 简体中文 English 0123456789"));
        Set<String> commonKeys = I18NBundle.createBundle(BUNDLE, chinese.language().locale).keys();
        commonKeys.removeIf(key -> key.startsWith("level."));
        assertEquals(commonKeys, I18NBundle.createBundle(BUNDLE, english.language().locale).keys());
        for (GameText text : new GameText[]{chinese, english}) {
            for (String key : commonKeys) assertEquals(key, -1, face.canDisplayUpTo(text.get(key)));
            for (GameData.Level level : data.levels) {
                assertEquals(level.name, -1, face.canDisplayUpTo(text.levelName(level)));
            }
        }
    }

    @Test public void switchesLiveAndRestoresFromAStablePreferenceCode() {
        assertEquals(GameText.Language.CHINESE, GameText.Language.fromCode(""));
        assertEquals(GameText.Language.CHINESE, GameText.Language.fromCode("unknown"));
        GameText text = new GameText(BUNDLE, GameText.Language.fromCode("en"));
        assertEquals("Settings", text.get("settings"));
        assertEquals("Swipe bonus (9/10 left): 4252", text.format("result.bonusRemaining", 4252, 9, 10));
        text.setLanguage(GameText.Language.fromCode("zh"));
        assertEquals("设置", text.get("settings"));
        assertEquals("滑动奖励（剩余 9/10 次）：4252", text.format("result.bonusRemaining", 4252, 9, 10));
    }

    @Test public void customNamesAreNeverTranslatedEvenWhenTheyMatchCatalogNames() throws Exception {
        GameData.Level draft = data.blank.copy();
        draft.customID = "custom-id";
        for (String name : new String[]{"My Level 1", "Tutorial-4 Tilt", "我设计的关卡"}) {
            draft.name = name;
            assertEquals(name, chinese.levelName(draft));
            assertEquals(name, english.levelName(draft));
            assertEquals("", english.tutorialHint(draft));
            assertEquals(name, draft.json().getString("name"));
            assertEquals("custom-id", draft.id());
        }
    }

    private static void assertChinese(String id, String text) {
        assertTrue(id, text.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN));
    }
}
