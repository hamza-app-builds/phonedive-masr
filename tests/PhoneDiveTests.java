package tests;

import com.kemet.phonedive.dialects.EgyptianDialectEngine;
import com.kemet.phonedive.engine.WhatsAppPilot;
import com.kemet.phonedive.privacy.PrivacyRedactionGuard;
import com.kemet.phonedive.shield.FinancialShield;

public class PhoneDiveTests {

    private static int sPassed = 0;
    private static int sFailed = 0;

    public static void main(String[] args) {
        System.out.println("=== Starting PhoneDive Masr Unit Test Suite ===");

        testDialectDetection();
        testIntentResolution();
        testFinancialShield();
        testPrivacyRedaction();
        testWhatsAppPilot();

        System.out.println("\n===============================================");
        System.out.println("Test Results: " + sPassed + " Passed, " + sFailed + " Failed.");
        System.out.println("===============================================");

        if (sFailed > 0) {
            System.exit(1);
        }
    }

    private static void assertEquals(String testName, Object expected, Object actual) {
        if (expected.equals(actual)) {
            System.out.println("  [PASS] " + testName);
            sPassed++;
        } else {
            System.err.println("  [FAIL] " + testName + " | Expected: " + expected + ", Actual: " + actual);
            sFailed++;
        }
    }

    private static void assertTrue(String testName, boolean condition) {
        if (condition) {
            System.out.println("  [PASS] " + testName);
            sPassed++;
        } else {
            System.err.println("  [FAIL] " + testName + " | Condition was false");
            sFailed++;
        }
    }

    private static void testDialectDetection() {
        System.out.println("\n-- Testing Egyptian Dialect Detection --");
        assertEquals("Saidi detection",
                EgyptianDialectEngine.Dialect.SAIDI,
                EgyptianDialectEngine.detectDialect("يا خوي رايد أفتح المنبه دلوك"));

        assertEquals("Alexandrian detection",
                EgyptianDialectEngine.Dialect.ALEXANDRIAN,
                EgyptianDialectEngine.detectDialect("ايوه يا غالي نازل ع البحر أركب مشروع"));

        assertEquals("Bedouin detection",
                EgyptianDialectEngine.Dialect.BEDOUIN,
                EgyptianDialectEngine.detectDialect("يا نشمي إيش علومك طال عمرك"));

        assertEquals("Bahari detection",
                EgyptianDialectEngine.Dialect.BAHARI,
                EgyptianDialectEngine.detectDialect("يا با عايزينك تفتح الواتساب النوبة دي"));

        assertEquals("Nubian detection",
                EgyptianDialectEngine.Dialect.NUBIAN,
                EgyptianDialectEngine.detectDialect("مسكاجرو يا غالي إكي عامل إيه"));

        assertEquals("Cairene detection",
                EgyptianDialectEngine.Dialect.CAIRENE,
                EgyptianDialectEngine.detectDialect("يا باشا عايزك تفتحلي اليوتيوب دلوقتي"));
    }

