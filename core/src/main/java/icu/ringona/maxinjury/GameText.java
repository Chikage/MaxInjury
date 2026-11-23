package icu.ringona.maxinjury;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.I18NBundle;
import java.util.Locale;
import java.util.Set;

/** Localizes display text while keeping the catalog IDs used by scores and saved levels intact. */
final class GameText {
    enum Language {
        CHINESE(Locale.CHINESE, "简体中文"),
        ENGLISH(Locale.ENGLISH, "English");

        final Locale locale;
        final String nativeName;

        Language(Locale locale, String nativeName) {
            this.locale = locale;
            this.nativeName = nativeName;
        }

        static Language fromCode(String code) {
            for (Language language : values()) {
                if (language.locale.getLanguage().equals(code)) return language;
            }
            return CHINESE;
        }
    }

    private final FileHandle base;
    private I18NBundle bundle;
    private Set<String> keys;

    GameText(FileHandle base, Language language) {
        this.base = base;
        setLanguage(language);
    }

    void setLanguage(Language language) {
        bundle = I18NBundle.createBundle(base, language.locale, "UTF-8");
        keys = bundle.keys();
    }

    Language language() {
        return Language.fromCode(bundle.getLocale().getLanguage());
    }

    String get(String key) { return bundle.get(key); }

    String format(String key, Object... values) { return bundle.format(key, values); }

    private String getOrDefault(String key, String fallback) {
        return keys.contains(key) ? get(key) : fallback;
    }

    String modeName(String mode) { return getOrDefault("mode." + mode, mode); }

    String propName(String kind) { return getOrDefault("prop." + kind, kind); }

    String levelName(GameData.Level level) {
        return level.mode.equals("custom") ? level.name : getOrDefault("level." + level.name, level.name);
    }

    String tutorialHint(GameData.Level level) {
        return level.mode.equals("tutorial") ? getOrDefault("hint." + level.name, "") : "";
    }
}
