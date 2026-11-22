package icu.ringona.maxinjury;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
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
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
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
    private final Texture white;
    private final TextureRegionDrawable pixel;
    private final Map<String, Texture> art = new HashMap<>();
    private final BitmapFont font = new BitmapFont();
    private FreeTypeFontGenerator unicodeGenerator;
    private FreeTypeBitmapFontData unicodeData;
    private BitmapFont unicodeFont;
    private final Drawable panel, ink, press, row, selected;
    private Overlay overlay = Overlay.NONE;
    private int safeTop, safeLeft, safeBottom, safeRight;
    private Label score, swipes, fuel, power, finish, calibration;
    private Table fuelRow;
    private Cell<Label> powerCell;
    private Cell<Table> fuelCell;
    private Jetpad stick;
    private Button setButton;
    private int lastDamage, lastSwipes, lastTenths, lastPower, lastDirection;
    private String draftName, draftSwipes;

    GameUi(MaxInjuryGame game) {
        this.game = game;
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
        font.setUseIntegerPositions(false);
        font.getRegion().getTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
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
        BitmapFont selectedFont = fontFor(text);
        Label l = new Label(text, new Label.LabelStyle(selectedFont, color));
        l.setFontScale(size / (selectedFont == font ? 16f : 32f));
        l.setTouchable(Touchable.disabled);
        return l;
    }

    private BitmapFont fontFor(String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (!Character.isISOControl(ch) && font.getData().getGlyph(ch) == null) {
                if (unicodeFont == null) {
                    unicodeGenerator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/NotoSansSC-Regular.otf"));
                    unicodeData = new FreeTypeBitmapFontData();
                    FreeTypeFontParameter p = new FreeTypeFontParameter();
                    p.size = 32;
                    p.characters = " ?";
                    p.incremental = true;
                    p.kerning = false;
                    p.minFilter = p.magFilter = Texture.TextureFilter.Linear;
                    unicodeFont = unicodeGenerator.generateFont(p, unicodeData);
                    unicodeFont.setUseIntegerPositions(false);
                }
                return unicodeFont;
            }
        }
        return font;
    }

    private Button button(String title, Runnable fn) {
        return control(title, label(title, 16, GOLD), ink, fn);
    }

    private Button artButton(String asset, String title, float w, float h, Runnable fn) {
        Button b = control(title, null, null, fn);
        b.add(image(asset)).size(w, h);
        return b;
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
        score = swipes = fuel = power = finish = calibration = null;
        setButton = null; fuelRow = null; stick = null;
        powerCell = null; fuelCell = null;
        lastDamage = lastSwipes = lastTenths = lastPower = -1;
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
        menu.add(image("fe_mi2logo")).size(208, 98).row();
        menu.add(artButton("fe_play_main", "Play", 228, 31, () -> {
            if (game.motion.available() && !game.prefs.getBoolean("tilt.configured", false)) game.options(MaxInjuryGame.Screen.MODES);
            else game.show(MaxInjuryGame.Screen.MODES);
        })).row();
        menu.add(artButton("fe_editor", "Level Editor", 228, 31, () -> {
            game.mode = "custom";
            game.show(MaxInjuryGame.Screen.LEVELS);
        })).row();
        menu.add(artButton("fe_options", "Options", 228, 31, () -> game.options(MaxInjuryGame.Screen.HOME)));
        layer(Align.center).add(menu);
        layer(Align.bottomRight).add(button(game.audio.muted ? "Sound off" : "Sound on", game::toggleSound));
    }

    private void modes() {
        Table menu = new Table();
        menu.defaults().space(10);
        String[][] modes = {{"tutorial", "fe_tutorial", "Tutorial"}, {"challenge", "fe_challengemode", "Challenge"},
                {"fun", "fe_funmode", "Fun"}, {"custom", "fe_custom", "Custom"}};
        for (String[] item : modes) {
            if (item[0].equals("custom") && game.custom.isEmpty()) continue;
            menu.add(artButton(item[1], item[2], item[0].equals("custom") ? 92 : 245, 34, () -> {
                game.mode = item[0];
                game.show(MaxInjuryGame.Screen.LEVELS);
            })).row();
        }
        layer(Align.center).add(menu);
        layer(Align.topLeft).add(artButton("fe_back", "Back", 67, 33, game::back));
    }

    private void levels() {
        Table group = card(), header = new Table();
        header.add(button("Back", game::back));
        String title = game.mode.equals("custom") ? "Custom levels" : Character.toUpperCase(game.mode.charAt(0)) + game.mode.substring(1);
        header.add(label(title, 23, PALE)).expandX().left().padLeft(15);
        if (game.mode.equals("custom")) header.add(button("New level", game::newDraft));
        group.add(header).growX().row();
        Table list = new Table();
        list.top().defaults().space(3);
        List<GameData.Level> courses = game.levels();
        for (GameData.Level level : courses) {
            Table line = new Table();
            Button b = control(level.name, null, row, () -> game.open(level, false));
            Label name = label(level.name, 17, PALE);
            name.setEllipsis(true);
            b.add(name).minWidth(0).growX().left().padLeft(11);
            int best = game.best(level);
            if (best > 0) b.add(label(Integer.toString(best), 15, GOLD)).padRight(12);
            b.add(label(">", 17, GOLD)).padRight(10);
            line.add(b).growX().height(38);
            if (!level.customID.isEmpty()) line.add(button("Edit", () -> game.edit(level))).padLeft(4);
            list.add(line).growX().row();
        }
        if (courses.isEmpty()) list.add(label("Create a level to play it here.", 16, PALE)).padTop(14);
        group.add(scroll(list)).grow().row();
        layer(Align.center).add(group).width(Math.min(570, usableWidth())).growY();
    }

    private void options() {
        Table t = card();
        t.add(label("Tilt Control", 26, GOLD)).row();
        t.add(button(game.tiltEnabled() ? "Tilt control on" : "Tilt control off", game::toggleTilt)).row();
        if (game.tiltEnabled()) {
            Label help = label(game.motion.available() ? "Hold your device in your usual playing position, then tap Set." : "No motion sensor available.", 15, PALE);
            help.setWrap(true);
            help.setAlignment(Align.center);
            t.add(help).width(275).pad(5).row();
            Table controls = new Table();
            controls.add(new TiltMeter()).size(134, 23).padRight(12);
            setButton = button("Set", () -> {
                if (!game.tilt.ready()) return;
                game.tilt.calibrate();
                game.prefs.putFloat("tilt.neutral", game.tilt.neutral).flush();
                calibration.setText("Neutral position saved.");
            });
            controls.add(setButton);
            t.add(controls).row();
            calibration = label("", 14, GOLD);
            t.add(calibration).height(17).row();
        } else t.add(label("The tilt tutorial always uses tilt control.", 15, PALE)).pad(4).row();
        t.add(button(game.optionsReturn == MaxInjuryGame.Screen.MODES ? "Continue" : "Done", game::finishOptions));
        layer(Align.center).add(t).width(335);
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
            stats.add(label(w.level.name, 19, PALE)).row();
            if (w.level.minimum > 0) stats.add(label("Target   " + w.level.minimum, 14, GOLD)).row();
            String hint = tutorialHint(w.level.name);
            if (w.level.mode.equals("tutorial") && !hint.isEmpty()) {
                Label text = label(hint, 15, PALE);
                text.setWrap(true);
                Table tip = new Table();
                tip.setBackground(ink);
                tip.add(text).width(Math.min(260, usableWidth() * .52f)).pad(6);
                layer(Align.bottomLeft).add(tip);
            }
            layer(Align.bottomRight).add(button("Start", game::startGame)).size(82, 36);
        } else {
            Table line = new Table();
            line.add(image("play_score")).size(49, 24);
            score = label("", 22, GOLD);
            line.add(score).padLeft(4);
            stats.add(line).row();
            swipes = label("", 14, PALE);
            stats.add(swipes).row();
            power = label("", 14, GOLD);
            powerCell = stats.add(power);
            stats.row();
            fuelRow = new Table();
            fuelRow.add(image("play_jetpack")).size(18, 18).padRight(4);
            fuel = label("", 14, GOLD);
            fuelRow.add(fuel);
            // Fuel can be collected after the HUD was constructed.
            fuelCell = stats.add(fuelRow);
            stats.row();
            stick = new Jetpad(w.jetpack);
            layer(Align.bottomRight).add(stick).size(Math.min(stage.getHeight() * .40f, 137));
            Table bottom = new Table();
            if (w.state == PlayWorld.State.ARMED) {
                Label swipeHint = label("Swipe Max", 16, PALE);
                bottom.add(swipeHint).pad(3, 7, 3, 7);
            }
            finish = label("", 14, GREEN);
            bottom.add(finish).pad(3);
            bottom.setBackground(ink);
            layer(Align.bottom).add(bottom);
        }
        layer(Align.topLeft).add(stats);
        Table controls = new Table();
        if (w.state != PlayWorld.State.PREVIEW && game.motion.available() && game.tiltInGame())
            controls.add(new TiltMeter()).size(72, 20).padRight(7);
        controls.add(artButton("play_pause", "Pause", 31, 31, game::pauseGame)).size(38);
        layer(Align.topRight).add(controls);
        updateHud();
    }

    private static String tutorialHint(String level) {
        switch (level) {
            case "Tutorial-1 Swipes": return "Drag to look around. Pinch to zoom. After Start, swipe across Max toward the flag.";
            case "Tutorial-2 More Swipes": return "Reach the flag and the target score. Unused swipes earn a bonus.";
            case "Tutorial-3 Ground": return "Score points on impact. The run ends when Max comes to rest.";
            case "Tutorial-4 Tilt": return "As Max falls, lower either side of your device to pull him that way.";
            case "Tutorial-5 Pickups": return "Yellow pickups add a swipe. Red pickups power up your next swipe.";
            case "Tutorial-6 Weapons": return "Drag the boxing glove to aim it, then tap to activate it.";
            case "Tutorial-7 Bombs": return "Touch a bomb with Max to light its fuse. Black bombs roll. Red bombs stay in place.";
            default: return "";
        }
    }

    private final class Jetpad extends Widget {
        final Jetpack pack;
        private int owner = -1;
        Jetpad(Jetpack pack) {
            this.pack = pack;
            setName("Jetpack control");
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
        if (setButton != null) {
            boolean ready = game.tilt.ready();
            setButton.setDisabled(!ready);
            setButton.getColor().a = ready ? 1 : .55f;
        }
        if (score == null || w == null) return;
        if (w.damage != lastDamage) { lastDamage = w.damage; score.setText(w.damage); }
        if (w.swipes != lastSwipes) { lastSwipes = w.swipes; swipes.setText("Swipes  " + w.swipes); }
        if (power.isVisible() != w.powered) {
            power.setVisible(w.powered);
            powerCell.height(w.powered ? power.getPrefHeight() : 0);
            powerCell.getTable().invalidateHierarchy();
        }
        int percent = Math.round(w.gauge * 100);
        if (w.powered && percent != lastPower) { lastPower = percent; power.setText("Power  " + percent + "%"); }
        boolean fueled = w.jetpack.fuel > 0;
        if (stick.isVisible() != fueled) {
            if (!fueled) stick.release();
            stick.setVisible(fueled);
            fuelRow.setVisible(fueled);
            fuelCell.height(fueled ? 18 : 0);
            fuelCell.getTable().invalidateHierarchy();
        }
        int tenths = (int) Math.ceil(w.jetpack.fuel * 10);
        if (fueled && tenths != lastTenths) {
            lastTenths = tenths;
            fuel.setText("Fuel  " + tenths / 10 + "." + tenths % 10);
        }
        int dir = w.goal == null || Math.abs(w.goal.z() - w.doll.torso.z()) < .7 ? 0 : w.goal.z() > w.doll.torso.z() ? -1 : 1;
        if (dir != lastDirection) {
            lastDirection = dir;
            finish.setText(dir == 0 ? "" : dir < 0 ? "< Finish" : "Finish >");
        }
    }

    private void results() {
        PlayWorld w = game.world;
        boolean paused = w.state == PlayWorld.State.PAUSED;
        Table result = card();
        result.add(label(paused ? "Paused" : w.passed ? "Level complete" : "Try again", 25, PALE)).row();
        if (!paused) {
            int total = w.damage + w.bonus;
            if (w.passed) {
                String medal = total >= w.level.gold ? "gold" : total >= w.level.silver ? "silver" : "bronze";
                result.add(image("play_medal" + medal)).size(40).row();
            }
            result.add(label("Injury score    " + w.damage, 17, PALE)).row();
            String basis = "";
            if (w.level.swipes > 0 && w.swipes > 0)
                basis = w.level.automaticFire ? " (" + w.swipes + " x 5000)" : " (" + w.swipes + "/" + w.level.swipes + " left)";
            result.add(label("Swipes bonus" + basis + "    " + w.bonus, 16, PALE)).row();
            result.add(label("Final score    " + total, 23, GOLD)).row();
        }
        Table actions = new Table();
        actions.defaults().space(8).height(36);
        if (paused) actions.add(artButton("play_resume", "Resume", 84, 28, game::resumeGame));
        actions.add(artButton("play_restart", "Restart", 84, 28, () -> game.open(w.level, false)));
        GameData.Level next = game.nextLevel();
        if (!paused && w.passed && next != null) actions.add(artButton("play_next", "Next", 63, 28, () -> game.open(next, false)));
        actions.add(artButton("play_quit", "Quit", 63, 28, () -> game.show(MaxInjuryGame.Screen.LEVELS)));
        result.add(actions).padTop(4).row();
        if (paused) result.add(button("Tilt Control", () -> game.options(MaxInjuryGame.Screen.GAME)));
        layer(Align.center).add(result);
    }

    private void editor() {
        PlayWorld world = game.world;
        Table tools = new Table();
        tools.setBackground(panel);
        tools.defaults().space(4).pad(2);
        tools.add(button("Save", () -> game.save(false)));
        tools.add(button("Test", () -> game.save(true)));
        Label title = label(world.level.name, 17, PALE);
        title.setEllipsis(true);
        tools.add(title).minWidth(30).growX();
        tools.add(button("Settings", () -> {
            draftName = world.level.name;
            draftSwipes = Integer.toString(world.level.swipes);
            overlay = Overlay.SETTINGS;
            build();
        }));
        tools.add(button("Add", () -> { overlay = Overlay.ADD; build(); }));
        layer(Align.top).add(tools).growX();
        Table toolsBottom = new Table();
        toolsBottom.setBackground(ink);
        toolsBottom.defaults().pad(3);
        if (game.adding != null) {
            toolsBottom.add(label("Tap to place " + game.adding, 15, PALE));
            toolsBottom.add(button("Cancel", () -> { game.adding = null; build(); }));
        } else if (game.selection >= 0) {
            GameData.Placement p = world.level.objects.get(game.selection);
            toolsBottom.add(label(p.kind, 15, PALE));
            if (!p.kind.equals("ragdoll_max")) {
                toolsBottom.add(button("Rotate 15°", () -> {
                    p.pose = p.pose.turned((float) Math.PI / 12);
                    game.replaceWorld(world.level, true);
                    build();
                }));
                toolsBottom.add(button("Remove", () -> {
                    world.level.objects.remove(game.selection);
                    game.selection = -1;
                    game.replaceWorld(world.level, true);
                    build();
                }));
            }
        } else toolsBottom.add(label("Drag an object to move it. Pinch to zoom.", 15, PALE));
        layer(Align.bottom).add(toolsBottom);
    }

    private void addObjects() {
        Table group = card();
        group.add(label("Add object", 22, GOLD)).row();
        Table list = new Table();
        list.top().defaults().space(3);
        List<String> kinds = new ArrayList<>(game.data.props.keySet());
        kinds.removeAll(Arrays.asList("background", "ground", "ragdoll_max"));
        Collections.sort(kinds);
        for (String kind : kinds) {
            list.add(button(kind, () -> {
                game.adding = kind;
                game.selection = -1;
                closeOverlay();
                build();
            })).growX().height(34).row();
        }
        group.add(scroll(list)).grow().row();
        group.add(button("Cancel", () -> { closeOverlay(); build(); }));
        layer(Align.center).add(group).width(340).growY();
    }

    private void settings() {
        Table box = card();
        box.add(label("Level settings", 23, GOLD)).colspan(2).row();
        box.add(label("Level name", 16, PALE)).left();
        box.add(button(draftName, () -> editText(false))).width(202).row();
        box.add(label("Swipes", 16, PALE)).left();
        box.add(button(draftSwipes, () -> editText(true))).width(202).row();
        box.add(button("Cancel", () -> { closeOverlay(); build(); }));
        box.add(button("Done", () -> {
            game.world.level.name = draftName.trim().isEmpty() ? "My Level" : draftName.trim();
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
        }, count ? "Swipes (0–99)" : "Level name", count ? draftSwipes : draftName, "",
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
        font.dispose();
        if (unicodeFont != null) unicodeFont.dispose();
        if (unicodeData != null) unicodeData.dispose();
        if (unicodeGenerator != null) unicodeGenerator.dispose();
        for (Texture t : art.values()) t.dispose();
        white.dispose();
    }
}
