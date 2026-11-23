package icu.ringona.maxinjury;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import java.util.HashMap;
import java.util.Map;

final class GameAudio implements PlayWorld.Audio {
    private final Map<String, Sound> samples = new HashMap<>();
    private final Map<String, Long> voices = new HashMap<>();
    private final Sound jetpack;
    private long jetpackVoice = -1;
    boolean muted;

    GameAudio() {
        // A manifest works in both APK AssetManager and the bundled iOS resource tree.
        for (String line : Gdx.files.internal("game/audio.txt").readString("UTF-8").split("\\s+")) {
            if (!line.isEmpty()) samples.put(line, Gdx.audio.newSound(Gdx.files.internal("game/" + line + ".wav")));
        }
        jetpack = samples.get("sound_jet");
    }

    @Override public void play(String name, float volume) {
        if (muted) return;
        Sound sound = samples.get(name);
        if (sound == null) throw new IllegalArgumentException("Unknown game sound: " + name);
        Long previous = voices.get(name);
        if (previous != null) sound.stop(previous);
        long voice = sound.play(Math.max(0, Math.min(1, volume)));
        if (voice >= 0) voices.put(name, voice);
        else voices.remove(name);
    }

    void setJetpackRunning(boolean running) {
        if (running && !muted) {
            if (jetpackVoice < 0) jetpackVoice = jetpack.loop(0.72f);
        } else if (jetpackVoice >= 0) {
            jetpack.stop(jetpackVoice);
            jetpackVoice = -1;
        }
    }

    void stop() {
        for (Sound sound : samples.values()) sound.stop();
        voices.clear();
        jetpackVoice = -1;
    }

    void close() {
        stop();
        for (Sound sound : samples.values()) sound.dispose();
        samples.clear();
    }
}
