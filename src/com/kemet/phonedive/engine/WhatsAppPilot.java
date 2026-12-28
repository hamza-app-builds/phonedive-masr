package com.kemet.phonedive.engine;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import com.kemet.phonedive.core.PhoneDiveAccessibilityService;
import com.kemet.phonedive.overlay.FloatingOrbService;

import java.net.URLEncoder;
import java.util.HashMap;
import java.util.Map;

/**
 * WhatsApp Pilot for Egyptian workflows.
 * Direct chat opening, colloquial nickname resolution, and safety gates before sending.
 */
public class WhatsAppPilot {

    private static final String TAG = "WhatsAppPilot";

    // Egyptian Family & Nickname Resolver
    private static final Map<String, String> NICKNAME_ALIASES = new HashMap<>();

    static {
        NICKNAME_ALIASES.put("حودة", "محمود");
        NICKNAME_ALIASES.put("ميدو", "محمد");
        NICKNAME_ALIASES.put("زيزو", "عبد العزيز");
        NICKNAME_ALIASES.put("بيبو", "إبراهيم");
        NICKNAME_ALIASES.put("ميمي", "مريم");
        NICKNAME_ALIASES.put("سوسو", "سارة");
        NICKNAME_ALIASES.put("أمي", "ماما");
        NICKNAME_ALIASES.put("أبويا", "بابا");
        NICKNAME_ALIASES.put("المدام", "حبيبتي");
    }

    public static String resolveContactName(String query) {
        String cleaned = query.replaceAll("^(ابعت لـ|ابعتلي لـ|قول لـ|رسالة لـ|كلم|على الواتس)\\s*", "").trim();
        for (Map.Entry<String, String> entry : NICKNAME_ALIASES.entrySet()) {
            if (cleaned.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        return cleaned;
    }

    /**
     * Opens WhatsApp chat directly via Intent.
     */
    public static boolean openWhatsAppChat(Context context, String phoneOrContact, String prefilledText) {
        try {
            String url;
            if (phoneOrContact != null && phoneOrContact.matches("^\\+?[0-9]{10,14}$")) {
                String cleanPhone = phoneOrContact.replaceAll("[^0-9]", "");
                if (cleanPhone.startsWith("01")) {
                    cleanPhone = "20" + cleanPhone.substring(1); // Egypt country code
                }
                url = "https://api.whatsapp.com/send?phone=" + cleanPhone;
                if (prefilledText != null && !prefilledText.isEmpty()) {
                    url += "&text=" + URLEncoder.encode(prefilledText, "UTF-8");
                }
            } else {
                // Open WhatsApp main screen or search
                url = "whatsapp://";
            }

            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.setPackage("com.whatsapp");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to launch WhatsApp: " + e.getMessage());
            // Fallback: general app launch
            return LocalIntentEngine.launchApp(context, "واتساب");
        }
    }

    /**
     * Automated send with safety confirmation prompt.
     */
    public static void sendWhatsAppMessageWithSafetyGate(Context context, String recipient, String message) {
        FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.EXECUTING, "بجهز رسالة الواتساب لـ " + recipient);

        boolean opened = openWhatsAppChat(context, recipient, message);
        if (!opened) {
            FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, "واتساب غير مثبت على الجهاز");
            return;
        }

        // Wait 1.5 seconds for WhatsApp UI to render, then guide user
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            PhoneDiveAccessibilityService service = PhoneDiveAccessibilityService.getInstance();
            if (service != null) {
                // Try to find the send button (Arabic or English)
                // We ask for user confirmation before clicking send to ensure zero unintended messages
                Toast.makeText(context, "💬 الرسالة جاهزة في الشات، اضغط إرسال للتأكيد أو انقر المظلة للإرسال التلقائي", Toast.LENGTH_LONG).show();
                FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, "الرسالة جاهزة للإرسال");
            }
        }, 1500);
    }
}
