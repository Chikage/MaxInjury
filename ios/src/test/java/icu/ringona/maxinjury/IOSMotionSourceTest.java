package icu.ringona.maxinjury;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;
import org.robovm.apple.uikit.UIInterfaceOrientation;

public class IOSMotionSourceTest {
    @Test
    public void coreMotionUsesLandscapeGravitySignAndSensorTime() {
        TiltInput tilt = new TiltInput();
        MotionSource.Listener listener = tilt::sample;
        IOSMotionSource.forwardGravity(listener, 0, -0.45, 10.0, UIInterfaceOrientation.Portrait);
        assertFalse(tilt.ready());

        IOSMotionSource.forwardGravity(listener, 0.8, -0.45, 10.0, UIInterfaceOrientation.LandscapeRight);
        assertEquals(0.45f, tilt.angle(), 0.00001f);
        IOSMotionSource.forwardGravity(listener, 0.8, 0.45, 10.10, UIInterfaceOrientation.LandscapeRight);
        assertEquals(0.279f, tilt.angle(), 0.00001f);  // Two 50 ms intervals retain 0.9².

        IOSMotionSource.forwardGravity(listener, 0.8, -0.45, 10.15, UIInterfaceOrientation.LandscapeLeft);
        assertEquals(-0.45f, tilt.angle(), 0.00001f);
        tilt.calibrate();
        assertEquals(0f, tilt.angle(), 0.00001f);
    }
}
