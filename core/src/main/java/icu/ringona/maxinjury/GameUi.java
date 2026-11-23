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
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.Widget;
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
    private final Texture white;
    private final TextureRegionDrawable pixel;
    private final Map<String, Texture> art = new HashMap<>();
    private final UiFont bodyFont = new UiFont("NotoSansSC-Regular.otf");
    private final UiFont displayFont = new UiFont("CrashcutSC-Display.ttf");
    private final Drawable panel, ink, press, row, selected, menuFrame;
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
        menu.add(menuButton("开始游戏", () -> {
            if (game.motion.available() && !game.prefs.getBoolean("tilt.configured", false)) game.options(MaxInjuryGame.Screen.MODES);
            else game.show(MaxInjuryGame.Screen.MODES);
        })).size(170, 31).row();
        menu.add(menuButton("关卡编辑器", () -> {
            game.mode = "custom";
            game.show(MaxInjuryGame.Screen.LEVELS);
        })).size(170, 31).row();
        menu.add(menuButton("设置", () -> game.options(MaxInjuryGame.Screen.HOME))).size(170, 31);
        layer(Align.center).add(menu);
        layer(Align.bottomRight).add(button(game.audio.muted ? "音效：关" : "音效：开", game::toggleSound));
    }

    private void modes() {
        Table menu = new Table();
        menu.defaults().space(10);
        for (String mode : Arrays.asList("tutorial", "challenge", "fun", "custom")) {
            if (mode.equals("custom") && game.custom.isEmpty()) continue;
            menu.add(menuButton(GameText.modeName(mode), () -> {
                game.mode = mode;
                game.show(MaxInjuryGame.Screen.LEVELS);
            })).size(182, 34).row();
        }
        layer(Align.center).add(menu);
        layer(Align.topLeft).add(menuButton("返回", game::back)).size(67, 33);
    }

    private void levels() {
        Table group = card(), header = new Table();
        header.add(button("返回", game::back));
        header.add(heading(GameText.modeName(game.mode), 23, PALE)).expandX().left().padLeft(15);
        if (game.mode.equals("custom")) header.add(button("新建关卡", game::newDraft));
        group.add(header).growX().row();
        Table list = new Table();
        list.top().defaults().space(3);
        List<GameData.Level> courses = game.levels();
        for (GameData.Level level : courses) {
            Table line = new Table();
            String displayName = GameText.levelName(level);
            Button b = control(displayName, null, row, () -> game.open(level, false));
            Label name = heading(displayName, 17, PALE);
            name.setEllipsis(true);
            b.add(name).minWidth(0).growX().left().padLeft(11);
            int best = game.best(level);
            if (best > 0) b.add(heading(Integer.toString(best), 15, GOLD)).padRight(12);
            b.add(label(">", 17, GOLD)).padRight(10);
            line.add(b).growX().height(38);
            if (!level.customID.isEmpty()) line.add(button("编辑", () -> game.edit(level))).padLeft(4);
            list.add(line).growX().row();
        }
        if (courses.isEmpty()) list.add(label("还没有自定义关卡。点「新建关卡」创建一个吧。", 16, PALE)).padTop(14);
        group.add(scroll(list)).grow().row();
        layer(Align.center).add(group).width(Math.min(570, usableWidth())).growY();
    }

    private void options() {
        Table t = card();
        t.add(heading("倾斜控制", 26, GOLD)).row();
        t.add(button(game.tiltEnabled() ? "倾斜控制：开" : "倾斜控制：关", game::toggleTilt)).row();
        if (game.tiltEnabled()) {
            Label help = label(game.motion.available() ? "用平时的握姿拿稳设备，再点「校准」。" : "此设备没有可用的运动传感器。", 15, PALE);
            help.setWrap(true);
            help.setAlignment(Align.center);
            t.add(help).width(275).pad(5).row();
            Table controls = new Table();
            controls.add(new TiltMeter()).size(134, 23).padRight(12);
            setButton = button("校准", () -> {
                if (!game.tilt.ready()) return;
                game.tilt.calibrate();
                game.prefs.putFloat("tilt.neutral", game.tilt.neutral).flush();
                calibration.setText("已保存当前握姿。");
            });
            controls.add(setButton);
            t.add(controls).row();
            calibration = label("", 14, GOLD);
            t.add(calibration).height(17).row();
        } else t.add(label("倾斜教程中始终启用倾斜控制。", 15, PALE)).pad(4).row();
        t.add(button(game.optionsReturn == MaxInjuryGame.Screen.MODES ? "继续" : "完成", game::finishOptions));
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
            stats.add(heading(GameText.levelName(w.level), 19, PALE)).row();
            if (w.level.minimum > 0) stats.add(label("目标分数：" + w.level.minimum, 14, GOLD)).row();
            String hint = tutorialHint(w.level.name);
            if (w.level.mode.equals("tutorial") && !hint.isEmpty()) {
                Label text = label(hint, 15, PALE);
                text.setWrap(true);
                Table tip = new Table();
                tip.setBackground(ink);
                tip.add(text).width(Math.min(260, usableWidth() * .52f)).pad(6);
                layer(Align.bottomLeft).add(tip);
            }
            Table starts = new Table();
            starts.defaults().size(100, 36);
            starts.add(button("开始", () -> game.startGame(false))).row();
            starts.add(button("练习模式", () -> game.startGame(true))).padTop(4);
            layer(Align.bottomRight).add(starts);
        } else {
            Table line = new Table();
            line.add(heading("得分", 16, GOLD));
            score = heading("", 22, GOLD);
            line.add(score).padLeft(4);
            stats.add(line).row();
            if (w.practice) {
                Table unlimited = new Table();
                unlimited.add(label("剩余滑动：", 14, PALE));
                unlimited.add(image("play_infinite")).size(23);
                stats.add(unlimited).row();
            } else {
                swipes = label("", 14, PALE);
                stats.add(swipes).row();
            }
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
                Label swipeHint = label("划过麦克斯，将他投出", 16, PALE);
                bottom.add(swipeHint).pad(3, 7, 3, 7);
            }
            if (w.goal != null) {
                finish = label("", 14, GREEN);
                bottom.add(finish).pad(3);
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
        Button pause = control("暂停", null, null, game::pauseGame);
        pause.add(image("play_pause")).size(31);
        controls.add(pause).size(38);
        layer(Align.topRight).add(controls);
        updateHud();
    }

    private static String tutorialHint(String level) {
        switch (level) {
            case "Tutorial-1 Swipes": return "拖动画面查看四周，双指捏合缩放。点「开始」后，朝终点旗方向划过麦克斯，将他投出。";
            case "Tutorial-2 More Swipes": return "到达终点旗并取得目标分数即可过关。剩余滑动次数越多，奖励越高。";
            case "Tutorial-3 Ground": return "碰撞可以得分。麦克斯停稳后，本次挑战结束。";
            case "Tutorial-4 Tilt": return "麦克斯下落时，压低设备的左侧或右侧，就能让他向那一侧移动。";
            case "Tutorial-5 Pickups": return "拾取黄色道具可多滑动一次，红色道具能让下一次投掷更有力。";
            case "Tutorial-6 Weapons": return "拖动拳套瞄准，再点一下出拳。";
            case "Tutorial-7 Bombs": return "让麦克斯碰到炸弹即可点燃引信。黑色炸弹会滚动，红色炸弹固定不动。";
            default: return "";
        }
    }

    private final class Jetpad extends Widget {
        final Jetpack pack;
        private int owner = -1;
        Jetpad(Jetpack pack) {
            this.pack = pack;
            setName("喷气背包摇杆");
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
        if (swipes != null && w.swipes != lastSwipes) { lastSwipes = w.swipes; swipes.setText("剩余滑动：" + w.swipes); }
        if (power.isVisible() != w.powered) {
            power.setVisible(w.powered);
            powerCell.height(w.powered ? power.getPrefHeight() : 0);
            powerCell.getTable().invalidateHierarchy();
        }
        int percent = Math.round(w.gauge * 100);
        if (w.powered && percent != lastPower) { lastPower = percent; power.setText("力度：" + percent + "%"); }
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
            fuel.setText("燃料：" + tenths / 10 + "." + tenths % 10);
        }
        if (finish == null) return;
        float offset = w.goal.z() - w.doll.torso.z();
        int dir = Math.abs(offset) < .7 ? 0 : offset > 0 ? -1 : 1;
        if (dir != lastDirection) {
            lastDirection = dir;
            finish.setText(dir == 0 ? "" : dir < 0 ? "← 终点" : "终点 →");
            finish.getParent().setVisible(dir != 0 || w.state == PlayWorld.State.ARMED);
        }
    }

    private void results() {
        PlayWorld w = game.world;
        boolean paused = w.state == PlayWorld.State.PAUSED;
        Table result = card();
        String title = paused ? "已暂停" : w.passed ? "关卡完成" : "未能过关";
        if (w.practice) title = paused ? "练习已暂停" : "练习结束";
        result.add(heading(title, 25, PALE)).row();
        if (!paused && w.practice) {
            result.add(label("伤害分：" + w.damage, 17, PALE)).row();
            result.add(label("练习成绩不计入最高分", 15, PALE)).row();
        } else if (!paused) {
            int total = w.damage + w.bonus;
            if (w.passed) {
                String medal = total >= w.level.gold ? "gold" : total >= w.level.silver ? "silver" : "bronze";
                result.add(image("play_medal" + medal)).size(40).row();
            }
            result.add(label("伤害分：" + w.damage, 17, PALE)).row();
            String basis = "";
            if (w.level.swipes > 0 && w.swipes > 0)
                basis = w.level.automaticFire ? "（" + w.swipes + " × 5000）" : "（剩余 " + w.swipes + "/" + w.level.swipes + " 次）";
            result.add(label("滑动奖励" + basis + "：" + w.bonus, 16, PALE)).row();
            result.add(heading("总分：" + total, 23, GOLD)).row();
        }
        Table actions = new Table();
        actions.defaults().space(8).height(36);
        if (paused) actions.add(menuButton("继续游戏", game::resumeGame)).width(96);
        actions.add(menuButton("重新开始", () -> game.open(w.level, false))).width(96);
        GameData.Level next = game.nextLevel();
        if (!paused && w.passed && next != null) actions.add(menuButton("下一关", () -> game.open(next, false))).width(80);
        actions.add(menuButton("退出", () -> game.show(MaxInjuryGame.Screen.LEVELS))).width(68);
        result.add(actions).padTop(4).row();
        if (paused) result.add(button("倾斜控制", () -> game.options(MaxInjuryGame.Screen.GAME)));
        layer(Align.center).add(result);
    }

    private void editor() {
        PlayWorld world = game.world;
        Table tools = new Table();
        tools.setBackground(panel);
        tools.defaults().space(4).pad(2);
        tools.add(button("保存", () -> game.save(false)));
        tools.add(button("试玩", () -> game.save(true)));
        Label title = label(world.level.name, 17, PALE);
        title.setEllipsis(true);
        tools.add(title).minWidth(30).growX();
        tools.add(button("设置", () -> {
            draftName = world.level.name;
            draftSwipes = Integer.toString(world.level.swipes);
            overlay = Overlay.SETTINGS;
            build();
        }));
        tools.add(button("添加", () -> { overlay = Overlay.ADD; build(); }));
        layer(Align.top).add(tools).growX();
        Table toolsBottom = new Table();
        toolsBottom.setBackground(ink);
        toolsBottom.defaults().pad(3);
        if (game.adding != null) {
            toolsBottom.add(label("点按放置：" + GameText.propName(game.adding), 15, PALE));
            toolsBottom.add(button("取消", () -> { game.adding = null; build(); }));
        } else if (game.selection >= 0) {
            GameData.Placement p = world.level.objects.get(game.selection);
            toolsBottom.add(label(GameText.propName(p.kind), 15, PALE));
            if (!p.kind.equals("ragdoll_max")) {
                toolsBottom.add(button("旋转 15°", () -> {
                    p.pose = p.pose.turned((float) Math.PI / 12);
                    game.replaceWorld(world.level, true);
                    build();
                }));
                toolsBottom.add(button("移除", () -> {
                    world.level.objects.remove(game.selection);
                    game.selection = -1;
                    game.replaceWorld(world.level, true);
                    build();
                }));
            }
        } else toolsBottom.add(label("拖动物件可移动位置，双指捏合可缩放。", 15, PALE));
        layer(Align.bottom).add(toolsBottom);
    }

    private void addObjects() {
        Table group = card();
        group.add(heading("添加物件", 22, GOLD)).row();
        Table list = new Table();
        list.top().defaults().space(3);
        List<String> kinds = new ArrayList<>(game.data.props.keySet());
        kinds.removeAll(Arrays.asList("background", "ground", "ragdoll_max"));
        Collections.sort(kinds);
        for (String kind : kinds) {
            list.add(button(GameText.propName(kind), () -> {
                game.adding = kind;
                game.selection = -1;
                closeOverlay();
                build();
            })).growX().height(34).row();
        }
        group.add(scroll(list)).grow().row();
        group.add(button("取消", () -> { closeOverlay(); build(); }));
        layer(Align.center).add(group).width(340).growY();
    }

    private void settings() {
        Table box = card();
        box.add(heading("关卡设置", 23, GOLD)).colspan(2).row();
        box.add(label("关卡名称", 16, PALE)).left();
        box.add(button(draftName, () -> editText(false))).width(202).row();
        box.add(label("滑动次数", 16, PALE)).left();
        box.add(button(draftSwipes, () -> editText(true))).width(202).row();
        box.add(button("取消", () -> { closeOverlay(); build(); }));
        box.add(button("完成", () -> {
            game.world.level.name = draftName.trim().isEmpty() ? GameText.MY_LEVEL : draftName.trim();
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
        }, count ? "滑动次数（0–99）" : "关卡名称", count ? draftSwipes : draftName, "",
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
