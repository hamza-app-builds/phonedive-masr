package com.kemet.phonedive;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.kemet.phonedive.ai.GeminiBrainClient;
import com.kemet.phonedive.core.PhoneDiveAccessibilityService;
import com.kemet.phonedive.dialects.EgyptianDialectEngine;
import com.kemet.phonedive.engine.EgyptianVoiceSynthesizer;
import com.kemet.phonedive.engine.VoiceCommandProcessor;
import com.kemet.phonedive.engine.WakeWordDetector;
import com.kemet.phonedive.overlay.FloatingOrbService;
import com.kemet.phonedive.shield.FinancialShield;

/**
 * Main Activity dashboard for PhoneDive Masr.
 * Manages permissions, dialect preferences, Gemini API credentials, and live testing.
 */
public class MainActivity extends Activity {

    private static final int REQUEST_AUDIO_PERMISSION = 101;

    private TextView mTvAccessibilityStatus;
    private Button mBtnEnableAccessibility;

    private TextView mTvOverlayStatus;
    private Button mBtnEnableOverlay;

    private TextView mTvMicStatus;
    private Button mBtnEnableMic;

    private Spinner mSpinnerDialect;
    private EditText mEtGeminiKey;
    private Button mBtnSaveKey;
    private Button mBtnGetFreeKey;

