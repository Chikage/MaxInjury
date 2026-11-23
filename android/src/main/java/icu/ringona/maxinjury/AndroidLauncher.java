package icu.ringona.maxinjury;

import android.content.Context;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.window.OnBackInvokedDispatcher;

import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;

import java.util.Locale;

public final class AndroidLauncher extends AndroidApplication {
    @Override
    protected void attachBaseContext(Context base) {
        // Match the editor's native OK/Cancel actions to the in-game language, not the device locale.
        Configuration localeOnly = new Configuration();
        localeOnly.setLocale(Locale.SIMPLIFIED_CHINESE);
        super.attachBaseContext(base.createConfigurationContext(localeOnly));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
        config.useAccelerometer = false; // AndroidMotion delivers native timestamps at 20 Hz.
        config.useCompass = false;
        config.renderUnderCutout = true;
        config.maxSimultaneousSounds = 16;
        MaxInjuryGame game = new MaxInjuryGame(new AndroidMotion(this));
        initialize(game, config);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> postRunnable(game::back));
        }
    }
}
