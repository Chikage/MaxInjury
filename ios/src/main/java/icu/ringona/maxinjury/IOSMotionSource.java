package icu.ringona.maxinjury;

import org.robovm.apple.coremotion.CMAcceleration;
import org.robovm.apple.coremotion.CMMotionManager;
import org.robovm.apple.foundation.NSOperationQueue;
import org.robovm.apple.uikit.UIApplication;
import org.robovm.apple.uikit.UIInterfaceOrientation;
import org.robovm.apple.uikit.UIWindow;
import org.robovm.apple.uikit.UIWindowScene;

final class IOSMotionSource implements MotionSource {
    private static final float STANDARD_GRAVITY = 9.80665f;
    private final CMMotionManager manager = new CMMotionManager();
    private int generation;

    @Override
    public boolean available() {
        return manager.isAccelerometerAvailable();
    }

    @Override
    public void start(Listener listener) {
        stop();
        if (!available()) return;
        final int session = generation;
        manager.setAccelerometerUpdateInterval(0.05);
        manager.startAccelerometerUpdates(NSOperationQueue.getMainQueue(), (data, error) -> {
            if (session != generation || data == null || error != null) return;
            CMAcceleration a = data.getAcceleration();
            forwardGravity(listener, a.getX(), a.getY(), data.getTimestamp(), orientation());
        });
    }

    static void forwardGravity(Listener listener, double ax, double ay, double seconds,
                               UIInterfaceOrientation orientation) {
        final int quarterTurns;
        if (orientation == UIInterfaceOrientation.LandscapeRight) quarterTurns = 1;
        else if (orientation == UIInterfaceOrientation.LandscapeLeft) quarterTurns = 3;
        else return;
        // Core Motion reports gravity in g, opposite the Android sensor's acceleration.
        listener.sample((float) -ax * STANDARD_GRAVITY, (float) -ay * STANDARD_GRAVITY,
                (long) (seconds * 1_000_000_000.0), quarterTurns);
    }

    private UIInterfaceOrientation orientation() {
        UIWindow window = UIApplication.getSharedApplication().getDelegate().getWindow();
        UIWindowScene scene = window == null ? null : window.getWindowScene();
        return scene == null ? UIInterfaceOrientation.Unknown : scene.getInterfaceOrientation();
    }

    @Override
    public void stop() {
        generation++;
        if (manager.isAccelerometerActive()) manager.stopAccelerometerUpdates();
    }
}
