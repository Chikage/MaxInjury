package icu.ringona.maxinjury;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeBitmapFontData;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Scaling;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Landscape menus, HUD and editor are laid out in the same logical units on both platforms. */
final class GameUi {
    private enum Overlay { NONE, ADD, SETTINGS }
    private static final Color GOLD = Color.valueOf("ffdb55ff");
    private static final Color PALE = Color.valueOf("eff3f6ff");
    private static final Color GREEN = Color.valueOf("a8fb8eff");
    final Stage stage = new Stage(new ExtendViewport(560, 320));
    private final MaxInjuryGame game;
    private final GameText text;
    private final Texture white;
    private final TextureRegionDrawable pixel;
    private final Map<String, Texture> art = new HashMap<>();
    private final UiFont bodyFont = new UiFont("NotoSansSC-Regular.otf");
    private final UiFont displayFont = new UiFont("CrashcutSC-Display.ttf");
    private final Drawable panel, ink, press, row, selected, menuFrame;
    private Overlay overlay = Overlay.NONE;
    private int safeTop, safeLeft, safeBottom, safeRight;
    private Label score, swipes, glassCount, medalTarget;
    private Image finish;
    private StatusMeter power, fuel, weightless;
    private Jetpad stick;
    private Button setButton;
    private int lastDamage, lastSwipes, lastDirection, lastMedal;
    private int lastGlassCount;
    private String draftName, draftSwipes;

    GameUi(MaxInjuryGame game) {
        this.game = game;
        text = game.text;
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        white = new Texture(pixmap);
        pixmap.dispose();
        pixel = new TextureRegionDrawable(new TextureRegion(white));
        panel = tint("182531ee");
        ink = tint("101820dc");
        press = tint("526374ff");
        row = tint("293d50f9");
        selected = tint("a4baceff");
        // Reuse only the lettering-free parts of the original metal button, not its English caption.
        Texture strip = texture("fe_play_main");
        NinePatch frame = new NinePatch(null, null, null,
                new TextureRegion(strip, 33, 0, 6, 32), new TextureRegion(strip, 39, 0, 60, 32),
                new TextureRegion(strip, 217, 0, 6, 32), null, null, null);
        frame.setPadding(0, 0, 0, 0);
        menuFrame = new NinePatchDrawable(frame);
    }

    // Keep both atlases incremental: the editor accepts names beyond the display font's subset.
    private static final class UiFont {
        final FreeTypeFontGenerator generator;
        final FreeTypeBitmapFontData data = new FreeTypeBitmapFontData();
        final BitmapFont bitmap;

        UiFont(String file) {
            generator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/" + file));
            FreeTypeFontParameter p = new FreeTypeFontParameter();
            p.size = 32;
            p.characters = " ?0123456789";
            p.incremental = true;
            p.kerning = false;
            p.minFilter = p.magFilter = Texture.TextureFilter.Linear;
            bitmap = generator.generateFont(p, data);
            bitmap.setUseIntegerPositions(false);
        }

        void dispose() {
            bitmap.dispose();
            data.dispose();
            generator.dispose();
        }
    }

    private Drawable tint(String rgba) { return pixel.tint(Color.valueOf(rgba)); }

    private Texture texture(String name) {
        Texture t = art.get(name);
        if (t == null) {
            t = new Texture(Gdx.files.internal("game/" + name + ".png"));
            t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            art.put(name, t);
        }
        return t;
    }

    private Image image(String name) {
        Image image = new Image(new TextureRegionDrawable(new TextureRegion(texture(name))), Scaling.fit);
        image.setTouchable(Touchable.disabled);
        return image;
    }

    private Label label(String text, float size, Color color) {
        return label(text, size, color, bodyFont);
    }

    private Label heading(String text, float size, Color color) {
        for (int i = 0; i < text.length(); i++) {
            if (!displayFont.generator.hasGlyph(text.charAt(i))) return label(text, size, color);
        }
        return label(text, size, color, displayFont);
    }

    private Label label(String text, float size, Color color, UiFont font) {
        Label l = new Label(text, new Label.LabelStyle(font.bitmap, color));
        l.setFontScale(size / 32f);
        l.setTouchable(Touchable.disabled);
        return l;
    }

