package com.kemet.phonedive.engine;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;
import android.widget.Toast;

import com.kemet.phonedive.ai.GeminiBrainClient;
import com.kemet.phonedive.core.PhoneDiveAccessibilityService;
import com.kemet.phonedive.dialects.EgyptianDialectEngine;
import com.kemet.phonedive.overlay.FloatingOrbService;

import java.util.ArrayList;

/**
 * Orchestrator for Voice Commands & AI Screen Action Loop.
 * Integrates Speech-to-Text, Dialect Classification, Local Intents, and Gemini AI.
 * Guaranteed safe microphone lifecycle with zero-leak watchdog timers.
 */
public class VoiceCommandProcessor {

    private static final String TAG = "VoiceCommandProcessor";
    private static SpeechRecognizer sSpeechRecognizer;
    private static boolean sIsListening = false;
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static Runnable sWatchdogRunnable;

    public interface CommandCompletionListener {
        void onFinished();
    }

    public static boolean isListening() {
        return sIsListening;
    }

    public static void stopListening() {
        sHandler.post(() -> {
            sIsListening = false;
            cancelWatchdog();
            destroyRecognizer();
            FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, null);
        });
    }

    private static void cancelWatchdog() {
        if (sWatchdogRunnable != null) {
            sHandler.removeCallbacks(sWatchdogRunnable);
            sWatchdogRunnable = null;
        }
    }

    private static void destroyRecognizer() {
        if (sSpeechRecognizer != null) {
            try {
                sSpeechRecognizer.cancel();
                sSpeechRecognizer.destroy();
            } catch (Throwable ignored) {}
            sSpeechRecognizer = null;
        }
        sIsListening = false;
    }

    public static void startVoiceListening(Context context) {
        startVoiceListening(context, null);
    }

    public static void startVoiceListening(Context context, CommandCompletionListener listener) {
        sHandler.post(() -> {
            if (sIsListening) {
                // Toggle: Tapping while listening cancels the session
                stopListening();
                if (listener != null) listener.onFinished();
                return;
            }

            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                Toast.makeText(context, "التعرف الصوتي غير متاح في هذا الهاتف", Toast.LENGTH_SHORT).show();
                if (listener != null) listener.onFinished();
                return;
            }

            // Clean up any stale recognizer
            destroyRecognizer();
            sIsListening = true;

            try {
                sSpeechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.getApplicationContext());
                Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG");
                intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث لدايف مصر..");

                FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.LISTENING, "سامعك.. اتفضل قول");

                // Safety Watchdog: Auto-cancel if recognition hangs for > 8 seconds
                cancelWatchdog();
                sWatchdogRunnable = () -> {
                    Log.w(TAG, "Speech recognition watchdog timeout reached.");
                    stopListening();
                    FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, null);
                    if (listener != null) listener.onFinished();
                };
                sHandler.postDelayed(sWatchdogRunnable, 8000);

                sSpeechRecognizer.setRecognitionListener(new RecognitionListener() {
                    @Override
                    public void onReadyForSpeech(Bundle params) {
                        Log.i(TAG, "Speech recognizer ready for speech.");
                    }

                    @Override
                    public void onBeginningOfSpeech() {
                        Log.i(TAG, "User started speaking.");
                    }

                    @Override
                    public void onRmsChanged(float rmsdB) {}

                    @Override
                    public void onBufferReceived(byte[] buffer) {}

                    @Override
                    public void onEndOfSpeech() {
                        cancelWatchdog();
                        FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.THINKING, "بفهم طلبك..");
                    }

                    @Override
                    public void onError(int error) {
                        Log.w(TAG, "Speech error code: " + error);
                        cancelWatchdog();
                        destroyRecognizer();

                        String errorMsg;
                        switch (error) {
                            case SpeechRecognizer.ERROR_NO_MATCH:
                            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                                errorMsg = "ما سمعتش كلام.. اضغط وجرب تاني";
                                break;
                            case SpeechRecognizer.ERROR_AUDIO:
                                errorMsg = "خطأ في الميكروفون";
                                break;
                            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                                errorMsg = "إذن الميكروفون غير ممنوح";
                                break;
                            default:
                                errorMsg = "جرب تضغط وتتكلم تاني";
                                break;
                        }

                        FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, errorMsg);
                        if (listener != null) listener.onFinished();
                    }

                    @Override
                    public void onResults(Bundle results) {
                        cancelWatchdog();
                        destroyRecognizer();

                        ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (matches != null && !matches.isEmpty()) {
                            String recognizedQuery = matches.get(0);
                            processVoiceCommand(context, recognizedQuery, listener);
                        } else {
                            FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, "مفيش كلام اتلقط");
                            if (listener != null) listener.onFinished();
                        }
                    }

                    @Override
                    public void onPartialResults(Bundle partialResults) {}

                    @Override
                    public void onEvent(int eventType, Bundle params) {}
                });

                sSpeechRecognizer.startListening(intent);
            } catch (Throwable e) {
                Log.e(TAG, "Failed to start speech listening: " + e.getMessage());
                cancelWatchdog();
                destroyRecognizer();
                FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, null);
                if (listener != null) listener.onFinished();
            }
        });
    }

    public static void processVoiceCommand(Context context, String query) {
        processVoiceCommand(context, query, null);
    }

    public static void processVoiceCommand(Context context, String query, CommandCompletionListener listener) {
        if (query == null || query.trim().isEmpty()) {
            if (listener != null) listener.onFinished();
            return;
        }

        // 1. Dialect classification
        EgyptianDialectEngine.Dialect dialect = EgyptianDialectEngine.detectDialect(query);
        Log.i(TAG, "Query: \"" + query + "\" | Detected Dialect: " + dialect.getDisplayName());

        // 2. Try Offline Local Execution First (Zero Data / 0ms)
        LocalIntentEngine.LocalExecutionResult localResult =
                LocalIntentEngine.executeLocally(context, query, dialect);

        if (localResult.handledLocally) {
            FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.EXECUTING, localResult.feedbackMessage);
            speakReply(context, localResult.feedbackMessage, () -> {
                sHandler.postDelayed(() -> {
                    FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, null);
                    if (listener != null) listener.onFinished();
                }, 1500);
            });
            return;
        }

        // 3. Fallback to Cloud AI Brain (Gemini Flash)
        String apiKey = GeminiBrainClient.getApiKey(context);
        if (apiKey.isEmpty()) {
            String noKeyMsg = "الأمر ده محتاج ذكاء اصطناعي. ضيف مفتاح Gemini المجاني من التطبيق، أو جرب الأوامر المحلية زي الكشاف، الواتساب، والصوت!";
            FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, noKeyMsg);
            speakReply(context, noKeyMsg);
            if (listener != null) listener.onFinished();
            return;
        }

        PhoneDiveAccessibilityService service = PhoneDiveAccessibilityService.getInstance();
        if (service == null) {
            String errorMsg = "خدمة إمكانية الوصول غير مفعلة. يرجى تفعيلها من الإعدادات.";
            FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, errorMsg);
            speakReply(context, errorMsg);
            if (listener != null) listener.onFinished();
            return;
        }

        FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.THINKING, "بفكر فيها مع الذكاء الاصطناعي..");
        String screenSummary = service.buildScreenTextSummary();

        GeminiBrainClient.queryBrain(context, query, screenSummary, dialect, new GeminiBrainClient.BrainCallback() {
            @Override
            public void onSuccess(GeminiBrainClient.ActionPlan plan) {
                FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.EXECUTING, plan.spokenReply);
                speakReply(context, plan.spokenReply, () -> {
                    executePlanAction(service, plan, listener);
                });
            }

            @Override
            public void onError(String errorMessage) {
                FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, errorMessage);
                speakReply(context, errorMessage);
                if (listener != null) listener.onFinished();
            }
        });
    }

    private static void executePlanAction(PhoneDiveAccessibilityService service, GeminiBrainClient.ActionPlan plan, CommandCompletionListener listener) {
        service.setExecuting(true);

        switch (plan.action) {
            case "CLICK":
                service.clickText(plan.target, (success, message) -> {
                    service.setExecuting(false);
                    sHandler.postDelayed(() -> {
                        FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, null);
                        if (listener != null) listener.onFinished();
                    }, 1500);
                });
                break;

            case "TYPE":
                service.typeText(plan.text, (success, message) -> {
                    service.setExecuting(false);
                    sHandler.postDelayed(() -> {
                        FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, null);
                        if (listener != null) listener.onFinished();
                    }, 1500);
                });
                break;

            case "SCROLL":
                boolean down = "DOWN".equalsIgnoreCase(plan.target);
                service.scrollScreen(down, (success, message) -> {
                    service.setExecuting(false);
                    sHandler.postDelayed(() -> {
                        FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, null);
                        if (listener != null) listener.onFinished();
                    }, 1500);
                });
                break;

            case "ANSWER":
            default:
                service.setExecuting(false);
                sHandler.postDelayed(() -> {
                    FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, null);
                    if (listener != null) listener.onFinished();
                }, 1500);
                break;
        }
    }

    public static void speakReply(Context context, String text) {
        speakReply(context, text, null);
    }

    public static void speakReply(Context context, String text, Runnable onDone) {
        EgyptianVoiceSynthesizer.speak(context, text, onDone);
    }
}
