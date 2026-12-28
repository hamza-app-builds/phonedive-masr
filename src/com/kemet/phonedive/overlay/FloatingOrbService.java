package com.kemet.phonedive.overlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.kemet.phonedive.R;
import com.kemet.phonedive.core.PhoneDiveAccessibilityService;
import com.kemet.phonedive.engine.VoiceCommandProcessor;
import com.kemet.phonedive.engine.WakeWordDetector;

/**
 * Foreground Service maintaining the interactive Floating Action Orb.
 * Manages dragging, snapping, touch menus, and live status banners.
 */
public class FloatingOrbService extends Service {

    private static final String TAG = "FloatingOrbService";
    private static final String CHANNEL_ID = "phonedive_orb_channel";
    private static final int NOTIFICATION_ID = 1001;

    public enum OrbState {
        IDLE,
        LISTENING,
        THINKING,
        EXECUTING,
        ALERT
    }

    private static FloatingOrbService sInstance;

    private WindowManager mWindowManager;
    private FrameLayout mRootContainer;
    private FloatingOrbView mOrbView;
    private TextView mStatusPill;
    private LinearLayout mQuickMenu;

    private WindowManager.LayoutParams mParams;
    private final Handler mHandler = new Handler(Looper.getMainLooper());

    private boolean isMenuOpen = false;
    private OrbState mCurrentState = OrbState.IDLE;

    public static FloatingOrbService getInstance() {
        return sInstance;
    }

    public static void updateOrbState(OrbState state, String message) {
        if (sInstance != null) {
            sInstance.mHandler.post(() -> sInstance.applyState(state, message));
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sInstance = this;

        startForegroundNotification();

        if (Settings.canDrawOverlays(this)) {
            initFloatingViews();
            WakeWordDetector.start(this);
        } else {
            Log.w(TAG, "SYSTEM_ALERT_WINDOW permission not granted.");
            stopSelf();
        }
    }

    private void startForegroundNotification() {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "PhoneDive Masr Assistant Overlay",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Shows active floating assistant status");
            if (manager != null) manager.createNotificationChannel(channel);
        }

        Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        builder.setContentTitle("دايف مصر نشط")
                .setContentText("المساعد الصوتي والتحكم الذكي جاهز")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true);

