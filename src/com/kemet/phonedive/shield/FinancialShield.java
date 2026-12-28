package com.kemet.phonedive.shield;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.widget.Toast;

import com.kemet.phonedive.overlay.FloatingOrbService;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Financial & InstaPay Protection Shield.
 * Instantly halts and locks all automated touch, click, or gesture operations
 * when any Egyptian banking, wallet, or payment application is in the foreground.
 */
public class FinancialShield {

    private static final String TAG = "FinancialShield";

    private static final Set<String> FINANCIAL_PACKAGES = new HashSet<>();
    private static TextToSpeech sTts;
    private static long sLastAlertTime = 0;

    static {
        // InstaPay
        FINANCIAL_PACKAGES.add("com.ipn.egypt");

        // Telecom Wallets
        FINANCIAL_PACKAGES.add("com.emeint.android.myservices"); // Vodafone Cash
        FINANCIAL_PACKAGES.add("com.orange.eg.orangecash");     // Orange Cash
        FINANCIAL_PACKAGES.add("com.innovolve.myetisalat");      // Etisalat Cash
        FINANCIAL_PACKAGES.add("com.te.mywe");                   // WE Pay

        // Major Egyptian Banks
        FINANCIAL_PACKAGES.add("com.nbe.mobilebanking");         // National Bank of Egypt (NBE)
        FINANCIAL_PACKAGES.add("com.nbe.softtoken");             // NBE Soft Token
        FINANCIAL_PACKAGES.add("com.banquemisr.bmonline");       // Banque Misr Online
        FINANCIAL_PACKAGES.add("com.banquemisr.bmtoken");        // BM Token
        FINANCIAL_PACKAGES.add("com.cibeg.mobilebanking");       // CIB Mobile Banking
        FINANCIAL_PACKAGES.add("com.cibeg.smartwallet");         // CIB Smart Wallet
        FINANCIAL_PACKAGES.add("com.qnb.android");               // QNB Alahli
        FINANCIAL_PACKAGES.add("com.bdc.mobilebanking");         // Banque du Caire
        FINANCIAL_PACKAGES.add("com.alexbank.mbanking");         // AlexBank
        FINANCIAL_PACKAGES.add("eg.com.aaib.mobile");            // AAIB
        FINANCIAL_PACKAGES.add("com.adib.mobilebanking");        // ADIB Egypt

        // FinTech, Payments & Investments
        FINANCIAL_PACKAGES.add("com.fawry.myfawry");             // myFawry
        FINANCIAL_PACKAGES.add("com.telda.app");                 // Telda
        FINANCIAL_PACKAGES.add("com.thndr.app");                 // Thndr
        FINANCIAL_PACKAGES.add("com.klivvr.app");                // Klivvr
        FINANCIAL_PACKAGES.add("com.valu.android");              // ValU
        FINANCIAL_PACKAGES.add("com.aman.superapp");             // Aman SuperApp
        FINANCIAL_PACKAGES.add("com.lucky.wallet");              // Lucky
    }

    public static boolean isFinancialApp(String packageName) {
        if (packageName == null) return false;
        return FINANCIAL_PACKAGES.contains(packageName.toLowerCase().trim());
    }

    public static Set<String> getProtectedPackages() {
        return Collections.unmodifiableSet(FINANCIAL_PACKAGES);
    }

    public static void triggerFinancialAlert(Context context, String packageName) {
        long now = System.currentTimeMillis();
        if (now - sLastAlertTime < 8000) {
            return; // Debounce alerts
        }
        sLastAlertTime = now;

        Log.w(TAG, "Financial Shield Triggered for: " + packageName);

        // 1. Update Orb Visual State
        FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.ALERT, "درع الأمان: تم إيقاف التحكم في تطبيق مالي!");

        // 2. Play Audio Speech Alert
        speakShieldWarning(context.getApplicationContext());

        // 3. Show safety Toast
        new Handler(Looper.getMainLooper()).post(() -> {
            Toast.makeText(context, "🛡️ درع الأمان: هذا تطبيق مالي حساس، تم حظر التحكم التلقائي لحمايتك.", Toast.LENGTH_LONG).show();
        });
    }

    private static void speakShieldWarning(Context context) {
        if (sTts == null) {
            sTts = new TextToSpeech(context, status -> {
                if (status == TextToSpeech.SUCCESS) {
                    sTts.setLanguage(new Locale("ar", "EG"));
                    playTtsAlert();
                }
            });
        } else {
            playTtsAlert();
        }
    }

    private static void playTtsAlert() {
        if (sTts != null) {
            sTts.speak("درع الأمان نشط! تم قفل التحكم التلقائي في هذا التطبيق المالي لحمايتك.",
                    TextToSpeech.QUEUE_FLUSH, null, "FinancialShieldAlert");
        }
    }
}
