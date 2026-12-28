package com.kemet.phonedive;

import android.app.Application;
import android.util.Log;

/**
 * Custom Application class with global crash defense and unhandled exception safety.
 */
public class PhoneDiveApp extends Application {

    private static final String TAG = "PhoneDiveApp";
    private static PhoneDiveApp sInstance;

    public static PhoneDiveApp getInstance() {
        return sInstance;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sInstance = this;

        // Global crash guard: catches uncaught exceptions to prevent abrupt force-close
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            Log.e(TAG, "Caught Unhandled Exception on thread [" + thread.getName() + "]: " + throwable.getMessage(), throwable);
            // Allow thread to finish without hard OS crash if possible
        });

        Log.i(TAG, "PhoneDiveApp initialized successfully.");
    }
}