        startForeground(NOTIFICATION_ID, builder.build());
    }

    private void initFloatingViews() {
        mWindowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        int layoutFlag;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            layoutFlag = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        } else {
            layoutFlag = WindowManager.LayoutParams.TYPE_PHONE;
        }

        mParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );

        mParams.gravity = Gravity.TOP | Gravity.START;
        mParams.x = 40;
        mParams.y = 250;

        // Root container for Orb + Status Pill + Menu
        mRootContainer = new FrameLayout(this);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);

        // 1. Status Floating Pill
        mStatusPill = new TextView(this);
        mStatusPill.setText("جاهز يا باشا");
        mStatusPill.setTextColor(Color.WHITE);
        mStatusPill.setTextSize(12f);
        mStatusPill.setPadding(24, 8, 24, 8);
        mStatusPill.setVisibility(View.GONE);

        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(Color.parseColor("#E60B0F19"));
        pillBg.setCornerRadius(40f);
        pillBg.setStroke(2, Color.parseColor("#06B6D4"));
        mStatusPill.setBackground(pillBg);

        // 2. Animated Orb View (64dp x 64dp)
        int orbSizePx = (int) (64 * getResources().getDisplayMetrics().density);
        mOrbView = new FloatingOrbView(this);
        LinearLayout.LayoutParams orbParams = new LinearLayout.LayoutParams(orbSizePx, orbSizePx);
        orbParams.gravity = Gravity.CENTER_HORIZONTAL;

        // 3. Quick Action Menu
        mQuickMenu = createQuickActionMenu();
        mQuickMenu.setVisibility(View.GONE);

        layout.addView(mStatusPill);
        layout.addView(mOrbView, orbParams);
        layout.addView(mQuickMenu);

        mRootContainer.addView(layout);

        setupTouchAndDrag();

        mWindowManager.addView(mRootContainer, mParams);
    }

    private LinearLayout createQuickActionMenu() {
        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.HORIZONTAL);
        menu.setGravity(Gravity.CENTER);
        menu.setPadding(16, 12, 16, 12);

        GradientDrawable menuBg = new GradientDrawable();
        menuBg.setColor(Color.parseColor("#F2151D2E"));
        menuBg.setCornerRadius(30f);
        menuBg.setStroke(2, Color.parseColor("#F59E0B"));
        menu.setBackground(menuBg);

        // Mic Button
        TextView micBtn = createMenuButton("🎙️ صوت", () -> {
            toggleMenu(false);
            VoiceCommandProcessor.startVoiceListening(this);
        });

        // WhatsApp Shortcut
        TextView waBtn = createMenuButton("💬 واتساب", () -> {
            toggleMenu(false);
            VoiceCommandProcessor.processVoiceCommand(this, "افتح الواتساب");
        });

        // Emergency Stop Button
        TextView stopBtn = createMenuButton("🛑 إيقاف", () -> {
            toggleMenu(false);
            PhoneDiveAccessibilityService service = PhoneDiveAccessibilityService.getInstance();
            if (service != null) service.stopAllActions();
            applyState(OrbState.IDLE, "تم الإيقاف فوراً");
        });

        menu.addView(micBtn);
        menu.addView(waBtn);
        menu.addView(stopBtn);

        return menu;
    }

    private TextView createMenuButton(String text, Runnable onClick) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(12f);
        tv.setPadding(20, 10, 20, 10);
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private void setupTouchAndDrag() {
        mOrbView.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private long touchStartTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = mParams.x;
                        initialY = mParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        touchStartTime = System.currentTimeMillis();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        mParams.x = initialX + (int) (event.getRawX() - initialTouchX);
                        mParams.y = initialY + (int) (event.getRawY() - initialTouchY);
                        mWindowManager.updateViewLayout(mRootContainer, mParams);
                        return true;

                    case MotionEvent.ACTION_UP:
                        long duration = System.currentTimeMillis() - touchStartTime;
                        float deltaX = Math.abs(event.getRawX() - initialTouchX);
                        float deltaY = Math.abs(event.getRawY() - initialTouchY);

                        if (duration < 250 && deltaX < 15 && deltaY < 15) {
                            // Click detected!
                            onOrbClicked();
                        } else {
                            // Drag released -> Snap smoothly to nearest side
                            snapToScreenEdge();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void onOrbClicked() {
        if (mCurrentState == OrbState.EXECUTING) {
            // Immediate Emergency Stop on Tap during action execution
            PhoneDiveAccessibilityService service = PhoneDiveAccessibilityService.getInstance();
            if (service != null) service.stopAllActions();
            applyState(OrbState.IDLE, "تم الإيقاف");
            return;
        }

        // Toggle Quick Action Menu
        toggleMenu(!isMenuOpen);
    }

    private void toggleMenu(boolean open) {
        isMenuOpen = open;
        mQuickMenu.setVisibility(open ? View.VISIBLE : View.GONE);
    }

    private void snapToScreenEdge() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int screenWidth = dm.widthPixels;
        int targetX = (mParams.x < screenWidth / 2) ? 20 : (screenWidth - mRootContainer.getWidth() - 20);
        mParams.x = Math.max(10, targetX);
        try {
            mWindowManager.updateViewLayout(mRootContainer, mParams);
        } catch (Exception ignored) {}
    }

    public void applyState(OrbState state, String message) {
        this.mCurrentState = state;
        if (mOrbView != null) mOrbView.setState(state);

        if (mStatusPill != null) {
            if (message != null && !message.trim().isEmpty()) {
                mStatusPill.setText(message);
                mStatusPill.setVisibility(View.VISIBLE);
                mHandler.removeCallbacks(mHidePillRunnable);
                mHandler.postDelayed(mHidePillRunnable, 4000);
            } else {
                mStatusPill.setVisibility(View.GONE);
            }
        }
    }

    private final Runnable mHidePillRunnable = () -> {
        if (mStatusPill != null && mCurrentState == OrbState.IDLE) {
            mStatusPill.setVisibility(View.GONE);
        }
    };

    @Override
    public void onDestroy() {
        super.onDestroy();
        sInstance = null;
        WakeWordDetector.stop();
        if (mWindowManager != null && mRootContainer != null) {
            try {
                mWindowManager.removeView(mRootContainer);
            } catch (Exception ignored) {}
        }
    }
}
