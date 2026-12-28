package com.kemet.phonedive.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.kemet.phonedive.dialects.EgyptianDialectEngine;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Gemini AI Brain Client.
 * Communicates with Google Gemini Flash for complex phone planning and screen reasoning.
 * Securely stores user API keys and supports offline fallbacks.
 */
public class GeminiBrainClient {

    private static final String TAG = "GeminiBrainClient";
    private static final String PREF_NAME = "phonedive_secure_prefs";
    private static final String KEY_GEMINI_API = "gemini_api_key";
    private static final String DEFAULT_MODEL = "gemini-1.5-flash";

    public interface BrainCallback {
        void onSuccess(ActionPlan plan);
        void onError(String errorMessage);
    }

    public static class ActionPlan {
        public final String action;      // CLICK, TYPE, SCROLL, ANSWER, STOP
        public final String target;      // Element text or coordinates
        public final String text;        // Input text if typing
        public final String spokenReply; // Egyptian response to speak to user

        public ActionPlan(String action, String target, String text, String spokenReply) {
            this.action = action;
            this.target = target;
            this.text = text;
            this.spokenReply = spokenReply;
        }
    }

    public static void saveApiKey(Context context, String apiKey) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_GEMINI_API, apiKey.trim()).apply();
    }

    public static String getApiKey(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_GEMINI_API, "");
    }

    public static boolean hasApiKey(Context context) {
        String key = getApiKey(context);
        return key != null && !key.trim().isEmpty();
    }

    /**
     * Sends user command + current screen hierarchy to Gemini Flash.
     */
    public static void queryBrain(Context context,
                                  String userQuery,
                                  String screenSummary,
                                  EgyptianDialectEngine.Dialect dialect,
                                  BrainCallback callback) {

        String apiKey = getApiKey(context);
        if (apiKey.isEmpty()) {
            if (callback != null) {
                callback.onError("مفتاح Gemini غير مدخل. يمكنك إدخاله من الإعدادات أو استخدام الأوامر المحلية أوفلاين.");
            }
            return;
        }

        new Thread(() -> {
            try {
                String systemPrompt = buildSystemPrompt(dialect);
                String userPrompt = "User Command: " + userQuery + "\n\n" + screenSummary;

                JSONObject requestJson = new JSONObject();
                
                // System Instruction
                JSONObject systemContent = new JSONObject();
                JSONArray systemParts = new JSONArray();
                systemParts.put(new JSONObject().put("text", systemPrompt));
                systemContent.put("parts", systemParts);
                requestJson.put("system_instruction", systemContent);

                // User Content
                JSONArray contentsArray = new JSONArray();
                JSONObject userContent = new JSONObject();
                JSONArray userParts = new JSONArray();
                userParts.put(new JSONObject().put("text", userPrompt));
                userContent.put("parts", userParts);
                contentsArray.put(userContent);
                requestJson.put("contents", contentsArray);

                // Generation Config (JSON output)
                JSONObject genConfig = new JSONObject();
                genConfig.put("response_mime_type", "application/json");
                genConfig.put("temperature", 0.2);
                requestJson.put("generationConfig", genConfig);

                String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/" 
                        + DEFAULT_MODEL + ":generateContent?key=" + apiKey;

                URL url = new URL(endpoint);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setConnectTimeout(12000);
                conn.setReadTimeout(15000);
                conn.setDoOutput(true);

                byte[] postData = requestJson.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(postData);
                }

                int responseCode = conn.getResponseCode();
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                    StringBuilder responseSb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) {
                        responseSb.append(line);
                    }
                    br.close();

                    ActionPlan plan = parseActionPlan(responseSb.toString());
                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (callback != null) callback.onSuccess(plan);
                    });
                } else {
                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (callback != null) callback.onError("خطأ في الاتصال بالذكاء الاصطناعي (كود " + responseCode + ")");
                    });
                }
                conn.disconnect();

            } catch (Exception e) {
                Log.e(TAG, "Brain query error: " + e.getMessage());
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (callback != null) callback.onError("تعذر الاتصال: " + e.getMessage());
                });
            }
        }).start();
    }

    private static String buildSystemPrompt(EgyptianDialectEngine.Dialect dialect) {
        return "You are PhoneDive Masr, an autonomous mobile phone assistant in Egypt. " +
                "You control the phone screen through accessibility actions to fulfill the user's intent. " +
                "Current user dialect: " + dialect.getDisplayName() + ". " +
                "SAFETY RULES:\n" +
                "1. NEVER click on financial transfer/confirm buttons or banking apps.\n" +
                "2. NEVER reveal or type passwords, PINs, or verification OTP codes.\n" +
                "3. Always respond in valid JSON format with this exact schema:\n" +
                "{\n" +
                "  \"action\": \"CLICK\" | \"TYPE\" | \"SCROLL\" | \"ANSWER\" | \"STOP\",\n" +
                "  \"target\": \"Exact text or view ID on screen to interact with\",\n" +
                "  \"text\": \"Text to type if action is TYPE\",\n" +
                "  \"spokenReply\": \"Short, friendly Egyptian response explaining the action to user in their dialect\"\n" +
                "}";
    }

    private static ActionPlan parseActionPlan(String rawJson) {
        try {
            JSONObject root = new JSONObject(rawJson);
            JSONArray candidates = root.optJSONArray("candidates");
            if (candidates != null && candidates.length() > 0) {
                JSONObject firstCandidate = candidates.getJSONObject(0);
                JSONObject content = firstCandidate.optJSONObject("content");
                if (content != null) {
                    JSONArray parts = content.optJSONArray("parts");
                    if (parts != null && parts.length() > 0) {
                        String text = parts.getJSONObject(0).optString("text", "{}");
                        JSONObject planObj = new JSONObject(text);

                        String action = planObj.optString("action", "ANSWER");
                        String target = planObj.optString("target", "");
                        String typeText = planObj.optString("text", "");
                        String reply = planObj.optString("spokenReply", "حاضر يا باشا");

                        return new ActionPlan(action, target, typeText, reply);
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error parsing action plan: " + e.getMessage());
        }

        return new ActionPlan("ANSWER", "", "", "فهمت طلبك وبجهزهولك يا باشا");
    }
}
