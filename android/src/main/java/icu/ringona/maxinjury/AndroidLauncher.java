package icu.ringona.maxinjury;

import android.content.Context;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.opengl.GLSurfaceView.EGLConfigChooser;
import android.os.Build;
import android.os.Bundle;
import android.view.Display;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.window.OnBackInvokedDispatcher;

import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.badlogic.gdx.backends.android.AndroidGraphics;
import com.badlogic.gdx.backends.android.surfaceview.GdxEglConfigChooser;

import java.util.Locale;

import javax.microedition.khronos.egl.EGLConfig;

public final class AndroidLauncher extends AndroidApplication {
    @Override
    protected void attachBaseContext(Context base) {
        // Match the editor's native OK/Cancel actions to the in-game language, not the device locale.
        Configuration localeOnly = new Configuration();
        localeOnly.setLocale(Locale.SIMPLIFIED_CHINESE);
        super.attachBaseContext(base.createConfigurationContext(localeOnly));
    }

    @Override
    protected AndroidGraphics createGraphics(AndroidApplicationConfiguration config) {
        return new AndroidGraphics(this, config, config.resolutionStrategy) {
            @Override
            protected EGLConfigChooser getEglConfigChooser() {
                // At overview distances, 16-bit depth can let Max's black outline cover his surface.
                EGLConfigChooser preferred = new GdxEglConfigChooser(
                        config.r, config.g, config.b, config.a, 24, config.stencil, config.numSamples);
                EGLConfigChooser fallback = super.getEglConfigChooser();
                return (egl, display) -> {
                    EGLConfig match = preferred.chooseConfig(egl, display);
                    return match != null ? match : fallback.chooseConfig(egl, display);
                };
            }
        };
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
        requestHighRefreshRate((SurfaceView) graphics.getView());
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> postRunnable(game::back));
        }
    }

    private void requestHighRefreshRate(SurfaceView view) {
        view.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder holder) {
                Display display = view.getDisplay();
                Surface surface = holder.getSurface();
                if (display == null || !surface.isValid()) return;
                Display.Mode current = display.getMode();
                float refreshRate = 0;
                for (Display.Mode mode : display.getSupportedModes()) {
                    if (mode.getPhysicalWidth() == current.getPhysicalWidth()
                            && mode.getPhysicalHeight() == current.getPhysicalHeight()) {
                        refreshRate = Math.max(refreshRate, mode.getRefreshRate());
                    }
                }
                float target = Math.min(refreshRate, MaxInjuryGame.TARGET_RENDER_FPS);
                // The window selects the display rate. The game surface also needs an explicit hint on Android 15+.
                WindowManager.LayoutParams attributes = getWindow().getAttributes();
                if (attributes.preferredRefreshRate != target) {
                    attributes.preferredRefreshRate = target;
                    getWindow().setAttributes(attributes);
                }
                surface.setFrameRate(target, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
            }

            @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}

            @Override public void surfaceDestroyed(SurfaceHolder holder) {}
        });
    }
}
