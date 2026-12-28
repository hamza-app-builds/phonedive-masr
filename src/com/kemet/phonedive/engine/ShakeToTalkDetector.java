package com.kemet.phonedive.engine;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.util.Log;

/**
 * High-performance, zero-battery-drain Shake to Talk Detector.
 * Allows users to trigger PhoneDive Masr voice commands completely hands-free
 * by giving the phone a gentle shake, without running aggressive microphone loops.
 */
public class ShakeToTalkDetector implements SensorEventListener {

    private static final String TAG = "ShakeToTalkDetector";
    private static final float SHAKE_THRESHOLD = 2.4f; // G-force threshold
    private static final int SHAKE_COOLDOWN_MS = 3500;

    private final Context mContext;
    private SensorManager mSensorManager;
    private Sensor mAccelerometer;
    private long mShakeTimestamp = 0;
    private boolean mIsActive = false;

    private static ShakeToTalkDetector sInstance;

    public static synchronized ShakeToTalkDetector getInstance(Context context) {
        if (sInstance == null) {
            sInstance = new ShakeToTalkDetector(context.getApplicationContext());
        }
        return sInstance;
    }

    private ShakeToTalkDetector(Context context) {
        mContext = context;
        try {
            mSensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
            if (mSensorManager != null) {
                mAccelerometer = mSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Error initializing sensor manager: " + t.getMessage());
        }
    }

    public synchronized void start() {
        if (mIsActive || mSensorManager == null || mAccelerometer == null) return;
        try {
            mSensorManager.registerListener(this, mAccelerometer, SensorManager.SENSOR_DELAY_UI);
            mIsActive = true;
            Log.i(TAG, "ShakeToTalk sensor listener registered successfully.");
        } catch (Throwable t) {
            Log.e(TAG, "Failed to register accelerometer listener: " + t.getMessage());
        }
    }

    public synchronized void stop() {
        if (!mIsActive || mSensorManager == null) return;
        try {
            mSensorManager.unregisterListener(this);
            mIsActive = false;
            Log.i(TAG, "ShakeToTalk sensor listener unregistered.");
        } catch (Throwable t) {
            Log.e(TAG, "Failed to unregister accelerometer listener: " + t.getMessage());
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;

        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];

        float gX = x / SensorManager.GRAVITY_EARTH;
        float gY = y / SensorManager.GRAVITY_EARTH;
        float gZ = z / SensorManager.GRAVITY_EARTH;

        float gForce = (float) Math.sqrt(gX * gX + gY * gY + gZ * gZ);

        if (gForce > SHAKE_THRESHOLD) {
            final long now = System.currentTimeMillis();
            if (mShakeTimestamp + SHAKE_COOLDOWN_MS > now) {
                return; // Cooldown active to prevent repetitive triggers
            }

            mShakeTimestamp = now;
            Log.i(TAG, "Shake detected (gForce=" + gForce + ")! Activating PhoneDive voice...");

            // 1. Haptic feedback
            try {
                Vibrator v = (Vibrator) mContext.getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null) v.vibrate(60);
            } catch (Throwable ignored) {}

            // 2. Audio feedback + trigger voice listening on Main thread
            new Handler(Looper.getMainLooper()).post(() -> {
                VoiceCommandProcessor.startVoiceListening(mContext);
            });
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
