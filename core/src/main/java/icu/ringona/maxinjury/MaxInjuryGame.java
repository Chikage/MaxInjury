package icu.ringona.maxinjury;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.utils.TimeUtils;
import org.json.JSONArray;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Both launchers run this game loop. Only sensor acquisition and OS lifecycle are native. */
public final class MaxInjuryGame extends ApplicationAdapter {
    public static final int TARGET_RENDER_FPS = 120;
    private static final String WEIGHT_PREF = "ragdoll.weightPercent";
    private static final String LANGUAGE_PREF = "language";

    enum Screen { HOME, OPTIONS, MODES, LEVELS, GAME, EDITOR }

    final MotionSource motion;
    final TiltInput tilt = new TiltInput();
    final List<GameData.Level> custom = new ArrayList<>();
    Screen screen = Screen.HOME, optionsReturn = Screen.HOME;
    String mode = "tutorial", adding;
    int selection = -1;
    PlayWorld world;
    GameData data;
    GameRenderer renderer;
    GameAudio audio;
    Preferences prefs;
    GameText text;
    GameUi ui;
    private GameInput field;
    private boolean active, listening;
    private int sensorGeneration;
    private final SimulationClock clock = new SimulationClock();

    public MaxInjuryGame(MotionSource motion) {
        this.motion = motion;
    }

    @Override public void create() {
        prefs = Gdx.app.getPreferences("max-injury");
        text = new GameText(Gdx.files.internal("i18n/game"),
                GameText.Language.fromCode(prefs.getString(LANGUAGE_PREF, "")));
        try {
            data = new GameData(Gdx.files.internal("game/levels.json").readString("UTF-8"),
                    Gdx.files.internal("game/effects.json").readString("UTF-8"));
            JSONArray saved = new JSONArray(prefs.getString("customLevels", "[]"));
            for (int i = 0; i < saved.length(); i++) custom.add(new GameData.Level(saved.getJSONObject(i)));
        } catch (JSONException ex) {
            throw new IllegalStateException("Could not read level data", ex);
        }
        tilt.neutral = prefs.getFloat("tilt.neutral", 0);
        audio = new GameAudio();
        audio.muted = prefs.getBoolean("muted", false);
        renderer = new GameRenderer();
        ui = new GameUi(this);
        field = new GameInput(this);
        Gdx.input.setInputProcessor(new InputMultiplexer(ui.stage, field));
        Gdx.input.setCatchKey(Input.Keys.BACK, true);
        active = true;
        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        show(Screen.HOME);
    }

    @Override public void resize(int width, int height) {
        if (renderer == null || width <= 0 || height <= 0) return;
        renderer.camera.resize(width, height);
        if (world != null) renderer.camera.update(world);
        ui.resize(width, height);
    }

    @Override public void render() {
        PlayWorld.State before = world == null ? null : world.state;
        float interpolation = 1;
        if (active && screen == Screen.GAME && world != null &&
                (world.state == PlayWorld.State.PLAYING || world.state == PlayWorld.State.ARMED)) {
            int steps = clock.advance(TimeUtils.nanoTime());
            for (int i = 0; i < steps; i++) {
                world.step(tiltInGame() ? tilt.angle() : 0);
                if (world.state == PlayWorld.State.RESULTS) break;
            }
            if (world.state != PlayWorld.State.RESULTS) interpolation = clock.interpolation();
        }
        updateJetpackSound();
        if (world != null && before != world.state) {
            if (world.state == PlayWorld.State.RESULTS) {
                if (!world.practice)
                    prefs.putInteger("score." + world.level.id(), Math.max(best(world.level), world.damage + world.bonus)).flush();
                field.cancel();
            }
            ui.build();
            updateSensor();
        }
        boolean scene = screen == Screen.GAME || screen == Screen.EDITOR;
        if (scene && world != null) renderer.camera.update(world, interpolation);
        renderer.draw(scene ? world : null);
        ui.draw();
    }

    @Override public void pause() {
        active = false;
        if (field != null) field.cancel();
        if (screen == Screen.GAME && world != null) pauseGame();
        updateSensor();
        clock.reset();
        if (audio != null) audio.stop();
    }

    @Override public void resume() {
        active = true;
        clock.reset();
        if (prefs != null) updateSensor();
    }

    @Override public void dispose() {
        active = false;
        updateSensor();
        if (field != null) field.cancel();
        if (ui != null) ui.dispose();
        if (renderer != null) renderer.dispose();
        if (audio != null) audio.close();
    }

    boolean tiltEnabled() { return prefs.getBoolean("tilt.enabled", true); }

    void setLanguage(GameText.Language language) {
        if (language == text.language()) return;
        text.setLanguage(language);
        prefs.putString(LANGUAGE_PREF, language.locale.getLanguage()).flush();
        ui.build();
    }

    int weightPercent() {
        return Ragdoll.clampWeightPercent(prefs.getInteger(WEIGHT_PREF, Ragdoll.DEFAULT_WEIGHT_PERCENT));
    }

    void setWeightPercent(int percent) {
        percent = Ragdoll.clampWeightPercent(percent);
        if (percent == weightPercent()) return;
        prefs.putInteger(WEIGHT_PREF, percent).flush();
        if (world != null) world.doll.setWeightPercent(percent);
    }

    boolean tiltInGame() {
        return tiltEnabled() || (world != null && world.level.mode.equals("tutorial") && world.level.name.equals("Tutorial-4 Tilt"));
    }

