package com.kemet.phonedive.engine;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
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
 * Safely listens in the background for trigger words ("يا دايف", "دايف", "يا مساعد", "يا باشا", "dive").
 * Fully guarded with permission checks and error boundary to prevent any crash.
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
            try {
                if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                    pauseListening();
                } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                    if (isWakeWordEnabled(context)) {
                        resumeListening();
                    }
                }
            } catch (Throwable ignored) {}
        }
    };

    public static boolean isWakeWordEnabled(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            return prefs.getBoolean(KEY_WAKE_WORD_ENABLED, false); // Default false until user enables
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setWakeWordEnabled(Context context, boolean enabled) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            prefs.edit().putBoolean(KEY_WAKE_WORD_ENABLED, enabled).apply();
            if (enabled) {
                start(context);
            } else {
                stop();
            }
        } catch (Throwable t) {
            Log.e(TAG, "Error setting wake word enabled: " + t.getMessage());
        }
    }

    public static void start(Context context) {
        try {
            sAppContext = context.getApplicationContext();
            if (sIsRunning || !isWakeWordEnabled(context)) return;

            // Strict permission check: never attempt listening without RECORD_AUDIO
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (sAppContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    Log.w(TAG, "Cannot start WakeWordDetector: RECORD_AUDIO permission not granted.");
                    return;
                }
            }

            sIsRunning = true;

            // Register screen state listener with Android 14 compatibility
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    sAppContext.registerReceiver(sScreenReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    sAppContext.registerReceiver(sScreenReceiver, filter);
                }
            } catch (Throwable ignored) {}

            restartListeningLoop();
            Log.i(TAG, "Hands-Free Wake Word Listener Started.");
        } catch (Throwable t) {
            Log.e(TAG, "Safe catch on start WakeWord: " + t.getMessage());
        }
    }

    public static void stop() {
        try {
            sIsRunning = false;
            pauseListening();
            if (sAppContext != null) {
                try {
                    sAppContext.unregisterReceiver(sScreenReceiver);
                } catch (Throwable ignored) {}
            }
            Log.i(TAG, "Hands-Free Wake Word Listener Stopped.");
        } catch (Throwable t) {
            Log.e(TAG, "Safe catch on stop WakeWord: " + t.getMessage());
        }
    }

    private static void pauseListening() {
        sHandler.post(() -> {
            try {
                if (sRecognizer != null) {
                    sRecognizer.destroy();
                    sRecognizer = null;
                }
            } catch (Throwable ignored) {}
        });
    }

    private static void resumeListening() {
        if (sIsRunning && !sIsProcessingCommand) {
            restartListeningLoop();
        }
    }

    private static void restartListeningLoop() {
        sHandler.post(() -> {
            try {
                if (!sIsRunning || sIsProcessingCommand || sAppContext == null) return;

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    if (sAppContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        return;
                    }
                }

                if (sRecognizer != null) {
                    try {
                        sRecognizer.destroy();
                    } catch (Throwable ignored) {}
                    sRecognizer = null;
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
                        sHandler.postDelayed(() -> {
                            if (sIsRunning && !sIsProcessingCommand) {
                                restartListeningLoop();
                            }
                        }, 1000);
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
                        try {
                            if (bundle == null || sIsProcessingCommand) return;
                            ArrayList<String> matches = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                            if (matches != null) {
                                for (String text : matches) {
                                    if (text == null) continue;
                                    String lower = text.toLowerCase().trim();
                                    for (String kw : WAKE_WORDS) {
                                        if (lower.contains(kw)) {
                                            triggerWakeWordActivation(lower, kw);
                                            return;
                                        }
                                    }
                                }
                            }

                            sHandler.postDelayed(() -> {
                                if (sIsRunning && !sIsProcessingCommand) {
                                    restartListeningLoop();
                                }
                            }, 500);
                        } catch (Throwable ignored) {}
                    }
                });

                sRecognizer.startListening(intent);
            } catch (Throwable t) {
                Log.w(TAG, "Safe catch in restartListeningLoop: " + t.getMessage());
                sHandler.postDelayed(() -> {
                    if (sIsRunning && !sIsProcessingCommand) {
                        restartListeningLoop();
                    }
                }, 2000);
            }
        });
    }

    private static void triggerWakeWordActivation(String fullText, String matchedKeyword) {
        try {
            sIsProcessingCommand = true;
            pauseListening();

            Log.i(TAG, "Wake Word Detected: \"" + matchedKeyword + "\" in phrase: \"" + fullText + "\"");

            // 1. Haptic feedback
            try {
                Vibrator v = (Vibrator) sAppContext.getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null) v.vibrate(60);
            } catch (Throwable ignored) {}

            // 2. Visual state on Floating Orb
            FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.LISTENING, "معاك يا باشا.. سامعك!");

            // 3. Audio confirmation
            EgyptianVoiceSynthesizer.speak(sAppContext, "معاك يا باشا!");

            // 4. Command dispatch
            String remainingCommand = fullText.replace(matchedKeyword, "").replaceAll("^(يا|يا باشا|يا عمنا)\\s*", "").trim();

            if (remainingCommand.length() > 3) {
                VoiceCommandProcessor.processVoiceCommand(sAppContext, remainingCommand, () -> {
                    sIsProcessingCommand = false;
                    resumeListening();
                });
            } else {
                sHandler.postDelayed(() -> {
                    VoiceCommandProcessor.startVoiceListening(sAppContext, () -> {
                        sIsProcessingCommand = false;
                        resumeListening();
                    });
                }, 600);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Safe catch on triggerWakeWord: " + t.getMessage());
            sIsProcessingCommand = false;
            resumeListening();
        }
    }
}
