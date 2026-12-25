package dev.z0.flip;

import android.content.Context;
import android.hardware.*;
import java.util.function.IntConsumer;

final class Motions implements SensorEventListener {
    private final MotionGesture detector = new MotionGesture();
    private final SensorManager manager;
    private final Sensor gyro;
    private final Sensor gravity;
    private final Sensor acceleration;
    private final IntConsumer action;
    private float gx, gy, gz, wrist;
    private long gyroTime;
    private boolean listening;

    Motions(Context context, IntConsumer action) {
        this.action = action;
        manager = context.getSystemService(SensorManager.class);
        gyro = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        gravity = manager.getDefaultSensor(Sensor.TYPE_GRAVITY);
        acceleration = manager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
    }

    void configure(boolean game, boolean flickToToss) {
        detector.configure(game, flickToToss);
    }

    void reset() {
        detector.reset(android.os.SystemClock.elapsedRealtime());
    }

    boolean available() { return gravity != null && acceleration != null; }

    void listen(boolean enabled) {
        if (!available() || listening == enabled) return;
        listening = enabled;
        if (enabled) {
            gx = gy = gz = wrist = 0;
            gyroTime = 0;
            detector.reset(android.os.SystemClock.elapsedRealtime());
            if (gyro != null) manager.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME);
            manager.registerListener(this, gravity, SensorManager.SENSOR_DELAY_GAME);
            manager.registerListener(this, acceleration, SensorManager.SENSOR_DELAY_GAME);
        } else manager.unregisterListener(this);
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (!listening) return;
        float[] v = event.values;
        if (event.sensor == gyro) {
            wrist = v[0];
            gyroTime = event.timestamp;
        } else if (event.sensor == gravity) {
            gx = v[0];
            gy = v[1];
            gz = v[2];
        } else {
            int result = detector.sample(event.timestamp / 1000000L, v[0], v[1], v[2], gx, gy, gz,
                    Math.abs(event.timestamp - gyroTime) < 100000000L ? wrist : 0);
            if (result != MotionGesture.NONE) action.accept(result);
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