    private Button button(String title, Runnable fn) {
        return control(title, heading(title, 16, GOLD), ink, fn);
    }

    private Button menuButton(String title, Runnable fn) {
        return control(title, heading(title, 16, GOLD), menuFrame, fn);
    }

    private Button control(String name, Label text, Drawable up, Runnable fn) {
        Button.ButtonStyle style = new Button.ButtonStyle();
        style.up = up;
        style.down = press;
        Button b = new Button(style);
        b.setName(name);
        if (text != null) {
            text.setEllipsis(true);
            text.setAlignment(Align.center);
            b.add(text).minWidth(0).growX().pad(5, 10, 5, 10);
        }
        b.addListener(new ClickListener() {
            @Override public void clicked(InputEvent event, float x, float y) {
                if (b.isDisabled()) return;
                game.audio.play("sound_click", 0.4f);
                fn.run();
            }
        });
        return b;
    }

    private boolean readInsets() {
        int top = Gdx.graphics.getSafeInsetTop(), left = Gdx.graphics.getSafeInsetLeft();
        int bottom = Gdx.graphics.getSafeInsetBottom(), right = Gdx.graphics.getSafeInsetRight();
        boolean changed = safeTop != top || safeLeft != left || safeBottom != bottom || safeRight != right;
        safeTop = top; safeLeft = left; safeBottom = bottom; safeRight = right;
        return changed;
    }

    private float scaleX() { return stage.getWidth() / Math.max(1, Gdx.graphics.getWidth()); }
    private float scaleY() { return stage.getHeight() / Math.max(1, Gdx.graphics.getHeight()); }
    private float usableWidth() { return stage.getWidth() - (safeLeft + safeRight) * scaleX() - 16; }

    private Table layer(int align) {
        Table t = new Table();
        t.setFillParent(true);
        t.pad(7 + safeTop * scaleY(), 8 + safeLeft * scaleX(), 7 + safeBottom * scaleY(), 8 + safeRight * scaleX());
        t.align(align);
        t.setTouchable(Touchable.childrenOnly);
        stage.addActor(t);
        return t;
    }

    private Table card() {
        Table t = new Table();
        t.setBackground(panel);
        t.pad(9);
        t.defaults().space(4);
        return t;
    }

    private ScrollPane scroll(Table list) {
        ScrollPane.ScrollPaneStyle style = new ScrollPane.ScrollPaneStyle();
        style.vScrollKnob = selected;
        ScrollPane pane = new ScrollPane(list, style);
        pane.setScrollingDisabled(true, false);
        pane.setFadeScrollBars(false);
        pane.setOverscroll(false, false);
        stage.setScrollFocus(pane);
        return pane;
    }

