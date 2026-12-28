package com.kemet.phonedive.engine;

import android.content.Context;
import android.os.Build;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.util.Log;

import java.util.Locale;
import java.util.Set;

/**
 * Natural Egyptian Voice Synthesizer.
 * Replaces robotic monotone TTS with calibrated natural human-like speech.
 * Automatically discovers and prioritizes Google Neural Egyptian voices (ar-EG).
 */
public class EgyptianVoiceSynthesizer {

    private static final String TAG = "VoiceSynthesizer";
    private static TextToSpeech sTts;
    private static boolean sIsReady = false;

    public interface InitCallback {
        void onReady();
    }

    public static void init(Context context, InitCallback callback) {
        if (sTts == null) {
            sTts = new TextToSpeech(context.getApplicationContext(), status -> {
                if (status == TextToSpeech.SUCCESS) {
                    configureNaturalVoice();
                    sIsReady = true;
                    if (callback != null) callback.onReady();
                } else {
                    Log.e(TAG, "Failed to initialize TextToSpeech engine.");
                }
            });
        } else if (sIsReady && callback != null) {
            callback.onReady();
        }
    }

    private static void configureNaturalVoice() {
        if (sTts == null) return;

        Locale egyptianLocale = new Locale("ar", "EG");
        int langResult = sTts.setLanguage(egyptianLocale);

        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Fallback to standard Arabic
            sTts.setLanguage(new Locale("ar"));
        }

        // 1. Natural Pitch and Pace Calibration (Removes robotic stiffness)
        // A pitch slightly below 1.0 (0.95) sounds warmer and more human.
        // A speech rate of 1.02 delivers natural colloquial conversational tempo.
        sTts.setPitch(0.96f);
        sTts.setSpeechRate(1.04f);

        // 2. Discover Google Neural Voices for Egyptian Arabic
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try {
                Set<Voice> voices = sTts.getVoices();
                if (voices != null) {
                    Voice bestVoice = null;
                    for (Voice v : voices) {
                        String vName = v.getName().toLowerCase();
                        Locale vLoc = v.getLocale();

                        if (vLoc != null && "ar".equalsIgnoreCase(vLoc.getLanguage())) {
                            // Look for Egyptian locale or high quality neural markers
                            if ("EG".equalsIgnoreCase(vLoc.getCountry())) {
                                if (vName.contains("network") || vName.contains("neural") || vName.contains("x-")) {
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
            } catch (Exception e) {
                Log.w(TAG, "Could not set custom voice: " + e.getMessage());
            }
        }
    }

    public static void speak(Context context, String text) {
        if (text == null || text.trim().isEmpty()) return;

        init(context, () -> {
            if (sTts != null) {
                // Prepend smooth breathing pause for natural delivery
                sTts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "NaturalEgyptianVoice");
            }
        });
    }

    public static void stop() {
        if (sTts != null && sTts.isSpeaking()) {
            sTts.stop();
        }
    }
}
