package icu.ringona.maxinjury;

import android.app.Activity;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Display;

final class AndroidMotion implements MotionSource {
    private final Activity activity;
    private final SensorManager manager;
    private final Sensor sensor;
    private SensorEventListener registration;

    AndroidMotion(Activity activity) {
        this.activity = activity;
        manager = activity.getSystemService(SensorManager.class);
        Sensor raw = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        sensor = raw != null ? raw : manager.getDefaultSensor(Sensor.TYPE_GRAVITY);
    }

    @Override public boolean available() {
        return sensor != null;
    }

    @Override public synchronized void start(Listener listener) {
        stop();
        if (sensor == null) return;
        SensorEventListener next = new SensorEventListener() {
            @Override public void onAccuracyChanged(Sensor s, int accuracy) {}

            @Override public void onSensorChanged(SensorEvent event) {
                synchronized (AndroidMotion.this) {
                    Display display = activity.getDisplay();
                    if (registration == this && display != null) {
                        listener.sample(event.values[0], event.values[1], event.timestamp, display.getRotation());
                    }
                }
            }
        };
        registration = next;
        if (!manager.registerListener(next, sensor, 50_000)) registration = null;
    }

    @Override public synchronized void stop() {
        if (registration != null) {
            manager.unregisterListener(registration);
            registration = null;
        }
    }
}
