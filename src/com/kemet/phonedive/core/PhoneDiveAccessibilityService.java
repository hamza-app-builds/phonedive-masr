package com.kemet.phonedive.core;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.kemet.phonedive.overlay.FloatingOrbService;
import com.kemet.phonedive.privacy.PrivacyRedactionGuard;
import com.kemet.phonedive.shield.FinancialShield;

import java.util.ArrayList;
import java.util.List;

/**
 * PhoneDive Masr - Core Accessibility Engine.
 * Provides on-screen reading, touch execution, gesture dispatch, and package monitoring
 * with zero-compromise security (no Play Protect bypass required).
 */
public class PhoneDiveAccessibilityService extends AccessibilityService {

    private static final String TAG = "PhoneDiveService";
    private static PhoneDiveAccessibilityService sInstance;

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private volatile boolean mIsExecuting = false;
    private String mCurrentPackage = "";

    public interface ExecutionCallback {
        void onComplete(boolean success, String message);
    }

    public static PhoneDiveAccessibilityService getInstance() {
        return sInstance;
    }

    public static boolean isServiceRunning() {
        return sInstance != null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sInstance = this;
        Log.i(TAG, "PhoneDive Accessibility Service Created.");
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        sInstance = this;
        Log.i(TAG, "PhoneDive Accessibility Service Connected.");
        
        // Auto-launch floating orb if overlay permission granted
        try {
            Intent orbIntent = new Intent(this, FloatingOrbService.class);
            startService(orbIntent);
        } catch (Exception e) {
            Log.w(TAG, "Could not auto-start FloatingOrbService: " + e.getMessage());
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;

        CharSequence pkg = event.getPackageName();
        if (pkg != null) {
            String packageName = pkg.toString();
            mCurrentPackage = packageName;

            // 1. Financial & Banking Shield Check
            if (FinancialShield.isFinancialApp(packageName)) {
                if (mIsExecuting) {
                    stopAllActions();
                }
                FinancialShield.triggerFinancialAlert(this, packageName);
                return;
            }

            // 2. Anti-Scam OTP Monitor (Check Notification text)
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                List<CharSequence> texts = event.getText();
                if (texts != null && !texts.isEmpty()) {
                    for (CharSequence text : texts) {
                        PrivacyRedactionGuard.checkNotificationForScamOTP(this, text.toString());
                    }
                }
            }
        }
    }

    @Override
    public void onInterrupt() {
        Log.w(TAG, "PhoneDive Accessibility Service Interrupted.");
        stopAllActions();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        sInstance = null;
        Log.i(TAG, "PhoneDive Accessibility Service Destroyed.");
    }

    public String getCurrentPackage() {
        return mCurrentPackage;
    }

    public boolean isExecuting() {
        return mIsExecuting;
    }

    public void setExecuting(boolean executing) {
        this.mIsExecuting = executing;
    }

    public void stopAllActions() {
        mIsExecuting = false;
        FloatingOrbService.updateOrbState(FloatingOrbService.OrbState.IDLE, "تم الإيقاف يا باشا");
        Log.i(TAG, "Emergency Halt: All automation stopped.");
    }

    // ==========================================
    // Screen Reading & Node Inspection
    // ==========================================

    public static class ScreenElement {
        public final String id;
        public final String text;
        public final String contentDescription;
        public final String className;
        public final Rect bounds;
        public final boolean isClickable;
        public final boolean isEditable;
        public final AccessibilityNodeInfo node;

        public ScreenElement(AccessibilityNodeInfo node) {
            this.node = node;
            this.id = node.getViewIdResourceName() != null ? node.getViewIdResourceName() : "";
            this.text = node.getText() != null ? node.getText().toString() : "";
            this.contentDescription = node.getContentDescription() != null ? node.getContentDescription().toString() : "";
            this.className = node.getClassName() != null ? node.getClassName().toString() : "";
            this.isClickable = node.isClickable();
            this.isEditable = node.isEditable();
            this.bounds = new Rect();
            node.getBoundsInScreen(this.bounds);
        }

        public String getReadableLabel() {
            if (!text.isEmpty()) return text;
            if (!contentDescription.isEmpty()) return contentDescription;
            if (!id.isEmpty()) {
                int lastSlash = id.lastIndexOf('/');
                return lastSlash != -1 ? id.substring(lastSlash + 1) : id;
            }
            return "";
        }
    }

    public List<ScreenElement> dumpInteractiveElements() {
        List<ScreenElement> elements = new ArrayList<>();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return elements;

        traverseNode(root, elements);
        return elements;
    }