    void updateSensor() {
        boolean want = active && motion.available() &&
                ((screen == Screen.OPTIONS && tiltEnabled()) || (screen == Screen.GAME && world != null
                && world.state != PlayWorld.State.PAUSED && world.state != PlayWorld.State.RESULTS && tiltInGame()));
        if (want == listening) return;
        int generation = ++sensorGeneration;
        listening = want;
        tilt.reset();
        if (!want) {
            motion.stop();
            return;
        }
        // Keep every timestamped sensor event in order on the simulation/render thread.
        Application app = Gdx.app;
        motion.start((ax, ay, nanos, rotation) -> app.postRunnable(() -> {
            if (listening && generation == sensorGeneration) tilt.sample(ax, ay, nanos, rotation);
        }));
    }

    void toggleTilt() {
        prefs.putBoolean("tilt.enabled", !tiltEnabled()).flush();
        updateSensor();
        ui.build();
    }

    void toggleSound() {
        audio.muted = !audio.muted;
        if (audio.muted) audio.stop();
        prefs.putBoolean("muted", audio.muted).flush();
        ui.build();
    }

    private void updateJetpackSound() {
        audio.setJetpackRunning(active && screen == Screen.GAME && world != null &&
                world.state == PlayWorld.State.PLAYING && world.jetpack.fuel > 0);
    }

    void show(Screen next) {
        field.cancel();
        ui.closeOverlay();
        screen = next;
        clock.reset();
        if (next != Screen.GAME && next != Screen.EDITOR && !(next == Screen.OPTIONS && optionsReturn == Screen.GAME)) world = null;
        updateJetpackSound();
        ui.build();
        updateSensor();
    }

    void open(GameData.Level level, boolean editor) {
        mode = level.mode;
        selection = -1;
        adding = null;
        replaceWorld(level, false);
        show(editor ? Screen.EDITOR : Screen.GAME);
    }

    void replaceWorld(GameData.Level level, boolean keepCamera) {
        field.cancel();
        world = new PlayWorld(data, level, audio);
        world.doll.setWeightPercent(weightPercent());
        if (keepCamera) renderer.camera.update(world);
        else renderer.camera.open(world);
    }

    void startGame(boolean practice) {
        world.start(practice);
        renderer.camera.beginIntro(world);
        show(Screen.GAME);
    }

    void pauseGame() {
        if (world.state == PlayWorld.State.PAUSED || world.state == PlayWorld.State.RESULTS) return;
        world.pause();
        show(Screen.GAME);
    }

    void resumeGame() {
        world.resume();
        show(Screen.GAME);
    }

    void options(Screen returnTo) {
        optionsReturn = returnTo;
        show(Screen.OPTIONS);
    }

    void finishOptions() {
        prefs.putBoolean("tilt.configured", true).flush();
        show(optionsReturn);
    }

    void newDraft() {
        try {
            GameData.Level draft = data.blank.copy();
            draft.customID = UUID.randomUUID().toString();
            Set<String> names = new HashSet<>();
            for (GameData.Level level : custom) names.add(level.name);
            int n = custom.size() + 1;
            String prefix = text.get("editor.myLevel") + " ";
            while (names.contains(prefix + n)) n++;
            draft.name = prefix + n;
            open(draft, true);
        } catch (JSONException ex) { throw new IllegalStateException(ex); }
    }

    void edit(GameData.Level level) {
        try { open(level.copy(), true); }
        catch (JSONException ex) { throw new IllegalStateException(ex); }
    }

    void save(boolean play) {
        GameData.Level draft = world.level;
        List<GameData.Level> next = new ArrayList<>(custom);
        int i = 0;
        while (i < next.size() && !next.get(i).id().equals(draft.id())) i++;
        if (i == next.size()) next.add(draft);
        else next.set(i, draft);
        try {
            JSONArray array = new JSONArray();
            for (GameData.Level level : next) array.put(level.json());
            prefs.putString("customLevels", array.toString()).flush();
        } catch (JSONException ex) { throw new IllegalStateException(ex); }
        custom.clear();
        custom.addAll(next);
        if (play) open(draft, false);
        else show(Screen.LEVELS);
    }

    List<GameData.Level> levels() {
        if (mode.equals("custom")) return custom;
        List<GameData.Level> levels = new ArrayList<>();
        for (GameData.Level level : data.levels) if (level.mode.equals(mode)) levels.add(level);
        return levels;
    }

    GameData.Level nextLevel() {
        List<GameData.Level> list = levels();
        for (int i = 0; i + 1 < list.size(); i++) if (list.get(i).id().equals(world.level.id())) return list.get(i + 1);
        return null;
    }

    int best(GameData.Level level) { return prefs.getInteger("score." + level.id(), 0); }

    void back() {
        if (ui.overlayOpen()) { ui.closeOverlay(); ui.build(); return; }
        switch (screen) {
            case HOME: Gdx.app.exit(); break;
            case MODES: show(Screen.HOME); break;
            case LEVELS: show(mode.equals("custom") ? Screen.HOME : Screen.MODES); break;
            case OPTIONS: finishOptions(); break;
            case EDITOR: show(Screen.LEVELS); break;
            case GAME:
                if (world.state == PlayWorld.State.PAUSED) resumeGame();
                else if (world.state == PlayWorld.State.RESULTS) show(Screen.LEVELS);
                else pauseGame();
                break;
        }
    }
}