    void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
        readInsets();
        build();
    }

    boolean overlayOpen() { return overlay != Overlay.NONE; }
    void closeOverlay() { overlay = Overlay.NONE; }

    void build() {
        if (stick != null) stick.release();
        stage.clear();
        score = swipes = glassCount = medalTarget = null;
        power = fuel = weightless = null;
        finish = null; setButton = null; stick = null;
        lastDamage = lastSwipes = lastMedal = lastGlassCount = -1;
        lastDirection = 2;
        boolean scene = game.screen == MaxInjuryGame.Screen.GAME || game.screen == MaxInjuryGame.Screen.EDITOR;
        if (!scene) {
            Image bg = image("fe_main_512");
            bg.setScaling(Scaling.fill);
            bg.setFillParent(true);
            stage.addActor(bg);
        }
        switch (game.screen) {
            case HOME: home(); break;
            case MODES: modes(); break;
            case OPTIONS: options(); break;
            case LEVELS: levels(); break;
            case GAME:
                if (game.world.state == PlayWorld.State.PAUSED || game.world.state == PlayWorld.State.RESULTS) results();
                else hud();
                break;
            case EDITOR:
                if (overlay == Overlay.ADD) addObjects();
                else if (overlay == Overlay.SETTINGS) settings();
                else editor();
                break;
        }
    }

    private void home() {
        Table menu = new Table();
        menu.defaults().space(6);
        menu.add(image("fe_mi3logo")).size(208, 98).row();
        menu.add(menuButton(text.get("home.play"), () -> {
            if (game.motion.available() && !game.prefs.getBoolean("tilt.configured", false)) game.options(MaxInjuryGame.Screen.MODES);
            else game.show(MaxInjuryGame.Screen.MODES);
        })).size(170, 31).row();
        menu.add(menuButton(text.get("home.editor"), () -> {
            game.mode = "custom";
            game.show(MaxInjuryGame.Screen.LEVELS);
        })).size(170, 31).row();
        menu.add(menuButton(text.get("settings"), () -> game.options(MaxInjuryGame.Screen.HOME))).size(170, 31);
        layer(Align.center).add(menu);
        layer(Align.bottomRight).add(button(text.get(game.audio.muted ? "home.soundOff" : "home.soundOn"), game::toggleSound));
    }

    private void modes() {
        Table menu = new Table();
        menu.defaults().space(10);
        for (String mode : Arrays.asList("tutorial", "challenge", "fun", "custom")) {
            if (mode.equals("custom") && game.custom.isEmpty()) continue;
            menu.add(menuButton(text.modeName(mode), () -> {
                game.mode = mode;
                game.show(MaxInjuryGame.Screen.LEVELS);
            })).size(182, 34).row();
        }
        layer(Align.center).add(menu);
        layer(Align.topLeft).add(menuButton(text.get("back"), game::back)).size(67, 33);
    }

    private void levels() {
        Table group = card(), header = new Table();
        header.add(button(text.get("back"), game::back));
        header.add(heading(text.modeName(game.mode), 23, PALE)).expandX().left().padLeft(15);
        if (game.mode.equals("custom")) header.add(button(text.get("levels.new"), game::newDraft));
        group.add(header).growX().row();
        Table list = new Table();
        list.top().defaults().space(3);
        List<GameData.Level> courses = game.levels();
        for (GameData.Level level : courses) {
            Table line = new Table();
            String displayName = text.levelName(level);
            Button b = control(displayName, null, row, () -> game.open(level, false));
            Label name = heading(displayName, 17, PALE);
            name.setEllipsis(true);
            b.add(name).minWidth(0).growX().left().padLeft(11);
            int best = game.best(level);
            if (best > 0) b.add(heading(Integer.toString(best), 15, GOLD)).padRight(12);
            b.add(label(">", 17, GOLD)).padRight(10);
            line.add(b).growX().height(38);
            if (!level.customID.isEmpty()) line.add(button(text.get("levels.edit"), () -> game.edit(level))).padLeft(4);
            list.add(line).growX().row();
        }
        if (courses.isEmpty()) list.add(label(text.get("levels.empty"), 16, PALE)).padTop(14);
        group.add(scroll(list)).grow().row();
        layer(Align.center).add(group).width(Math.min(570, usableWidth())).growY();
    }

    private void options() {
        Table t = card();
        Table header = new Table();
        header.add(heading(text.get("settings"), 24, GOLD)).expandX().left();
        header.add(label(text.get("settings.language"), 15, PALE)).padRight(8);
        for (GameText.Language language : GameText.Language.values()) {
            boolean current = language == text.language();
            Label name = heading((current ? "● " : "○ ") + language.nativeName, 16, current ? GOLD : PALE);
            Button choice = control(language.nativeName, name, current ? row : ink, () -> game.setLanguage(language));
            choice.setChecked(current);
            choice.setDisabled(current);
            header.add(choice).size(104, 44).space(8);
        }
        t.add(header).growX().row();
        t.add(weightControl()).growX().padBottom(4).row();
        Table tiltControls = new Table();
        tiltControls.add(button(text.get(game.tiltEnabled() ? "settings.tiltOn" : "settings.tiltOff"), game::toggleTilt));
        t.add(tiltControls).row();
        if (game.tiltEnabled()) {
            Label help = label(text.get(game.motion.available() ? "settings.calibrationHint" : "settings.noSensor"), 15, PALE);
            help.setWrap(true);
            help.setAlignment(Align.center);
            t.add(help).growX().pad(4).row();
            tiltControls.add(new TiltMeter()).size(112, 23).pad(0, 12, 0, 12);
            setButton = button(text.get("settings.calibrate"), () -> {
                if (!game.tilt.ready()) return;
                game.tilt.calibrate();
                game.prefs.putFloat("tilt.neutral", game.tilt.neutral).flush();
                help.setText(text.get("settings.calibrated"));
                help.setColor(GOLD);
            });
            tiltControls.add(setButton);
        } else t.add(label(text.get("settings.tiltTutorial"), 15, PALE)).pad(4).row();
        t.add(button(text.get(game.optionsReturn == MaxInjuryGame.Screen.MODES ? "continue" : "done"), game::finishOptions));
        layer(Align.center).add(t).width(Math.min(450, usableWidth()));
    }

    private Table weightControl() {
        Drawable track = tint("526374ff"), thumb = pixel.tint(GOLD);
        track.setMinHeight(4);
        thumb.setMinWidth(14);
        thumb.setMinHeight(24);
        Slider.SliderStyle style = new Slider.SliderStyle(track, thumb);
        style.knobBefore = pixel.tint(GOLD);
        style.knobBefore.setMinHeight(4);
        Slider slider = new Slider(Ragdoll.MIN_WEIGHT_PERCENT, Ragdoll.MAX_WEIGHT_PERCENT, 1, false, style);
        slider.setName(text.get("settings.weight"));
        slider.setValue(game.weightPercent());

        Label value = heading("", 20, GOLD);
        Button less = control(text.get("settings.lighter"), heading("-", 20, GOLD), ink, () -> slider.setValue(slider.getValue() - 1));
        Button more = control(text.get("settings.heavier"), heading("+", 20, GOLD), ink, () -> slider.setValue(slider.getValue() + 1));
        Button reset = button(text.get("settings.resetWeight"), () -> slider.setValue(Ragdoll.DEFAULT_WEIGHT_PERCENT));
        Runnable refresh = () -> {
            int percent = (int) slider.getValue();
            value.setText(percent + "%");
            setEnabled(less, percent > Ragdoll.MIN_WEIGHT_PERCENT);
            setEnabled(more, percent < Ragdoll.MAX_WEIGHT_PERCENT);
            setEnabled(reset, percent != Ragdoll.DEFAULT_WEIGHT_PERCENT);
        };
        refresh.run();
        slider.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                refresh.run();
                if (!slider.isDragging()) game.setWeightPercent((int) slider.getValue());
            }
        });

        Table header = new Table(), adjust = new Table(), section = new Table();
        header.add(label(text.get("settings.weight"), 17, PALE));
        header.add(value).expandX().left().padLeft(8);
        header.add(reset);
        adjust.add(less).size(44);
        adjust.add(label(Ragdoll.MIN_WEIGHT_PERCENT + "%", 13, PALE)).padLeft(8);
        adjust.add(slider).growX().height(44).pad(0, 6, 0, 6);
        adjust.add(label(Ragdoll.MAX_WEIGHT_PERCENT + "%", 13, PALE)).padRight(8);
        adjust.add(more).size(44);
        section.add(header).growX().row();
        section.add(adjust).growX().padTop(2).row();
        Label hint = label(text.get("settings.weightHint"), 14, PALE);
        hint.setWrap(true);
        hint.setAlignment(Align.center);
        section.add(hint).growX().padTop(3);
        return section;
    }

    private static void setEnabled(Button button, boolean enabled) {
        button.setDisabled(!enabled);
        button.getColor().a = enabled ? 1 : .55f;
    }

    private final class TiltMeter extends Widget {
        @Override public void draw(Batch batch, float parentAlpha) {
            float x = getX(), w = getWidth(), h = getHeight() * .65f;
            float y = getY() + (getHeight() - h) / 2, middle = x + w / 2;
            boolean setup = game.screen == MaxInjuryGame.Screen.OPTIONS;
            float edge = Math.max(1, h * .07f);
            float color = batch.getPackedColor();
            batch.setColor(1, 1, 1, .26f * parentAlpha);
            batch.draw(white, x, y, w, h);
            float fill = (w / 2 - edge) * game.tilt.meterFraction();
            batch.setColor(.41f, .90f, .02f, .96f * parentAlpha);
            batch.draw(white, middle + Math.min(0, fill), y + edge, Math.abs(fill), h - 2 * edge);

            float line = setup ? 1 : .05f;
            batch.setColor(line, line, line, .78f * parentAlpha);
            batch.draw(white, x, y, w, edge);
            batch.draw(white, x, y + h - edge, w, edge);
            batch.draw(white, x, y, edge, h);
            batch.draw(white, x + w - edge, y, edge, h);
            batch.draw(white, middle - edge / 2, y, edge, h);
            float tickOffset = (setup ? .15f : .10f) * w;
            for (int side = -1; side <= 1; side += 2) {
                float tick = middle + side * tickOffset - edge / 2;
                batch.draw(white, tick, y, edge, h * .24f);
                batch.draw(white, tick, y + h * .76f, edge, h * .24f);
            }
            batch.setPackedColor(color);
        }
    }

    private void hud() {
        PlayWorld w = game.world;
        Table stats = new Table();
        stats.setBackground(ink);
        stats.pad(3, 7, 3, 7);
        stats.defaults().left();
        if (w.state == PlayWorld.State.PREVIEW) {
            stats.add(heading(text.levelName(w.level), 19, PALE)).row();
            if (w.level.minimum > 0) stats.add(label(text.format("play.target", w.level.minimum), 14, GOLD)).row();
            String hint = text.tutorialHint(w.level);
            if (!hint.isEmpty()) {
                Label instructions = label(hint, 15, PALE);
                instructions.setWrap(true);
                Table tip = new Table();
                tip.setBackground(ink);
                tip.add(instructions).width(Math.min(260, usableWidth() * .52f)).pad(6);
                layer(Align.bottomLeft).add(tip);
            }
            Table starts = new Table();
            starts.defaults().size(100, 36);
            starts.add(button(text.get("play.start"), () -> game.startGame(false))).row();
            starts.add(button(text.get("play.practice"), () -> game.startGame(true))).padTop(4);
            layer(Align.bottomRight).add(starts);
        } else {
            Table line = new Table();
            line.add(heading(text.get("play.score"), 16, GOLD));
            score = heading("", 22, GOLD);
            line.add(score).padLeft(4);
            stats.add(line).row();
            if (w.level.minimum > 0 && !w.practice) {
                medalTarget = label("", 14, PALE);
                stats.add(medalTarget).row();
            }
            Table glass = new Table();
            glass.setName(text.get("prop.glass"));
            glass.add(image("play_glass")).size(36, 18);
            glassCount = label("", 14, PALE);
            glass.add(glassCount);
            stats.add(glass).row();

            Table throwsLeft = new Table();
            Table count = new Table();
            count.add(image("play_swipe")).size(42, 21);
            if (w.practice) {
                count.add(image("play_infinite")).size(23);
                count.setName(text.get("play.practice"));
            } else {
                swipes = label("", 18, PALE);
                count.add(swipes);
            }
            throwsLeft.add(count).row();
            power = new StatusMeter(throwsLeft, "play_powerswipe", "prop.swipepower", false);
            layer(Align.top).add(throwsLeft);
            Table equipment = new Table();
            fuel = new StatusMeter(equipment, "play_jetpack", "prop.jetpack", true);
            weightless = new StatusMeter(equipment, "play_zerogravity", "prop.zerogravity", true);
            layer(Align.bottomLeft).add(equipment);
            stick = new Jetpad(w.jetpack);
            layer(Align.bottomRight).add(stick).size(Math.min(stage.getHeight() * .40f, 137));
            Table bottom = new Table();
            if (w.state == PlayWorld.State.ARMED) {
                Label swipeHint = label(text.get("play.swipeHint"), 16, PALE);
                bottom.add(swipeHint).pad(3, 7, 3, 7);
            }
            if (w.goal != null) {
                finish = image("play_arrow");
                bottom.add(finish).size(25).pad(2);
            }
            if (bottom.hasChildren()) {
                bottom.setBackground(ink);
                layer(Align.bottom).add(bottom);
            }
        }
        layer(Align.topLeft).add(stats);
        Table controls = new Table();
        if (w.state != PlayWorld.State.PREVIEW && game.motion.available() && game.tiltInGame())
            controls.add(new TiltMeter()).size(72, 20).padRight(7);
        Button pause = control(text.get("play.pause"), null, null, game::pauseGame);
        pause.add(image("play_pause")).size(31);
        controls.add(pause).size(38);
        layer(Align.topRight).add(controls);
        updateHud();
    }

    private final class StatusMeter extends Table {
        final Cell<StatusMeter> cell;
        final Label count;
        final ChargeBar bar = new ChargeBar();
        int lastCount = -1;

        StatusMeter(Table parent, String icon, String title, boolean showsCharges) {
            setName(text.get(title));
            setTouchable(Touchable.disabled);
            add(image(icon)).size(23);
            count = showsCharges ? label("", 15, PALE) : null;
            if (count != null) add(count).padLeft(2);
            add(bar).size(64, 16).padLeft(4);
            cell = parent.add(this).left();
            parent.row();
        }

        void update(boolean active, float units) {
            if (isVisible() != active) {
                setVisible(active);
                cell.height(active ? 23 : 0);
                cell.getTable().invalidateHierarchy();
            }
            if (!active) return;
            int charges = (int) Math.ceil(units);
            if (count != null && charges != lastCount) {
                lastCount = charges;
                count.setText("×" + charges);
            }
            bar.fraction = count == null ? units : 1 + units - charges;
        }
    }

    private final class ChargeBar extends Widget {
        float fraction;

        @Override public void draw(Batch batch, float parentAlpha) {
            float color = batch.getPackedColor(), x = getX(), y = getY(), w = getWidth(), h = getHeight();
            batch.setColor(0, 0, 0, .7f * parentAlpha);
            batch.draw(white, x, y, w, h);
            batch.setColor(1, 1, 1, parentAlpha);
            batch.draw(texture("play_metre"), x, y, w, h);
            batch.setColor(1, .59f, 0, parentAlpha);
            batch.draw(white, x + w * 4 / 64, y + h * 3 / 16, w * 55 / 64 * fraction, h * 9 / 16);
            batch.setPackedColor(color);
        }
    }

    private final class Jetpad extends Widget {
        final Jetpack pack;
        private int owner = -1;
        Jetpad(Jetpack pack) {
            this.pack = pack;
            setName(text.get("play.jetpad"));
            addListener(new InputListener() {
                @Override public boolean touchDown(InputEvent e, float x, float y, int pointer, int button) {
                    if (owner != -1) return false;
                    owner = pointer;
                    aim(x, y);
                    return true;
                }
                @Override public void touchDragged(InputEvent e, float x, float y, int pointer) {
                    if (owner == pointer) aim(x, y);
                }
                @Override public void touchUp(InputEvent e, float x, float y, int pointer, int button) {
                    if (owner == pointer) release();
                }
            });
        }
        private void aim(float x, float y) {
            float radius = getWidth() / 2;
            pack.aim((x - radius) / (radius * .75f), (y - radius) / (radius * .75f));
        }
        void release() { owner = -1; pack.aim(0, 0); }
        @Override public void draw(Batch batch, float parentAlpha) {
            float r = getWidth() / 2, knob = r * .25f, travel = r - knob;
            float color = batch.getPackedColor();
            batch.setColor(1, 1, 1, parentAlpha);
            batch.draw(texture("play_thumb"), getX(), getY(), getWidth(), getHeight());
            batch.draw(texture("play_thumbbutton"), getX() + r - knob + travel * pack.right,
                    getY() + r - knob + travel * pack.up, knob * 2, knob * 2);
            batch.setPackedColor(color);
        }
    }

    private void updateHud() {
        PlayWorld w = game.world;
        if (setButton != null) setEnabled(setButton, game.tilt.ready());
        if (score == null || w == null) return;
        if (glassCount != null && w.remainingPanes() != lastGlassCount) {
            lastGlassCount = w.remainingPanes();
            glassCount.setText(lastGlassCount);
        }
        if (w.damage != lastDamage) {
            lastDamage = w.damage;
            score.setText(w.damage);
            int medal = w.damage < w.level.minimum ? 0 : w.damage < w.level.silver ? 1 : 2;
            if (medalTarget != null && medal != lastMedal) {
                lastMedal = medal;
                String key = medal == 0 ? "play.bronze" : medal == 1 ? "play.silver" : "play.gold";
                int target = medal == 0 ? w.level.minimum : medal == 1 ? w.level.silver : w.level.gold;
                medalTarget.setText(text.format(key, target));
            }
        }
        if (swipes != null && w.swipes != lastSwipes) {
            lastSwipes = w.swipes;
            swipes.setText(w.swipes);
            swipes.setName(text.format("play.swipes", w.swipes));
        }
        power.update(w.powered, w.gauge);
        boolean fueled = w.jetpack.fuel > 0;
        fuel.update(fueled, w.jetpack.fuel);
        weightless.update(w.weightless > 0, w.weightless / 5);
        if (stick.isVisible() != fueled) {
            if (!fueled) stick.release();
            stick.setVisible(fueled);
        }
        if (finish == null) return;
        float offset = w.goal.z() - w.doll.torso.z();
        int dir = Math.abs(offset) < .7 ? 0 : offset > 0 ? -1 : 1;
        if (dir != lastDirection) {
            lastDirection = dir;
            finish.setVisible(dir != 0);
            finish.setDrawable(new TextureRegionDrawable(texture(dir < 0 ? "play_arrow_left" : "play_arrow")));
            finish.setName(dir == 0 ? "" : text.get(dir < 0 ? "play.finishLeft" : "play.finishRight"));
            finish.getParent().setVisible(dir != 0 || w.state == PlayWorld.State.ARMED);
        }
    }

    private void results() {
        PlayWorld w = game.world;
        boolean paused = w.state == PlayWorld.State.PAUSED;
        Table result = card();
        String title = paused ? "result.paused" : w.passed ? "result.passed" : "result.failed";
        if (w.practice) title = paused ? "result.practicePaused" : "result.practiceOver";
        result.add(heading(text.get(title), 25, PALE)).row();
        if (!paused && w.practice) {
            result.add(label(text.format("result.damage", w.damage), 17, PALE)).row();
            result.add(label(text.get("result.practiceScores"), 15, PALE)).row();
        } else if (!paused) {
            int total = w.damage + w.bonus;
            if (w.passed) {
                String medal = total >= w.level.gold ? "gold" : total >= w.level.silver ? "silver" : "bronze";
                result.add(image("play_medal" + medal)).size(40).row();
            }
            result.add(label(text.format("result.damage", w.damage), 17, PALE)).row();
            String bonus = "result.bonus";
            if (w.level.swipes > 0 && w.swipes > 0)
                bonus = w.level.automaticFire ? "result.bonusAuto" : "result.bonusRemaining";
            result.add(label(text.format(bonus, w.bonus, w.swipes, w.level.swipes), 16, PALE)).row();
            result.add(heading(text.format("result.total", total), 23, GOLD)).row();
        }
        Table actions = new Table();
        actions.defaults().space(8).height(36);
        if (paused) actions.add(menuButton(text.get("result.resume"), game::resumeGame)).width(96);
        actions.add(menuButton(text.get("result.restart"), () -> game.open(w.level, false))).width(96);
        GameData.Level next = game.nextLevel();
        if (!paused && w.passed && next != null) actions.add(menuButton(text.get("result.next"), () -> game.open(next, false))).width(80);
        actions.add(menuButton(text.get("result.quit"), () -> game.show(MaxInjuryGame.Screen.LEVELS))).width(68);
        result.add(actions).padTop(4).row();
        if (paused) result.add(button(text.get("settings"), () -> game.options(MaxInjuryGame.Screen.GAME)));
        layer(Align.center).add(result);
    }

    private void editor() {
        PlayWorld world = game.world;
        Table tools = new Table();
        tools.setBackground(panel);
        tools.defaults().space(4).pad(2);
        tools.add(button(text.get("editor.save"), () -> game.save(false)));
        tools.add(button(text.get("editor.test"), () -> game.save(true)));
        Label title = label(world.level.name, 17, PALE);
        title.setEllipsis(true);
        tools.add(title).minWidth(30).growX();
        tools.add(button(text.get("settings"), () -> {
            draftName = world.level.name;
            draftSwipes = Integer.toString(world.level.swipes);
            overlay = Overlay.SETTINGS;
            build();
        }));
        tools.add(button(text.get("editor.add"), () -> { overlay = Overlay.ADD; build(); }));
        layer(Align.top).add(tools).growX();
        Table toolsBottom = new Table();
        toolsBottom.setBackground(ink);
        toolsBottom.defaults().pad(3);
        if (game.adding != null) {
            toolsBottom.add(label(text.format("editor.place", text.propName(game.adding)), 15, PALE));
            toolsBottom.add(button(text.get("cancel"), () -> { game.adding = null; build(); }));
        } else if (game.selection >= 0) {
            GameData.Placement p = world.level.objects.get(game.selection);
            toolsBottom.add(label(text.propName(p.kind), 15, PALE));
            if (!p.kind.equals("ragdoll_max")) {
                toolsBottom.add(button(text.get("editor.rotate"), () -> {
                    p.pose = p.pose.turned((float) Math.PI / 12);
                    game.replaceWorld(world.level, true);
                    build();
                }));
                toolsBottom.add(button(text.get("editor.remove"), () -> {
                    world.level.objects.remove(game.selection);
                    game.selection = -1;
                    game.replaceWorld(world.level, true);
                    build();
                }));
            }
        } else toolsBottom.add(label(text.get("editor.dragHint"), 15, PALE));
        layer(Align.bottom).add(toolsBottom);
    }

    private void addObjects() {
        Table group = card();
        group.add(heading(text.get("editor.addObject"), 22, GOLD)).row();
        Table list = new Table();
        list.top().defaults().space(3);
        List<String> kinds = new ArrayList<>(game.data.props.keySet());
        kinds.removeAll(Arrays.asList("background", "ground", "ragdoll_max"));
        Collections.sort(kinds);
        for (String kind : kinds) {
            list.add(button(text.propName(kind), () -> {
                game.adding = kind;
                game.selection = -1;
                closeOverlay();
                build();
            })).growX().height(34).row();
        }
        group.add(scroll(list)).grow().row();
        group.add(button(text.get("cancel"), () -> { closeOverlay(); build(); }));
        layer(Align.center).add(group).width(340).growY();
    }

    private void settings() {
        Table box = card();
        box.add(heading(text.get("editor.settings"), 23, GOLD)).colspan(2).row();
        box.add(label(text.get("editor.name"), 16, PALE)).left();
        box.add(button(draftName, () -> editText(false))).width(202).row();
        box.add(label(text.get("editor.swipes"), 16, PALE)).left();
        box.add(button(draftSwipes, () -> editText(true))).width(202).row();
        box.add(button(text.get("cancel"), () -> { closeOverlay(); build(); }));
        box.add(button(text.get("done"), () -> {
            game.world.level.name = draftName.trim().isEmpty() ? text.get("editor.myLevel") : draftName.trim();
            game.world.level.swipes = Integer.parseInt(draftSwipes);
            closeOverlay();
            build();
        }));
        layer(Align.center).add(box);
    }

    private void editText(boolean count) {
        GameData.Level edited = game.world.level;
        Gdx.input.getTextInput(new Input.TextInputListener() {
            @Override public void input(String value) {
                Gdx.app.postRunnable(() -> {
                    if (game.world == null || game.world.level != edited || overlay != Overlay.SETTINGS) return;
                    if (count) {
                        String digits = value.trim();
                        if (!digits.matches("[0-9]{1,2}")) return;
                        draftSwipes = Integer.toString(Integer.parseInt(digits));
                    } else draftName = value.trim();
                    build();
                });
            }
            @Override public void canceled() {}
        }, text.get(count ? "editor.swipeRange" : "editor.name"), count ? draftSwipes : draftName, "",
                count ? Input.OnscreenKeyboardType.NumberPad : Input.OnscreenKeyboardType.Default);
    }

    void draw() {
        if (readInsets()) build();
        updateHud();
        stage.getViewport().apply();
        stage.act(Math.min(Gdx.graphics.getDeltaTime(), .1f));
        stage.draw();
    }

    void dispose() {
        if (stick != null) stick.release();
        stage.dispose();
        bodyFont.dispose();
        displayFont.dispose();
        for (Texture t : art.values()) t.dispose();
        white.dispose();
    }
}
