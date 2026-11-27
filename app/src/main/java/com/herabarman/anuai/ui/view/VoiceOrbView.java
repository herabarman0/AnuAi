package com.herabarman.anuai.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;

public class VoiceOrbView extends View {

    public enum Mode {
        IDLE,
        LISTENING,
        SPEAKING,
        THINKING
    }

    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcBounds = new RectF();

    private Mode mode = Mode.IDLE;
    private float targetAudioLevel = 0f;
    private float smoothAudioLevel = 0f;
    private float phase = 0f;

    private static final int BAR_COUNT = 44;
    private final float[] barLevels = new float[BAR_COUNT];

    public VoiceOrbView(Context context) {
        super(context);
        init();
    }

    public VoiceOrbView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public VoiceOrbView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(2.5f);

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);

        wavePaint.setStyle(Paint.Style.STROKE);
        wavePaint.setStrokeCap(Paint.Cap.ROUND);
        wavePaint.setStrokeWidth(4.5f);
    }

    public void setMode(Mode newMode) {
        this.mode = newMode;
        if (newMode == Mode.IDLE) {
            this.targetAudioLevel = 0f;
        }
        invalidate();
    }

    public void setAudioLevel(float normalizedLevel) {
        this.targetAudioLevel = Math.max(0f, Math.min(1f, normalizedLevel));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w / 2f;
        float cy = h / 2f;
        float maxRadius = Math.min(w, h) / 2f;

        float speed = (mode == Mode.IDLE) ? 0.025f : (mode == Mode.THINKING ? 0.09f : 0.06f);
        phase += speed;
        if (phase > Math.PI * 200f) phase = 0f;

        float target = targetAudioLevel;
        if (mode == Mode.SPEAKING) {
            target = 0.45f + 0.35f * (float) Math.abs(Math.sin(phase * 1.9f));
        } else if (mode == Mode.THINKING) {
            target = 0.3f + 0.2f * (float) Math.sin(phase * 2.5f);
        } else if (mode == Mode.IDLE) {
            target = 0.06f + 0.04f * (float) Math.sin(phase);
        }
        smoothAudioLevel += (target - smoothAudioLevel) * 0.22f;

        // 1. Soft ambient bioluminescent aura
        int glowAlpha = (mode == Mode.IDLE) ? 85 : 155;
        int c1 = Color.argb(glowAlpha, 34, 227, 255);
        int c2 = Color.argb(glowAlpha / 2, 155, 93, 229);
        int c3 = Color.argb(0, 5, 7, 14);
        float glowRadius = maxRadius * (0.86f + 0.14f * smoothAudioLevel);
        glowPaint.setShader(new RadialGradient(cx, cy, glowRadius,
                new int[]{c1, c2, c3},
                new float[]{0.35f, 0.72f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, glowRadius, glowPaint);

        // 2. Subtle concentric orbital hairline ring
        float innerOrbRadius = maxRadius * 0.62f;
        ringPaint.setColor(Color.argb(70, 255, 255, 255));
        canvas.drawCircle(cx, cy, innerOrbRadius + 8f, ringPaint);

        // 3. Rotating dual-tone luminous arc
        float arcRadius = innerOrbRadius + 14f;
        arcBounds.set(cx - arcRadius, cy - arcRadius, cx + arcRadius, cy + arcRadius);
        SweepGradient sweep = new SweepGradient(cx, cy,
                new int[]{
                        Color.TRANSPARENT,
                        Color.parseColor("#22E3FF"),
                        Color.parseColor("#9B5DE5"),
                        Color.parseColor("#FF5CA8"),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.25f, 0.55f, 0.8f, 1f});
        arcPaint.setShader(sweep);
        arcPaint.setStrokeWidth(mode == Mode.IDLE ? 3.5f : 5.5f);
        canvas.save();
        canvas.rotate((float) Math.toDegrees(phase), cx, cy);
        canvas.drawArc(arcBounds, 0f, 250f, false, arcPaint);
        canvas.restore();

        // 4. 44-bar circular audio-reactive spectrum around the core
        float baseWaveRadius = innerOrbRadius + 22f;
        float maxBarLen = (maxRadius - baseWaveRadius) * 0.88f;
        for (int i = 0; i < BAR_COUNT; i++) {
            double angle = (2.0 * Math.PI * i) / BAR_COUNT;
            float harmonic = (float) (0.5 + 0.5 * Math.sin(phase * 3.0 + i * 0.55));
            float desired = smoothAudioLevel * (0.4f + 0.6f * harmonic);
            barLevels[i] += (desired - barLevels[i]) * 0.3f;

            float len = Math.max(4f, barLevels[i] * maxBarLen);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);

            float sx = cx + baseWaveRadius * cos;
            float sy = cy + baseWaveRadius * sin;
            float ex = cx + (baseWaveRadius + len) * cos;
            float ey = cy + (baseWaveRadius + len) * sin;

            int barAlpha = (mode == Mode.IDLE) ? 95 : 220;
            wavePaint.setColor((i % 3 == 0)
                    ? Color.argb(barAlpha, 34, 227, 255)
                    : (i % 3 == 1)
                    ? Color.argb(barAlpha, 155, 93, 229)
                    : Color.argb(barAlpha, 255, 92, 168));
            canvas.drawLine(sx, sy, ex, ey, wavePaint);
        }

        postInvalidateOnAnimation();
    }
}