    private Button mBtnTestVoice;
    private Button mBtnTestShield;
    private Button mBtnTtsSettings;
    private Switch mSwitchWakeWord;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bindViews();
        setupDialectSpinner();
        setupApiKeySection();
        setupTestButtons();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePermissionStatuses();
        if (mSwitchWakeWord != null) {
            mSwitchWakeWord.setChecked(WakeWordDetector.isShakeToTalkEnabled(this));
        }
    }

    private void bindViews() {
        mTvAccessibilityStatus = findViewById(R.id.tv_accessibility_status);
        mBtnEnableAccessibility = findViewById(R.id.btn_enable_accessibility);

        mTvOverlayStatus = findViewById(R.id.tv_overlay_status);
        mBtnEnableOverlay = findViewById(R.id.btn_enable_overlay);

        mTvMicStatus = findViewById(R.id.tv_mic_status);
        mBtnEnableMic = findViewById(R.id.btn_enable_mic);

        mSwitchWakeWord = findViewById(R.id.switch_wake_word);
        if (mSwitchWakeWord != null) {
            mSwitchWakeWord.setChecked(WakeWordDetector.isShakeToTalkEnabled(this));
            mSwitchWakeWord.setOnCheckedChangeListener((buttonView, isChecked) -> {
                WakeWordDetector.setShakeToTalkEnabled(this, isChecked);
                Toast.makeText(this, isChecked ? "تم تفعيل الاستماع بهز الموبايل!" : "تم إيقاف الاستماع بالهز", Toast.LENGTH_SHORT).show();
            });
        }

        mSpinnerDialect = findViewById(R.id.spinner_dialect);
        mEtGeminiKey = findViewById(R.id.et_gemini_key);
        mBtnSaveKey = findViewById(R.id.btn_save_key);
        mBtnGetFreeKey = findViewById(R.id.btn_get_free_key);

        mBtnTestVoice = findViewById(R.id.btn_test_voice);
        mBtnTestShield = findViewById(R.id.btn_test_shield);
        mBtnTtsSettings = findViewById(R.id.btn_tts_settings);

        mBtnEnableAccessibility.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            startActivity(intent);
        });

        mBtnEnableOverlay.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            }
        });

        mBtnEnableMic.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_AUDIO_PERMISSION);
            }
        });

        if (mBtnGetFreeKey != null) {
            mBtnGetFreeKey.setOnClickListener(v -> {
                Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey"));
                startActivity(browserIntent);
            });
        }

        if (mBtnTtsSettings != null) {
            mBtnTtsSettings.setOnClickListener(v -> {
                try {
                    Intent ttsIntent = new Intent("com.android.settings.TTS_SETTINGS");
                    startActivity(ttsIntent);
                } catch (Throwable t) {
                    // Fallback to general settings
                    try {
                        startActivity(new Intent(Settings.ACTION_SETTINGS));
                    } catch (Throwable ignored) {}
                }
            });
        }
    }

    private void updatePermissionStatuses() {
        // 1. Accessibility Service check
        boolean accessibilityOk = isAccessibilityServiceEnabled(this);
        if (accessibilityOk) {
            mTvAccessibilityStatus.setText("خدمة الوصول: مفعلة بنجاح ✅");
            mTvAccessibilityStatus.setTextColor(Color.parseColor("#10B981"));
            mBtnEnableAccessibility.setVisibility(View.GONE);
        } else {
            mTvAccessibilityStatus.setText("خدمة الوصول: غير مفعلة ⚠️");
            mTvAccessibilityStatus.setTextColor(Color.parseColor("#EF4444"));
            mBtnEnableAccessibility.setVisibility(View.VISIBLE);
        }

        // 2. Overlay permission check
        boolean overlayOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this);
        if (overlayOk) {
            mTvOverlayStatus.setText("الزر العائم: مسموح به ✅");
            mTvOverlayStatus.setTextColor(Color.parseColor("#10B981"));
            mBtnEnableOverlay.setVisibility(View.GONE);

            if (FloatingOrbService.getInstance() == null) {
                try {
                    startService(new Intent(this, FloatingOrbService.class));
                } catch (Throwable ignored) {}
            }
        } else {
            mTvOverlayStatus.setText("الزر العائم: يحتاج إذن ⚠️");
            mTvOverlayStatus.setTextColor(Color.parseColor("#EF4444"));
            mBtnEnableOverlay.setVisibility(View.VISIBLE);
        }

        // 3. Microphone permission check
        boolean micOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        if (micOk) {
            mTvMicStatus.setText("الميكروفون: مصرح به ✅");
            mTvMicStatus.setTextColor(Color.parseColor("#10B981"));
            mBtnEnableMic.setVisibility(View.GONE);
        } else {
            mTvMicStatus.setText("الميكروفون: غير ممنوح ⚠️");
            mTvMicStatus.setTextColor(Color.parseColor("#EF4444"));
            mBtnEnableMic.setVisibility(View.VISIBLE);
        }
    }

    private boolean isAccessibilityServiceEnabled(Context context) {
        if (PhoneDiveAccessibilityService.isServiceRunning()) return true;

        String expectedServiceName = context.getPackageName() + "/" + PhoneDiveAccessibilityService.class.getName();
        String enabledServices = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabledServices == null) return false;

        TextUtils.SimpleStringSplitter colonSplitter = new TextUtils.SimpleStringSplitter(':');
        colonSplitter.setString(enabledServices);
        while (colonSplitter.hasNext()) {
            String componentName = colonSplitter.next();
            if (componentName.equalsIgnoreCase(expectedServiceName)) {
                return true;
            }
        }
        return false;
    }

    private void setupDialectSpinner() {
        String[] dialects = {
                "كشف تلقائي للهجة (مستحسن)",
                "اللهجة القاهرية (عامية القاهرة)",
                "اللهجة الصعيدية (صعيد مصر)",
                "اللهجة الإسكندرانية",
                "اللهجة البحرية (وجه بحري والدلتا)",
                "اللهجة البدوية (سيناء ومطروح)",
                "اللهجة النوبية (أهل النوبة وأسوان)"
        };

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, dialects);
        mSpinnerDialect.setAdapter(adapter);
    }

    private void setupApiKeySection() {
        String existingKey = GeminiBrainClient.getApiKey(this);
        if (!existingKey.isEmpty()) {
            mEtGeminiKey.setText(existingKey);
        }

        mBtnSaveKey.setOnClickListener(v -> {
            String newKey = mEtGeminiKey.getText().toString().trim();
            GeminiBrainClient.saveApiKey(this, newKey);
            Toast.makeText(this, "تم حفظ مفتاح Gemini بأمان محلياً!", Toast.LENGTH_SHORT).show();
        });
    }

    private void setupTestButtons() {
        mBtnTestVoice.setOnClickListener(v -> {
            VoiceCommandProcessor.startVoiceListening(this);
        });

        mBtnTestShield.setOnClickListener(v -> {
            FinancialShield.triggerFinancialAlert(this, "com.ipn.egypt");
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_AUDIO_PERMISSION) {
            updatePermissionStatuses();
        }
    }
}
