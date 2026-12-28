package com.kemet.phonedive.dialects;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 6 Egyptian Dialects NLP & Sentiment Engine.
 * Supports Cairene, Saidi, Bahari (Delta), Alexandrian, Bedouin (Sinai/Matrouh), and Nubian.
 * Features automated dialect detection, colloquial synonym mapping, and persona responses.
 */
public class EgyptianDialectEngine {

    public enum Dialect {
        CAIRENE("قاهري"),
        SAIDI("صعيدي"),
        BAHARI("بحري"),
        ALEXANDRIAN("إسكندراني"),
        BEDOUIN("بدوي"),
        NUBIAN("نوبي");

        private final String displayName;

        Dialect(String name) {
            this.displayName = name;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    public enum CanonicalIntent {
        LAUNCH_APP,
        CALL_CONTACT,
        SEND_MESSAGE,
        SET_ALARM,
        TORCH_TOGGLE,
        VOLUME_UP,
        VOLUME_DOWN,
        GO_HOME,
        GO_BACK,
        CHECK_BALANCE,
        SUMMARIZE_TEXT,
        EMERGENCY_SOS,
        GREETING,
        TIME_QUERY,
        DATE_QUERY,
        IDENTITY_QUERY,
        GRATITUDE,
        JOKE_QUERY,
        BATTERY_QUERY,
        UNKNOWN_COMPLEX
    }

    // Dialect keyword frequency dictionaries
    private static final Map<Dialect, String[]> DIALECT_MARKERS = new HashMap<>();

    static {
        DIALECT_MARKERS.put(Dialect.SAIDI, new String[]{
                "رايد", "دلوك", "دلوقيت", "واه", "يا خوي", "يا ابوي", "عاوزك", "قاعد", "إيتا", "عفارم", "لاه"
        });
        DIALECT_MARKERS.put(Dialect.ALEXANDRIAN, new String[]{
                "مشروع", "جني", "ع البحر", "يا غالي", "شياكة", "كوتشي", "ايوه يا", "مستكنيص", "أنا نازل"
        });
        DIALECT_MARKERS.put(Dialect.BAHARI, new String[]{
                "يا با", "يا خال", "فلاحي", "يا عمنا", "النوبة دي", "هناكيتي", "إكده", "عايزينك"
        });
        DIALECT_MARKERS.put(Dialect.BEDOUIN, new String[]{
                "يا نشمي", "يا رفيق", "ودي", "إيش", "علومك", "ارحب", "طال عمرك", "على الخشم", "حي الله"
        });
        DIALECT_MARKERS.put(Dialect.NUBIAN, new String[]{
                "أوشي", "إكي", "إيكول", "مسكا", "مسكاجرو", "حبيبي يا نوبي", "آيا"
        });
        DIALECT_MARKERS.put(Dialect.CAIRENE, new String[]{
                "عايز", "دلوقتي", "كده", "فين", "إيه", "ماشي", "يا باشا", "يا فندم", "تمام", "شغال"
        });
    }

    /**
     * Automatic dialect classification based on lexical markers and phonetic affixes.
     */
    public static Dialect detectDialect(String text) {
        if (text == null || text.trim().isEmpty()) {
            return Dialect.CAIRENE; // Default to Cairene
        }

        String cleaned = text.toLowerCase().trim();
        Map<Dialect, Integer> scores = new HashMap<>();

        for (Map.Entry<Dialect, String[]> entry : DIALECT_MARKERS.entrySet()) {
            int score = 0;
            for (String marker : entry.getValue()) {
                if (cleaned.contains(marker)) {
                    score += 2;
                }
            }
            scores.put(entry.getKey(), score);
        }

        Dialect bestMatch = Dialect.CAIRENE;
        int maxScore = 0;
        for (Map.Entry<Dialect, Integer> entry : scores.entrySet()) {
            if (entry.getValue() > maxScore) {
                maxScore = entry.getValue();
                bestMatch = entry.getKey();
            }
        }

        return bestMatch;
    }

    /**
     * Resolves colloquial Egyptian phrases to canonical machine intents.
     */
    public static CanonicalIntent resolveIntent(String phrase) {
        if (phrase == null) return CanonicalIntent.UNKNOWN_COMPLEX;
        String p = phrase.toLowerCase().trim();

        // 1. Emergency SOS
        if (p.contains("الحقني") || p.contains("طوارئ") || p.contains("نجدة") || p.contains("استغاثة")) {
            return CanonicalIntent.EMERGENCY_SOS;
        }

        // 2. Torch / Flashlight
        if (p.contains("كشاف") || p.contains("فلاش") || p.contains("ولع النور") || p.contains("اطفي النور") || p.contains("نور الفلاش")) {
            return CanonicalIntent.TORCH_TOGGLE;
        }

        // 3. Set Alarm
        if (p.contains("منبه") || p.contains("صحيني") || p.contains("اصحى") || p.contains("رنة المنبه")) {
            return CanonicalIntent.SET_ALARM;
        }

        // 4. Volume Control
        if (p.contains("علي الصوت") || p.contains("ارفع الصوت") || p.contains("علّي الصوت")) {
            return CanonicalIntent.VOLUME_UP;
        }
        if (p.contains("وطي الصوت") || p.contains("اخفض الصوت") || p.contains("اخفض") || p.contains("كتم")) {
            return CanonicalIntent.VOLUME_DOWN;
        }

        // 5. Navigation Home / Back
        if (p.contains("الصفحة الرئيسية") || p.contains("الهوم") || p.contains("اخرج برة") || p.contains("الشاشة الرئيسية")) {
            return CanonicalIntent.GO_HOME;
        }
        if (p.contains("ارجع") || p.contains("ورا") || p.contains("رجوع") || p.contains("اقفل التطبيق")) {
            return CanonicalIntent.GO_BACK;
        }

        // 6. Balance & Data
        if (p.contains("رصيد") || p.contains("باقة") || p.contains("باقي كام") || p.contains("اشحن كارت")) {
            return CanonicalIntent.CHECK_BALANCE;
        }

        // 7. Battery Status
        if (p.contains("بطارية") || p.contains("شحن الموبايل") || p.contains("نسبة الشحن") || p.contains("البطارية كام")) {
            return CanonicalIntent.BATTERY_QUERY;
        }

        // 8. Time Query
        if (p.contains("الساعة كام") || p.contains("الوقت كام") || p.contains("كام الساعة") || p.contains("الوقت ايه") || p.equals("الساعة")) {
            return CanonicalIntent.TIME_QUERY;
        }

        // 9. Date Query
        if (p.contains("النهاردة ايه") || p.contains("التاريخ كام") || p.contains("تاريخ النهاردة") || p.contains("تاريخ اليوم") || p.contains("يوم ايه النهاردة")) {
            return CanonicalIntent.DATE_QUERY;
        }

        // 10. Identity Query
        if (p.contains("مين انت") || p.contains("انت مين") || p.contains("اسمك ايه") || p.contains("عرفني بنفسك") || p.contains("بتعمل ايه") || p.contains("مين دايف")) {
            return CanonicalIntent.IDENTITY_QUERY;
        }

        // 11. Gratitude
        if (p.contains("شكرا") || p.contains("تسلم") || p.contains("حبيبي") || p.contains("الله يخليك") || p.contains("كلك ذوق") || p.contains("عفارم عليك")) {
            return CanonicalIntent.GRATITUDE;
        }

        // 12. Jokes / Fun
        if (p.contains("نكتة") || p.contains("نكته") || p.contains("ضحكني") || p.contains("فرفشني")) {
            return CanonicalIntent.JOKE_QUERY;
        }

        // 13. Calls
        if (p.startsWith("رن على") || p.startsWith("كلم") || p.startsWith("اتصل ب") || p.contains("اتصل على")) {
            return CanonicalIntent.CALL_CONTACT;
        }

        // 14. Messages / WhatsApp
        if (p.startsWith("ابعت ل") || p.startsWith("قول ل") || p.startsWith("رسالة ل") || p.contains("على الواتس")) {
            return CanonicalIntent.SEND_MESSAGE;
        }

        // 15. Launch App
        if (p.startsWith("افتح") || p.startsWith("شغل") || p.startsWith("هاتلي") || p.startsWith("روّح على") || p.startsWith("وريني")) {
            return CanonicalIntent.LAUNCH_APP;
        }

        // 16. Greetings & Social Banter
        if (p.contains("ازيك") || p.contains("عامل ايه") || p.contains("اخبارك") || p.contains("أخبارك") ||
                p.contains("صباح الخير") || p.contains("مساء الخير") || p.contains("سلام عليكم") || p.contains("السلام عليكم") ||
                p.contains("صباح الفل") || p.contains("مساء الفل") || p.contains("اهلا") || p.contains("أهلا") ||
                p.contains("مرحبا") || p.contains("مرحب") || p.contains("الو") || p.contains("ألو") ||
                p.contains("سامعني") || p.contains("يا باشا") || p.contains("تست") || p.contains("يا عمنا") ||
                p.contains("يا غالي") || p.contains("يا نشمي") || p.contains("مسكاجرو")) {
            return CanonicalIntent.GREETING;
        }

        // 17. Text summarization
        if (p.contains("لخص") || p.contains("اقرأ الفويس") || p.contains("فويس نوت")) {
            return CanonicalIntent.SUMMARIZE_TEXT;
        }

        return CanonicalIntent.UNKNOWN_COMPLEX;
    }

    /**
     * Generates a warm, authentic acknowledgment response matching the user's dialect.
     */
    public static String generateResponse(Dialect dialect, String actionDescription) {
        switch (dialect) {
            case SAIDI:
                return "على راسي يا خوي، " + actionDescription + " دلوك حالا!";
            case ALEXANDRIAN:
                return "أيوه يا غالي من عينيا، " + actionDescription + " ع الرايق!";
            case BAHARI:
                return "حاضر يا با من عيوني، " + actionDescription + " في ثواني!";
            case BEDOUIN:
                return "أبشر يا نشمي على الخشم، " + actionDescription + " تم يا رفيق!";
            case NUBIAN:
                return "مسكاجرو يا غالي، " + actionDescription + " حالا من عيوني!";
            case CAIRENE:
            default:
                return "من عينيا يا باشا، " + actionDescription + " فوراً!";
        }
    }
}
