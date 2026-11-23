package icu.ringona.maxinjury;

import static org.junit.Assert.*;

import java.awt.Font;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.BeforeClass;
import org.junit.Test;

public class GameTextTest {
    private static GameData data;

    @BeforeClass public static void loadCatalog() throws Exception {
        Path assets = Path.of("assets", "game");
        data = new GameData(Files.readString(assets.resolve("levels.json")),
                Files.readString(assets.resolve("effects.json")));
    }

    @Test public void everyBundledLevelModeAndPropHasAChineseDisplayName() throws Exception {
        for (GameData.Level level : data.levels) {
            String id = level.id();
            assertChinese(id, GameText.levelName(level));
            assertChinese(level.mode, GameText.modeName(level.mode));
            assertEquals(id, level.id());
            assertEquals(id, level.json().getString("name"));
        }
        assertChinese("custom", GameText.modeName("custom"));
        for (String kind : data.props.keySet()) assertChinese(kind, GameText.propName(kind));
    }

    @Test public void displayFaceCoversCatalogAndScoreboard() throws Exception {
        Font face = Font.createFont(Font.TRUETYPE_FONT, Path.of("assets/fonts/CrashcutSC-Display.ttf").toFile());
        assertEquals("CrashcutSC-Display", face.getPSName());
        assertEquals(-1, face.canDisplayUpTo("开始游戏关卡编辑器设置总分：0123456789"));
        for (GameData.Level level : data.levels) {
            assertEquals(level.name, -1, face.canDisplayUpTo(GameText.levelName(level)));
            assertEquals(level.mode, -1, face.canDisplayUpTo(GameText.modeName(level.mode)));
        }
        for (String kind : data.props.keySet()) assertEquals(kind, -1, face.canDisplayUpTo(GameText.propName(kind)));
    }

    @Test public void customNamesAreNeverTranslatedEvenWhenTheyMatchCatalogNames() throws Exception {
        GameData.Level draft = data.blank.copy();
        draft.customID = "custom-id";
        for (String name : new String[]{"My Level 1", "Tutorial-4 Tilt", "我设计的关卡"}) {
            draft.name = name;
            assertEquals(name, GameText.levelName(draft));
            assertEquals(name, draft.json().getString("name"));
            assertEquals("custom-id", draft.id());
        }
    }

    private static void assertChinese(String id, String text) {
        assertTrue(id, text.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN));
    }
}
