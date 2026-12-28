package com.kemet.phonedive.engine;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;

import com.kemet.phonedive.overlay.FloatingOrbService;

import java.util.ArrayList;

/**
 * Hands-Free Wake Word Detector.
 * Listens in the background for trigger words ("يا دايف", "دايف", "يا مساعد", "يا باشا", "dive").
 * Automatically activates voice command processing without touching the floating orb.
 */
public class WakeWordDetector {

    private static final String TAG = "WakeWordDetector";
    private static final String PREF_NAME = "phonedive_secure_prefs";
    private static final String KEY_WAKE_WORD_ENABLED = "wake_word_enabled";

    private static final String[] WAKE_WORDS = {
            "يا دايف", "دايف", "يا مساعد", "يا باشا", "يا حمزة", "dive"
    };

    private static SpeechRecognizer sRecognizer;
    private static boolean sIsRunning = false;
    private static boolean sIsProcessingCommand = false;
    private static Context sAppContext;
    private static final Handler sHandler = new Handler(Looper.getMainLooper());

    private static final BroadcastReceiver sScreenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                pauseListening();
            } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                if (isWakeWordEnabled(context)) {
                    resumeListening();
                }
            }
        }
    };

    public static boolean isWakeWordEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_WAKE_WORD_ENABLED, true); // Enabled by default!
    }

    public static void setWakeWordEnabled(Context context, boolean enabled) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_WAKE_WORD_ENABLED, enabled).apply();
        if (enabled) {
            start(context);
        } else {
            stop();
        }
    }

    public static void start(Context context) {
        sAppContext = context.getApplicationContext();
        if (sIsRunning || !isWakeWordEnabled(context)) return;

        sIsRunning = true;

        // Register screen state listener for battery optimization
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        try {
            sAppContext.registerReceiver(sScreenReceiver, filter);
        } catch (Exception ignored) {}

        restartListeningLoop();
        Log.i(TAG, "Hands-Free Wake Word Listener Started.");
    }

    public static void stop() {
        sIsRunning = false;
        pauseListening();
        try {
            if (sAppContext != null) sAppContext.unregisterReceiver(sScreenReceiver);
        } catch (Exception ignored) {}
        Log.i(TAG, "Hands-Free Wake Word Listener Stopped.");
    }

    private static void pauseListening() {
        sHandler.post(() -> {
            if (sRecognizer != null) {
                try {
                    sRecognizer.destroy();
                } catch (Exception ignored) {}
                sRecognizer = null;
            }
        });
    }

    private static void resumeListening() {
        if (sIsRunning && !sIsProcessingCommand) {
            restartListeningLoop();
        }
    }

    private static void restartListeningLoop() {
        sHandler.post(() -> {
            if (!sIsRunning || sIsProcessingCommand || sAppContext == null) return;

            if (sRecognizer != null) {
                try {
                    sRecognizer.destroy();
                } catch (Exception ignored) {}
            }

            if (!SpeechRecognizer.isRecognitionAvailable(sAppContext)) {
                return;
            }

            sRecognizer = SpeechRecognizer.createSpeechRecognizer(sAppContext);
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);

            sRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {}

                @Override
                public void onBeginningOfSpeech() {}

                @Override
                public void onRmsChanged(float rmsdB) {}

                @Override
                public void onBufferReceived(byte[] buffer) {}

                @Override
                public void onEndOfSpeech() {}

                @Override
                public void onError(int error) {
                    // Loop again seamlessly after brief delay
                    sHandler.postDelayed(() -> {
                        if (sIsRunning && !sIsProcessingCommand) {
                            restartListeningLoop();
                        }
                    }, 500);
                }

                @Override
                public void onResults(Bundle results) {
                    checkMatches(results);
                }

                @Override
                public void onPartialResults(Bundle partialResults) {
                    checkMatches(partialResults);
                }

                @Override
                public void onEvent(int eventType, Bundle params) {}

                private void checkMatches(Bundle bundle) {
                    if (bundle == null || sIsProcessingCommand) return;
                    ArrayList<String> matches = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches != null) {
                        for (String text : matches) {
                            String lower = text.toLowerCase().trim();
                            for (String kw : WAKE_WORDS) {
                                if (lower.contains(kw)) {
                                    triggerWakeWordActivation(lower, kw);
                                    return;
                                }
                            }
                        }
                    }

                    // No match, continue loop
                    sHandler.postDelayed(() -> {
                        if (sIsRunning && !sIsProcessingCommand) {
                            restartListeningLoop();
                        }
                    }, 200);
                }
            });

            try {
                sRecognizer.startListening(intent);
            } catch (Exception e) {
                Log.e(TAG, "Error starting wake word listener: " + e.getMessage());
            }
        });
    }

    private static void triggerWakeWordActivation(String fullText, String matchedKeyword) {
        sIsProcessingCommand = true;
        pauseListening();

        Log.i(TAG, "Wake Word Detected: \"" + matchedKeyword + "\" in phrase: \"" + fullText + "\"");

        // 1. Haptic feedback
        try {
            Vibrator v = (Vibrator) sAppContext.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(60);
        } catch (Exception ignored) {}

        // 2. Visual state on Floating Orb
        FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.LISTENING, "معاك يا باشا.. سامعك!");

        // 3. Audio confirmation
        EgyptianVoiceSynthesizer.speak(sAppContext, "معاك يا باشا!");

        // 4. Check if the user said the whole command in one go (e.g., "يا دايف افتح اليوتيوب")
        String remainingCommand = fullText.replace(matchedKeyword, "").replaceAll("^(يا|يا باشا|يا عمنا)\\s*", "").trim();

        if (remainingCommand.length() > 3) {
            // Command was spoken in the same breath!
            VoiceCommandProcessor.processVoiceCommand(sAppContext, remainingCommand, () -> {
                sIsProcessingCommand = false;
                resumeListening();
            });
        } else {
            // Listen for the subsequent command
            sHandler.postDelayed(() -> {
                VoiceCommandProcessor.startVoiceListening(sAppContext, () -> {
                    sIsProcessingCommand = false;
                    resumeListening();
                });
            }, 600);
        }
    }
}
