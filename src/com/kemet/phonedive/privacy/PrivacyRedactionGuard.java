package com.kemet.phonedive.privacy;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.widget.Toast;

import com.kemet.phonedive.overlay.FloatingOrbService;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Privacy Redaction & Anti-Scam Guard.
 * Masks credentials, credit cards, National IDs, and detects scam OTP theft in real-time.
 */
public class PrivacyRedactionGuard {

    private static final String TAG = "PrivacyGuard";

    private static final Pattern CREDIT_CARD_PATTERN =
            Pattern.compile("\\b(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14}|6(?:011|5[0-9][0-9])[0-9]{12}|3[47][0-9]{13})\\b");

    private static final Pattern EGYPTIAN_NATIONAL_ID_PATTERN =
            Pattern.compile("\\b[23][0-9]{13}\\b");

    private static final Pattern OTP_KEYWORD_PATTERN =
            Pattern.compile("(كود التأكيد|رمز التأكيد|كود التحقق|رمز التحقق|كود التفعيل|otp|verification code|security code)", Pattern.CASE_INSENSITIVE);

    private static TextToSpeech sTts;
    private static long sLastOtpAlertTime = 0;

    /**
     * Replaces sensitive data strings with secure redaction placeholders.
     */
    public static String redactSensitiveText(String input) {
        if (input == null) return "";

        String redacted = CREDIT_CARD_PATTERN.matcher(input).replaceAll("[CARD_REDACTED]");
        redacted = EGYPTIAN_NATIONAL_ID_PATTERN.matcher(redacted).replaceAll("[NATIONAL_ID_REDACTED]");

        return redacted;
    }

    /**
     * Checks if an incoming notification text contains an OTP verification code.
     * Triggers an immediate vocal alarm warning against social engineering phone scams.
     */
    public static void checkNotificationForScamOTP(Context context, String text) {
        if (text == null) return;

        Matcher m = OTP_KEYWORD_PATTERN.matcher(text);
        if (m.find()) {
            long now = System.currentTimeMillis();
            if (now - sLastOtpAlertTime < 15000) {
                return; // Debounce
            }
            sLastOtpAlertTime = now;

            Log.w(TAG, "Scam Alert: OTP code detected in notification: " + text);

            FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.ALERT, "⚠️ تحذير: إياك تشارك كود التأكيد مع أي شخص!");

            speakOtpScamAlert(context.getApplicationContext());

            new Handler(Looper.getMainLooper()).post(() -> {
                Toast.makeText(context, "⚠️ تحذير أمني: إياك أن تعطي كود التأكيد لأي شخص في الهاتف مهما ادعى أنه من خدمة العملاء أو البنك!", Toast.LENGTH_LONG).show();
            });
        }
    }

    private static void speakOtpScamAlert(Context context) {
        if (sTts == null) {
            sTts = new TextToSpeech(context, status -> {
                if (status == TextToSpeech.SUCCESS) {
                    sTts.setLanguage(new Locale("ar", "EG"));
                    playScamVoice();
                }
            });
        } else {
            playScamVoice();
        }
    }

    private static void playScamVoice() {
        if (sTts != null) {
            sTts.speak("تحذير أمني خطير! وصلك كود تأكيد، إياك تشاركه مع أي شخص في التليفون مهما قال إنه موظف بنك!",
                    TextToSpeech.QUEUE_FLUSH, null, "AntiScamOtpAlert");
        }
    }

    /**
     * Redacts sensitive areas on a bitmap before submitting to multimodal AI.
     */
    public static Bitmap maskSensitiveRegions(Bitmap source, List<Rect> sensitiveRects) {
        if (source == null || sensitiveRects == null || sensitiveRects.isEmpty()) {
            return source;
        }

        Bitmap mutable = source.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(mutable);
        Paint blackPaint = new Paint();
        blackPaint.setColor(Color.BLACK);
        blackPaint.setStyle(Paint.Style.FILL);

        for (Rect r : sensitiveRects) {
            canvas.drawRect(r, blackPaint);
        }

        return mutable;
    }
}
