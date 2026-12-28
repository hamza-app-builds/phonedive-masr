package com.kemet.phonedive.engine;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * Hands-Free Assistant Activation Manager.
 * Safely manages hands-free triggers (Shake-to-Talk, Single-Tap Orb, Continuous Follow-up)
 * without crashing Android audio subsystems or looping background microphones.
 */
public class WakeWordDetector {

    private static final String TAG = "WakeWordDetector";
    private static final String PREF_NAME = "phonedive_secure_prefs";
    private static final String KEY_SHAKE_ENABLED = "shake_to_talk_enabled";
    private static final String KEY_CONTINUOUS_CONVERSATION = "continuous_conversation_enabled";

    private static boolean sIsRunning = false;

    public static boolean isShakeToTalkEnabled(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            return prefs.getBoolean(KEY_SHAKE_ENABLED, true); // Default true for hands-free convenience
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setShakeToTalkEnabled(Context context, boolean enabled) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            prefs.edit().putBoolean(KEY_SHAKE_ENABLED, enabled).apply();
            if (enabled) {
                start(context);
            } else {
                ShakeToTalkDetector.getInstance(context).stop();
            }
        } catch (Throwable t) {
            Log.e(TAG, "Error setting shake to talk: " + t.getMessage());
        }
    }

    public static boolean isContinuousConversationEnabled(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            return prefs.getBoolean(KEY_CONTINUOUS_CONVERSATION, true); // Default true
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setContinuousConversationEnabled(Context context, boolean enabled) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            prefs.edit().putBoolean(KEY_CONTINUOUS_CONVERSATION, enabled).apply();
        } catch (Throwable t) {
            Log.e(TAG, "Error setting continuous conversation: " + t.getMessage());
        }
    }

    // Backward compatibility aliases
    public static boolean isWakeWordEnabled(Context context) {
        return isShakeToTalkEnabled(context);
    }

    public static void setWakeWordEnabled(Context context, boolean enabled) {
        setShakeToTalkEnabled(context, enabled);
    }

    public static void start(Context context) {
        try {
            if (isShakeToTalkEnabled(context)) {
                ShakeToTalkDetector.getInstance(context).start();
                sIsRunning = true;
                Log.i(TAG, "Hands-Free Shake-To-Talk Detector active.");
            }
        } catch (Throwable t) {
            Log.e(TAG, "Safe catch on start HandsFree: " + t.getMessage());
        }
    }

    public static void stop() {
        try {
            sIsRunning = false;
            // Stop shake detector if active
            // context-independent stop handled by singleton
        } catch (Throwable t) {
            Log.e(TAG, "Safe catch on stop: " + t.getMessage());
        }
    }

    public static void stop(Context context) {
        try {
            sIsRunning = false;
            ShakeToTalkDetector.getInstance(context).stop();
            Log.i(TAG, "Hands-Free Detector stopped.");
        } catch (Throwable t) {
            Log.e(TAG, "Safe catch on stop with context: " + t.getMessage());
        }
    }
}
