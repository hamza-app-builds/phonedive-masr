package com.kemet.phonedive.engine;

import android.content.Context;
import android.os.Build;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import java.util.Locale;
import java.util.Set;

/**
 * Natural Egyptian Voice Synthesizer.
 * Replaces robotic monotone TTS with calibrated natural human-like speech.
 * Directly binds to Google Speech Services (com.google.android.tts) neural voices.
 */
public class EgyptianVoiceSynthesizer {

    private static final String TAG = "VoiceSynthesizer";
    private static final String GOOGLE_TTS_PACKAGE = "com.google.android.tts";

    private static TextToSpeech sTts;
    private static boolean sIsReady = false;
    private static Runnable sCurrentUtteranceDoneCallback;

    public interface InitCallback {
        void onReady();
    }

    public static synchronized void init(Context context, InitCallback callback) {
        if (sTts == null) {
            Context appContext = context.getApplicationContext();

            TextToSpeech.OnInitListener listener = status -> {
                if (status == TextToSpeech.SUCCESS) {
                    configureNaturalVoice();
                    setupProgressListener();
                    sIsReady = true;
                    Log.i(TAG, "Natural Egyptian TTS Engine Initialized successfully.");
                    if (callback != null) callback.onReady();
                } else {
                    Log.e(TAG, "Failed to initialize TextToSpeech engine with status: " + status);
                    // Try fallback to default if Google TTS failed
                    tryFallbackDefaultEngine(appContext, callback);
                }
            };

            try {
                // Prioritize Google Speech Services neural TTS engine
                sTts = new TextToSpeech(appContext, listener, GOOGLE_TTS_PACKAGE);
            } catch (Throwable t) {
                Log.w(TAG, "Could not bind directly to Google TTS, falling back to default: " + t.getMessage());
                tryFallbackDefaultEngine(appContext, callback);
            }
        } else if (sIsReady && callback != null) {
            callback.onReady();
        }
    }

    private static void tryFallbackDefaultEngine(Context context, InitCallback callback) {
        try {
            sTts = new TextToSpeech(context, status -> {
                if (status == TextToSpeech.SUCCESS) {
                    configureNaturalVoice();
                    setupProgressListener();
                    sIsReady = true;
                    if (callback != null) callback.onReady();
                }
            });
        } catch (Throwable ignored) {}
    }

    private static void setupProgressListener() {
        if (sTts == null) return;
        sTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String utteranceId) {}

            @Override
            public void onDone(String utteranceId) {
                if (sCurrentUtteranceDoneCallback != null) {
                    Runnable cb = sCurrentUtteranceDoneCallback;
                    sCurrentUtteranceDoneCallback = null;
                    cb.run();
                }
            }

            @Override
            public void onError(String utteranceId) {
                sCurrentUtteranceDoneCallback = null;
            }
        });
    }

    private static void configureNaturalVoice() {
        if (sTts == null) return;

        Locale egyptianLocale = new Locale("ar", "EG");
        int langResult = sTts.setLanguage(egyptianLocale);

        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            sTts.setLanguage(new Locale("ar"));
        }

        // Natural Human Cadence: 1.0f pitch and 1.0f speed eliminates robotic distortion
        sTts.setPitch(1.0f);
        sTts.setSpeechRate(1.0f);

        // Discover Google Neural Voices for Arabic
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try {
                Set<Voice> voices = sTts.getVoices();
                if (voices != null) {
                    Voice bestVoice = null;
                    for (Voice v : voices) {
                        if (v == null) continue;
                        String vName = v.getName().toLowerCase();
                        Locale vLoc = v.getLocale();

                        if (vLoc != null && "ar".equalsIgnoreCase(vLoc.getLanguage())) {
                            // Prioritize Egyptian locale or Neural/Wavenet voices
                            if ("EG".equalsIgnoreCase(vLoc.getCountry())) {
                                if (vName.contains("neural") || vName.contains("wavenet") || vName.contains("network")) {
                                    bestVoice = v;
                                    break;
                                }
                                bestVoice = v;
                            } else if (bestVoice == null) {
                                bestVoice = v;
                            }
                        }
                    }

                    if (bestVoice != null) {
                        sTts.setVoice(bestVoice);
                        Log.i(TAG, "Selected Natural Egyptian Voice: " + bestVoice.getName());
                    }
                }
            } catch (Throwable e) {
                Log.w(TAG, "Could not set custom voice: " + e.getMessage());
            }
        }
    }

    public static void speak(Context context, String text) {
        speak(context, text, null);
    }

    public static void speak(Context context, String text, Runnable onDone) {
        if (text == null || text.trim().isEmpty()) {
            if (onDone != null) onDone.run();
            return;
        }

        init(context, () -> {
            if (sTts != null) {
                try {
                    sCurrentUtteranceDoneCallback = onDone;
                    sTts.stop(); // Stop any pending speech cleanly
                    sTts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "PhoneDiveUtterance_" + System.currentTimeMillis());
                } catch (Throwable t) {
                    Log.e(TAG, "Error in speak: " + t.getMessage());
                    if (onDone != null) onDone.run();
                }
            } else if (onDone != null) {
                onDone.run();
            }
        });
    }

    public static void stop() {
        if (sTts != null) {
            try {
                sCurrentUtteranceDoneCallback = null;
                sTts.stop();
            } catch (Throwable ignored) {}
        }
    }
}
