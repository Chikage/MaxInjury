package icu.ringona.maxinjury;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.iosrobovm.DefaultIOSInput;
import com.badlogic.gdx.backends.iosrobovm.IOSApplication;
import com.badlogic.gdx.backends.iosrobovm.IOSApplicationConfiguration;
import com.badlogic.gdx.backends.iosrobovm.IOSGraphics;
import com.badlogic.gdx.backends.iosrobovm.IOSInput;
import com.badlogic.gdx.backends.iosrobovm.IOSUIViewController;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import org.robovm.apple.foundation.NSAutoreleasePool;
import org.robovm.apple.uikit.UIAlertAction;
import org.robovm.apple.uikit.UIAlertActionStyle;
import org.robovm.apple.uikit.UIAlertController;
import org.robovm.apple.uikit.UIAlertControllerStyle;
import org.robovm.apple.uikit.UIApplication;
import org.robovm.apple.uikit.UIApplicationLaunchOptions;
import org.robovm.apple.uikit.UIScene;
import org.robovm.apple.uikit.UISceneConfiguration;
import org.robovm.apple.uikit.UISceneConnectionOptions;
import org.robovm.apple.uikit.UISceneSession;
import org.robovm.apple.uikit.UIWindow;
import org.robovm.apple.uikit.UIWindowScene;
import org.robovm.apple.uikit.UIWindowSceneDelegateAdapter;

public final class IOSLauncher extends IOSApplication.Delegate {
    private UIWindowScene gameScene;

    @Override
    public boolean didFinishLaunching(UIApplication application, UIApplicationLaunchOptions options) {
        application.addStrongRef(this);
        return true;
    }

    @Override
    public UISceneConfiguration getConfigurationForConnectingSceneSession(UIApplication application,
            UISceneSession session, UISceneConnectionOptions options) {
        UISceneConfiguration config = new UISceneConfiguration("Game", session.getRole());
        config.setDelegateClass(GameScene.class);
        return config;
    }

    private void connect(UIWindowScene scene) {
        gameScene = scene;
        if (getWindow() == null) {
            // libGDX initializes the render surface in didFinishLaunching. Wait for UIKit's scene
            // so its window, render size and safe insets all refer to the active display.
            super.didFinishLaunching(UIApplication.getSharedApplication(), null);
        } else {
            setWindow(getWindow());
        }
    }

    @Override
    public void setWindow(UIWindow window) {
        super.setWindow(window);
        if (window == null || gameScene == null) return;
        window.setWindowScene(gameScene);
        window.setFrame(gameScene.getCoordinateSpace().getBounds());
        window.makeKeyAndVisible();
    }

    public static final class GameScene extends UIWindowSceneDelegateAdapter {
        private IOSLauncher launcher() {
            return (IOSLauncher) UIApplication.getSharedApplication().getDelegate();
        }

        @Override public UIWindow getWindow() { return launcher().getWindow(); }

        @Override
        public void willConnect(UIScene scene, UISceneSession session, UISceneConnectionOptions options) {
            launcher().connect((UIWindowScene) scene);
        }

        @Override public void sceneWillEnterForeground(UIScene scene) {
            launcher().willEnterForeground(UIApplication.getSharedApplication());
        }

        @Override public void sceneDidBecomeActive(UIScene scene) {
            launcher().didBecomeActive(UIApplication.getSharedApplication());
        }

        @Override public void sceneWillResignActive(UIScene scene) {
            launcher().willResignActive(UIApplication.getSharedApplication());
        }

        @Override public void sceneDidDisconnect(UIScene scene) {
            launcher().gameScene = null;
        }
    }

    @Override
    protected IOSApplication createApplication() {
        IOSApplicationConfiguration config = new IOSApplicationConfiguration();
        config.orientationPortrait = false;
        config.orientationLandscape = true;
        config.useAccelerometer = false;
        config.useCompass = false;
        config.hideHomeIndicator = true;
        config.hdpiMode = HdpiMode.Pixels;
        config.preferredFramesPerSecond = MaxInjuryGame.TARGET_RENDER_FPS;
        return new IOSApplication(new MaxInjuryGame(new IOSMotionSource()), config) {
            @Override protected IOSInput createInput() {
                // The backend hardcodes English action titles in its native text-entry alert.
                return new DefaultIOSInput(this) {
                    @Override public void getTextInput(TextInputListener listener, String title, String text,
                            String hint, OnscreenKeyboardType type) {
                        UIAlertController alert = new UIAlertController(title, null, UIAlertControllerStyle.Alert);
                        alert.addTextField(field -> {
                            field.setText(text);
                            field.setPlaceholder(hint);
                            field.setKeyboardType(getIosInputType(type));
                            field.setSecureTextEntry(type == OnscreenKeyboardType.Password);
                        });
                        alert.addAction(new UIAlertAction("确定", UIAlertActionStyle.Default,
                                action -> listener.input(alert.getTextFields().first().getText())));
                        alert.addAction(new UIAlertAction("取消", UIAlertActionStyle.Cancel,
                                action -> listener.canceled()));
                        getUIViewController().presentViewController(alert, true, null);
                    }
                };
            }

            @Override protected IOSGraphics createGraphics() {
                return new SceneGraphics(this, config, (IOSInput) getInput());
            }

            @Override protected IOSUIViewController createUIViewController(IOSGraphics renderer) {
                return new IOSUIViewController(this, renderer) {
                    @Override public void viewSafeAreaInsetsDidChange() {
                        super.viewSafeAreaInsetsDidChange();
                        ((SceneGraphics) renderer).refreshInsets();
                    }
                };
            }
        };
    }

    // The scene can change cutout insets after initial layout or on a 180° rotation
    // without changing size. libGDX otherwise refreshes its cache only on a resize.
    private static final class SceneGraphics extends IOSGraphics {
        SceneGraphics(IOSApplication app, IOSApplicationConfiguration options, IOSInput input) {
            super(app, options, input, options.useGL30);
        }

        void refreshInsets() {
            if (Gdx.graphics == this) updateSafeInsets();
        }
    }

    public static void main(String[] args) {
        try (NSAutoreleasePool pool = new NSAutoreleasePool()) {
            UIApplication.main(args, null, IOSLauncher.class);
        }
    }
}
