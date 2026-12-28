package com.kemet.phonedive.overlay;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Custom animated Floating Action Orb.
 * Renders glowing Kemet gradients, breathing pulse effects, and live state feedback.
 */
public class FloatingOrbView extends View {

    private final Paint mBasePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private FloatingOrbService.OrbState mState = FloatingOrbService.OrbState.IDLE;
    private float mPulseFraction = 0f;
    private float mRotationAngle = 0f;
    private ValueAnimator mPulseAnimator;
    private ValueAnimator mRotateAnimator;

    public FloatingOrbView(Context context) {
        super(context);
        init();
    }

    private void init() {
        mRingPaint.setStyle(Paint.Style.STROKE);
        mRingPaint.setStrokeWidth(6f);

        mIconPaint.setColor(Color.WHITE);
        mIconPaint.setStyle(Paint.Style.FILL);

        // Breathing pulse animation
        mPulseAnimator = ValueAnimator.ofFloat(0f, 1f);
        mPulseAnimator.setDuration(1400);
        mPulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        mPulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        mPulseAnimator.addUpdateListener(animation -> {
            mPulseFraction = (float) animation.getAnimatedValue();
            invalidate();
        });
        mPulseAnimator.start();

        // Continuous rotation for Thinking state
        mRotateAnimator = ValueAnimator.ofFloat(0f, 360f);
        mRotateAnimator.setDuration(2000);
        mRotateAnimator.setInterpolator(new LinearInterpolator());
        mRotateAnimator.setRepeatCount(ValueAnimator.INFINITE);
        mRotateAnimator.addUpdateListener(animation -> {
            mRotationAngle = (float) animation.getAnimatedValue();
            if (mState == FloatingOrbService.OrbState.THINKING) {
                invalidate();
            }
        });
        mRotateAnimator.start();
    }

    public void setState(FloatingOrbService.OrbState state) {
        this.mState = state;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int cx = getWidth() / 2;
        int cy = getHeight() / 2;
        float baseRadius = Math.min(cx, cy) * 0.70f;
        float pulseRadius = baseRadius + (mPulseFraction * 8f);

        int mainColor;
        int glowColor;

        switch (mState) {
            case LISTENING:
                mainColor = Color.parseColor("#3B82F6"); // Bright Blue
                glowColor = Color.parseColor("#1D4ED8");
                break;
            case THINKING:
                mainColor = Color.parseColor("#8B5CF6"); // Purple
                glowColor = Color.parseColor("#6D28D9");
                break;
            case EXECUTING:
                mainColor = Color.parseColor("#10B981"); // Emerald Green
                glowColor = Color.parseColor("#047857");
                break;
            case ALERT:
                mainColor = Color.parseColor("#EF4444"); // Red
                glowColor = Color.parseColor("#B91C1C");
                break;
            case IDLE:
            default:
                mainColor = Color.parseColor("#06B6D4"); // Nile Cyan
                glowColor = Color.parseColor("#0E7490");
                break;
        }

        // 1. Draw outer glowing aura
        mGlowPaint.setColor(glowColor);
        mGlowPaint.setAlpha((int) (80 + (mPulseFraction * 90)));
        canvas.drawCircle(cx, cy, pulseRadius + 6f, mGlowPaint);

        // 2. Draw core gradient body
        RadialGradient gradient = new RadialGradient(
                cx - (baseRadius * 0.3f), cy - (baseRadius * 0.3f),
                baseRadius,
                Color.parseColor("#FFFFFF"),
                mainColor,
                Shader.TileMode.CLAMP
        );
        mBasePaint.setShader(gradient);
        canvas.drawCircle(cx, cy, baseRadius, mBasePaint);

        // 3. Draw animated outer tech ring
        mRingPaint.setColor(mainColor);
        mRingPaint.setAlpha(220);
        if (mState == FloatingOrbService.OrbState.THINKING) {
            canvas.save();
            canvas.rotate(mRotationAngle, cx, cy);
            canvas.drawCircle(cx, cy, baseRadius + 3f, mRingPaint);
            canvas.restore();
        } else {
            canvas.drawCircle(cx, cy, baseRadius + 2f, mRingPaint);
        }

        // 4. Draw center symbol based on state
        drawCenterGlyph(canvas, cx, cy, baseRadius);
    }

    private void drawCenterGlyph(Canvas canvas, int cx, int cy, float radius) {
        float glyphSize = radius * 0.35f;

        if (mState == FloatingOrbService.OrbState.ALERT) {
            // Draw Stop Hand / Square
            mIconPaint.setColor(Color.WHITE);
            canvas.drawRect(cx - glyphSize, cy - glyphSize, cx + glyphSize, cy + glyphSize, mIconPaint);
        } else if (mState == FloatingOrbService.OrbState.LISTENING) {
            // Draw Mic / Sound wave dot
            mIconPaint.setColor(Color.WHITE);
            canvas.drawCircle(cx, cy, glyphSize * 0.8f, mIconPaint);
        } else {
            // Draw Paper Plane / Dive arrowhead in Pharaoh Gold (#F59E0B)
            mIconPaint.setColor(Color.parseColor("#F59E0B"));
            android.graphics.Path path = new android.graphics.Path();
            path.moveTo(cx - glyphSize, cy - (glyphSize * 0.8f));
            path.lineTo(cx + glyphSize, cy);
            path.lineTo(cx - glyphSize, cy + (glyphSize * 0.8f));
            path.lineTo(cx - (glyphSize * 0.4f), cy);
            path.close();
            canvas.drawPath(path, mIconPaint);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (mPulseAnimator != null) mPulseAnimator.cancel();
        if (mRotateAnimator != null) mRotateAnimator.cancel();
    }
}
