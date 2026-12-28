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
 * Features automated multi-model failover, API key sanitization, and structured Egyptian responses.
 */
public class GeminiBrainClient {

    private static final String TAG = "GeminiBrainClient";
    private static final String PREF_NAME = "phonedive_secure_prefs";
    private static final String KEY_GEMINI_API = "gemini_api_key";
    private static final String KEY_WORKING_MODEL = "cached_working_gemini_model";

    // 2026 Production Candidate Models with Automatic Failover
    private static final String[] CANDIDATE_MODELS = {
            "gemini-2.5-flash",
            "gemini-2.0-flash",
            "gemini-flash-latest",
            "gemini-2.5-flash-lite",
            "gemini-3.8-flash"
    };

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
        if (apiKey == null) apiKey = "";
        String cleanKey = apiKey.trim().replaceAll("^[\"']|[\"']$", "");
        if (cleanKey.startsWith("key=")) cleanKey = cleanKey.substring(4).trim();

        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_GEMINI_API, cleanKey).apply();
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
     * Sends user command + screen summary to Gemini Flash with multi-model failover.
     */
    public static void queryBrain(Context context,
                                  String userQuery,
                                  String screenSummary,
                                  EgyptianDialectEngine.Dialect dialect,
                                  BrainCallback callback) {

        String rawKey = getApiKey(context);
        if (rawKey.isEmpty()) {
            if (callback != null) {
                callback.onError("مفتاح Gemini غير مسجل. يمكنك إضافته من التطبيق أو استخدام الأوامر المحلية أوفلاين!");
            }
            return;
        }

        final String apiKey = rawKey.trim().replaceAll("^[\"']|[\"']$", "");

        new Thread(() -> {
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            String cachedModel = prefs.getString(KEY_WORKING_MODEL, CANDIDATE_MODELS[0]);

            // Try cached model first, then the remaining candidates
            String[] tryModels = buildTryModelList(cachedModel);

            String lastErrorMessage = "تعذر الاتصال بسيرفر الذكاء الاصطناعي";
            boolean success = false;

            for (String modelName : tryModels) {
                try {
                    String resultJson = executeGeminiRequest(modelName, apiKey, userQuery, screenSummary, dialect);
                    if (resultJson != null) {
                        ActionPlan plan = parseActionPlan(resultJson);
                        // Cache the working model
                        prefs.edit().putString(KEY_WORKING_MODEL, modelName).apply();
                        success = true;

                        new Handler(Looper.getMainLooper()).post(() -> {
                            if (callback != null) callback.onSuccess(plan);
                        });
                        break;
                    }
                } catch (GeminiHttpException ghe) {
                    Log.w(TAG, "Model " + modelName + " failed: HTTP " + ghe.statusCode + " - " + ghe.getMessage());
                    if (ghe.statusCode == 404) {
                        // Model 404 -> Failover to next candidate model in list
                        lastErrorMessage = "تم محاولة الاتصال بنموذج أحدث..";
                        continue;
                    } else if (ghe.statusCode == 400) {
                        lastErrorMessage = "مفتاح Gemini غير صالح. يرجى التأكد من نسخه من Google AI Studio وحفظه بالتطبيق.";
                        break;
                    } else if (ghe.statusCode == 429) {
                        lastErrorMessage = "تم استهلاك الحصة المجانية المؤقتة لـ Gemini، انتظر دقيقة وجرب تاني.";
                        break;
                    } else {
                        lastErrorMessage = "خطأ في الاتصال (كود " + ghe.statusCode + "): " + ghe.getMessage();
                    }
                } catch (Throwable t) {
                    Log.e(TAG, "Network error with model " + modelName + ": " + t.getMessage());
                    lastErrorMessage = "تأكد من تشغيل باقة النت أو الواي فاي يا باشا";
                }
            }

            if (!success) {
                final String finalMsg = lastErrorMessage;
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (callback != null) callback.onError(finalMsg);
                });
            }
        }).start();
    }

    private static String[] buildTryModelList(String preferredModel) {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        set.add(preferredModel);
        for (String m : CANDIDATE_MODELS) {
            set.add(m);
        }
        return set.toArray(new String[0]);
    }

    private static class GeminiHttpException extends Exception {
        public final int statusCode;
        public GeminiHttpException(int code, String message) {
            super(message);
            this.statusCode = code;
        }
    }

    private static String executeGeminiRequest(String modelName,
                                              String apiKey,
                                              String userQuery,
                                              String screenSummary,
                                              EgyptianDialectEngine.Dialect dialect) throws Exception {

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

        // Generation Config
        JSONObject genConfig = new JSONObject();
        genConfig.put("responseMimeType", "application/json");
        genConfig.put("temperature", 0.2);
        requestJson.put("generationConfig", genConfig);

        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/"
                + modelName + ":generateContent?key=" + apiKey;

        URL url = new URL(endpoint);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(14000);
        conn.setDoOutput(true);

        byte[] postData = requestJson.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(postData);
        }

        int responseCode = conn.getResponseCode();
        if (responseCode == HttpURLConnection.HTTP_OK) {
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            conn.disconnect();
            return sb.toString();
        } else {
            // Read error details
            String errorDetail = "";
            try {
                if (conn.getErrorStream() != null) {
                    BufferedReader errBr = new BufferedReader(new InputStreamReader(conn.getErrorStream(), StandardCharsets.UTF_8));
                    StringBuilder errSb = new StringBuilder();
                    String errLine;
                    while ((errLine = errBr.readLine()) != null) {
                        errSb.append(errLine);
                    }
                    errBr.close();
                    errorDetail = errSb.toString();
                }
            } catch (Throwable ignored) {}
            conn.disconnect();
            throw new GeminiHttpException(responseCode, errorDetail);
        }
    }

    private static String buildSystemPrompt(EgyptianDialectEngine.Dialect dialect) {
        return "You are PhoneDive Masr, an intelligent mobile phone assistant tailored for Egypt. " +
                "User's Egyptian Dialect: " + dialect.getDisplayName() + ". " +
                "SAFETY RULES:\n" +
                "1. NEVER click on financial transfer/confirm buttons or banking apps.\n" +
                "2. NEVER reveal or type passwords, PINs, or verification OTP codes.\n" +
                "3. Always respond in valid JSON format with this exact schema:\n" +
                "{\n" +
                "  \"action\": \"CLICK\" | \"TYPE\" | \"SCROLL\" | \"ANSWER\" | \"STOP\",\n" +
                "  \"target\": \"Exact text or view ID on screen to interact with\",\n" +
                "  \"text\": \"Text to type if action is TYPE\",\n" +
                "  \"spokenReply\": \"Friendly, natural Egyptian response explaining the action to user in their dialect\"\n" +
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