    private static void testIntentResolution() {
        System.out.println("\n-- Testing Colloquial Egyptian Intent Resolution --");
        assertEquals("Torch Intent",
                EgyptianDialectEngine.CanonicalIntent.TORCH_TOGGLE,
                EgyptianDialectEngine.resolveIntent("ولع الكشاف يا باشا"));

        assertEquals("Alarm Intent",
                EgyptianDialectEngine.CanonicalIntent.SET_ALARM,
                EgyptianDialectEngine.resolveIntent("صحيني الساعة 7 الصبح"));

        assertEquals("Volume Up Intent",
                EgyptianDialectEngine.CanonicalIntent.VOLUME_UP,
                EgyptianDialectEngine.resolveIntent("علي الصوت شوية"));

        assertEquals("Volume Down Intent",
                EgyptianDialectEngine.CanonicalIntent.VOLUME_DOWN,
                EgyptianDialectEngine.resolveIntent("وطي الصوت خالص"));

        assertEquals("Home Intent",
                EgyptianDialectEngine.CanonicalIntent.GO_HOME,
                EgyptianDialectEngine.resolveIntent("اخرج برة على الشاشة الرئيسية"));

        assertEquals("Emergency Intent",
                EgyptianDialectEngine.CanonicalIntent.EMERGENCY_SOS,
                EgyptianDialectEngine.resolveIntent("الحقني يا بني"));

        assertEquals("Balance Intent",
                EgyptianDialectEngine.CanonicalIntent.CHECK_BALANCE,
                EgyptianDialectEngine.resolveIntent("شوفلي باقي كام في باقة فودافون"));

        assertEquals("Launch App Intent",
                EgyptianDialectEngine.CanonicalIntent.LAUNCH_APP,
                EgyptianDialectEngine.resolveIntent("افتحلي تطبيق الواتساب"));

        assertEquals("Greeting Intent",
                EgyptianDialectEngine.CanonicalIntent.GREETING,
                EgyptianDialectEngine.resolveIntent("ازيك يا باشا"));

        assertEquals("Time Intent",
                EgyptianDialectEngine.CanonicalIntent.TIME_QUERY,
                EgyptianDialectEngine.resolveIntent("الساعة كام دلوقتي"));

        assertEquals("Date Intent",
                EgyptianDialectEngine.CanonicalIntent.DATE_QUERY,
                EgyptianDialectEngine.resolveIntent("النهاردة ايه"));

        assertEquals("Identity Intent",
                EgyptianDialectEngine.CanonicalIntent.IDENTITY_QUERY,
                EgyptianDialectEngine.resolveIntent("مين انت يا دايف"));

        assertEquals("Gratitude Intent",
                EgyptianDialectEngine.CanonicalIntent.GRATITUDE,
                EgyptianDialectEngine.resolveIntent("شكرا يا غالي"));

        assertEquals("Joke Intent",
                EgyptianDialectEngine.CanonicalIntent.JOKE_QUERY,
                EgyptianDialectEngine.resolveIntent("احكيلي نكتة تضحك"));

        assertEquals("Battery Intent",
                EgyptianDialectEngine.CanonicalIntent.BATTERY_QUERY,
                EgyptianDialectEngine.resolveIntent("شحن البطارية كام"));
    }

    private static void testFinancialShield() {
        System.out.println("\n-- Testing Financial & InstaPay Protection Shield --");
        assertTrue("InstaPay package protected",
                FinancialShield.isFinancialApp("com.ipn.egypt"));

        assertTrue("Vodafone Cash protected",
                FinancialShield.isFinancialApp("com.emeint.android.myservices"));

        assertTrue("Banque Misr protected",
                FinancialShield.isFinancialApp("com.banquemisr.bmonline"));

        assertTrue("NBE Al Ahly protected",
                FinancialShield.isFinancialApp("com.nbe.mobilebanking"));

        assertTrue("CIB Mobile protected",
                FinancialShield.isFinancialApp("com.cibeg.mobilebanking"));

        assertTrue("myFawry protected",
                FinancialShield.isFinancialApp("com.fawry.myfawry"));

        assertTrue("Telda protected",
                FinancialShield.isFinancialApp("com.telda.app"));

        assertTrue("Non-financial app allowed",
                !FinancialShield.isFinancialApp("com.whatsapp"));
    }

    private static void testPrivacyRedaction() {
        System.out.println("\n-- Testing Privacy Redaction Guard --");
        String testCard = "رقم الفيزا هو 4111222233334444 للشراء";
        String redactedCard = PrivacyRedactionGuard.redactSensitiveText(testCard);
        assertTrue("Credit card redacted", redactedCard.contains("[CARD_REDACTED]"));
        assertTrue("Credit card digits removed", !redactedCard.contains("4111222233334444"));

        String testNationalId = "الرقم القومي للبطاقة هو 29801011234567 مسجل";
        String redactedId = PrivacyRedactionGuard.redactSensitiveText(testNationalId);
        assertTrue("National ID redacted", redactedId.contains("[NATIONAL_ID_REDACTED]"));
        assertTrue("National ID digits removed", !redactedId.contains("29801011234567"));
    }

    private static void testWhatsAppPilot() {
        System.out.println("\n-- Testing WhatsApp Pilot & Nickname Resolver --");
        assertEquals("Mahmoud nickname",
                "محمود",
                WhatsAppPilot.resolveContactName("ابعت لـ حودة على الواتس"));

        assertEquals("Mohamed nickname",
                "محمد",
                WhatsAppPilot.resolveContactName("رسالة لـ ميدو"));

        assertEquals("Mother nickname",
                "ماما",
                WhatsAppPilot.resolveContactName("كلم أمي"));
    }
}