    private void traverseNode(AccessibilityNodeInfo node, List<ScreenElement> list) {
        if (node == null) return;

        if (node.isVisibleToUser()) {
            boolean hasText = (node.getText() != null && node.getText().length() > 0);
            boolean hasDesc = (node.getContentDescription() != null && node.getContentDescription().length() > 0);
            if (node.isClickable() || node.isEditable() || node.isScrollable() || hasText || hasDesc) {
                // Apply privacy redaction on passwords
                if (!node.isPassword()) {
                    list.add(new ScreenElement(node));
                }
            }
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                traverseNode(child, list);
            }
        }
    }

    public String buildScreenTextSummary() {
        List<ScreenElement> elements = dumpInteractiveElements();
        StringBuilder sb = new StringBuilder();
        sb.append("Current App: ").append(mCurrentPackage).append("\n");
        sb.append("Visible Elements:\n");

        int index = 1;
        for (ScreenElement el : elements) {
            String label = el.getReadableLabel();
            if (!label.trim().isEmpty()) {
                sb.append(index++)
                  .append(". [")
                  .append(el.isClickable ? "Button/Clickable" : el.isEditable ? "Input" : "Text")
                  .append("] \"")
                  .append(label)
                  .append("\" (bounds: ")
                  .append(el.bounds.centerX()).append(",").append(el.bounds.centerY())
                  .append(")\n");
            }
        }
        return sb.toString();
    }

    // ==========================================
    // Gesture & Touch Execution
    // ==========================================

    public boolean clickText(String targetText, ExecutionCallback callback) {
        if (FinancialShield.isFinancialApp(mCurrentPackage)) {
            if (callback != null) callback.onComplete(false, "محظور في التطبيقات المالية");
            return false;
        }

        List<ScreenElement> elements = dumpInteractiveElements();
        String lowerTarget = targetText.toLowerCase().trim();

        for (ScreenElement el : elements) {
            String label = el.getReadableLabel().toLowerCase();
            if (label.contains(lowerTarget)) {
                return clickElement(el, callback);
            }
        }

        if (callback != null) callback.onComplete(false, "العنصر غير موجود: " + targetText);
        return false;
    }

    public boolean clickElement(ScreenElement element, ExecutionCallback callback) {
        if (element == null) return false;

        // Try direct accessibility click first
        if (element.node != null && element.node.isClickable()) {
            boolean success = element.node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            if (success) {
                if (callback != null) callback.onComplete(true, "تم النقر بنجاح");
                return true;
            }
        }

        // Fallback: Dispatch precise physical tap gesture at element center
        return clickCoordinates(element.bounds.centerX(), element.bounds.centerY(), callback);
    }

    public boolean clickCoordinates(float x, float y, ExecutionCallback callback) {
        if (FinancialShield.isFinancialApp(mCurrentPackage)) {
            if (callback != null) callback.onComplete(false, "محظور في التطبيقات المالية");
            return false;
        }

        Path clickPath = new Path();
        clickPath.moveTo(x, y);

        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(clickPath, 0, 80);
        GestureDescription.Builder builder = new GestureDescription.Builder();
        builder.addStroke(stroke);

        return dispatchGesture(builder.build(), new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                super.onCompleted(gestureDescription);
                if (callback != null) callback.onComplete(true, "تم النقر على الإحداثيات: " + (int)x + "," + (int)y);
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                super.onCancelled(gestureDescription);
                if (callback != null) callback.onComplete(false, "تم إلغاء النقر");
            }
        }, null);
    }

    public boolean scrollScreen(boolean scrollDown, ExecutionCallback callback) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) {
            AccessibilityNodeInfo scrollable = findFirstScrollable(root);
            if (scrollable != null) {
                int action = scrollDown ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
                boolean res = scrollable.performAction(action);
                if (res) {
                    if (callback != null) callback.onComplete(true, "تم التمرير");
                    return true;
                }
            }
        }

        // Fallback: Gesture swipe
        int width = getResources().getDisplayMetrics().widthPixels;
        int height = getResources().getDisplayMetrics().heightPixels;
        float startX = width / 2.0f;
        float startY = scrollDown ? height * 0.75f : height * 0.25f;
        float endY = scrollDown ? height * 0.25f : height * 0.75f;

        Path swipePath = new Path();
        swipePath.moveTo(startX, startY);
        swipePath.lineTo(startX, endY);

        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(swipePath, 0, 300);
        GestureDescription.Builder builder = new GestureDescription.Builder();
        builder.addStroke(stroke);

        return dispatchGesture(builder.build(), new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                super.onCompleted(gestureDescription);
                if (callback != null) callback.onComplete(true, "تم التمرير بالإيماءة");
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                super.onCancelled(gestureDescription);
                if (callback != null) callback.onComplete(false, "فشل التمرير");
            }
        }, null);
    }

    private AccessibilityNodeInfo findFirstScrollable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isScrollable()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo s = findFirstScrollable(node.getChild(i));
            if (s != null) return s;
        }
        return null;
    }

    public boolean typeText(String text, ExecutionCallback callback) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            if (callback != null) callback.onComplete(false, "لا توجد نافذة نشطة");
            return false;
        }

        AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (focused == null) {
            // Find first editable node
            focused = findFirstEditable(root);
        }

        if (focused != null && focused.isEditable()) {
            Bundle arguments = new Bundle();
            arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
            boolean success = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments);
            if (callback != null) callback.onComplete(success, success ? "تمت الكتابة بنجاح" : "فشلت الكتابة");
            return success;
        }

        if (callback != null) callback.onComplete(false, "لم يتم العثور على حقل إدخال");
        return false;
    }

    private AccessibilityNodeInfo findFirstEditable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo e = findFirstEditable(node.getChild(i));
            if (e != null) return e;
        }
        return null;
    }

    public boolean goHome() {
        return performGlobalAction(GLOBAL_ACTION_HOME);
    }

    public boolean goBack() {
        return performGlobalAction(GLOBAL_ACTION_BACK);
    }

    public boolean openNotifications() {
        return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
    }

    public boolean openRecents() {
        return performGlobalAction(GLOBAL_ACTION_RECENTS);
    }
}
