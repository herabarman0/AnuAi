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

    private RadialGradient idleGlowShader;
    private RadialGradient activeGlowShader;
    private float cachedCx;
    private float cachedCy;
    private float cachedMaxRadius;
    private boolean shadersReady = false;

    private Mode mode = Mode.IDLE;
    private float targetAudioLevel = 0f;
    private float smoothAudioLevel = 0f;
    private float phase = 0f;
    private boolean firstDrawDone = false;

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
        ringPaint.setColor(Color.argb(48, 255, 255, 255));

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);

        wavePaint.setStyle(Paint.Style.STROKE);
        wavePaint.setStrokeCap(Paint.Cap.ROUND);
        wavePaint.setStrokeWidth(4.5f);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) {
            shadersReady = false;
            return;
        }
        cachedCx = w / 2f;
        cachedCy = h / 2f;
        cachedMaxRadius = Math.min(w, h) / 2f;

        float innerOrbRadius = cachedMaxRadius * 0.62f;
        float arcRadius = innerOrbRadius + 14f;
        arcBounds.set(cachedCx - arcRadius, cachedCy - arcRadius, cachedCx + arcRadius, cachedCy + arcRadius);

        SweepGradient sweep = new SweepGradient(cachedCx, cachedCy,
                new int[]{
                        Color.TRANSPARENT,
                        Color.parseColor("#60A5FA"),
                        Color.parseColor("#818CF8"),
                        Color.parseColor("#38BDF8"),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.25f, 0.55f, 0.8f, 1f});
        arcPaint.setShader(sweep);

        idleGlowShader = new RadialGradient(cachedCx, cachedCy, cachedMaxRadius,
                new int[]{
                        Color.argb(65, 96, 165, 250),
                        Color.argb(32, 99, 102, 241),
                        Color.argb(0, 7, 9, 15)
                },
                new float[]{0.35f, 0.72f, 1f},
                Shader.TileMode.CLAMP);

        activeGlowShader = new RadialGradient(cachedCx, cachedCy, cachedMaxRadius,
                new int[]{
                        Color.argb(135, 96, 165, 250),
                        Color.argb(67, 99, 102, 241),
                        Color.argb(0, 7, 9, 15)
                },
                new float[]{0.35f, 0.72f, 1f},
                Shader.TileMode.CLAMP);

        shadersReady = true;
    }

    public void setMode(Mode newMode) {
        if (this.mode == newMode) return;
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
        if (!shadersReady || cachedMaxRadius <= 0) return;

        float cx = cachedCx;
        float cy = cachedCy;
        float maxRadius = cachedMaxRadius;

        float speed = (mode == Mode.IDLE) ? 0.03f : (mode == Mode.THINKING ? 0.09f : 0.06f);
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

        // 1. Refined ambient sapphire aura (scaled smoothly without allocating new shaders)
        float glowScale = 0.86f + 0.14f * smoothAudioLevel;
        glowPaint.setShader(mode == Mode.IDLE ? idleGlowShader : activeGlowShader);
        canvas.save();
        canvas.scale(glowScale, glowScale, cx, cy);
        canvas.drawCircle(cx, cy, maxRadius, glowPaint);
        canvas.restore();

        // 2. Subtle concentric orbital hairline ring
        float innerOrbRadius = maxRadius * 0.62f;
        canvas.drawCircle(cx, cy, innerOrbRadius + 8f, ringPaint);

        // 3. Smooth luminous sweep arc
        arcPaint.setStrokeWidth(mode == Mode.IDLE ? 3f : 5f);
        canvas.save();
        canvas.rotate((float) Math.toDegrees(phase), cx, cy);
        canvas.drawArc(arcBounds, 0f, 240f, false, arcPaint);
        canvas.restore();

        // 4. 44-bar circular audio-reactive spectrum
        float baseWaveRadius = innerOrbRadius + 22f;
        float maxBarLen = (maxRadius - baseWaveRadius) * 0.86f;
        int barAlpha = (mode == Mode.IDLE) ? 75 : 210;
        for (int i = 0; i < BAR_COUNT; i++) {
            double angle = (2.0 * Math.PI * i) / BAR_COUNT;
            float harmonic = (float) (0.5 + 0.5 * Math.sin(phase * 3.0 + i * 0.55));
            float desired = smoothAudioLevel * (0.4f + 0.6f * harmonic);
            barLevels[i] += (desired - barLevels[i]) * 0.3f;

            float len = Math.max(3.5f, barLevels[i] * maxBarLen);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);

            float sx = cx + baseWaveRadius * cos;
            float sy = cy + baseWaveRadius * sin;
            float ex = cx + (baseWaveRadius + len) * cos;
            float ey = cy + (baseWaveRadius + len) * sin;

            wavePaint.setColor((i % 3 == 0)
                    ? Color.argb(barAlpha, 96, 165, 250)
                    : (i % 3 == 1)
                    ? Color.argb(barAlpha, 129, 140, 248)
                    : Color.argb(barAlpha, 56, 189, 248));
            canvas.drawLine(sx, sy, ex, ey, wavePaint);
        }

        if (isAttachedToWindow() && getWindowVisibility() == VISIBLE && isShown()) {
            if (!firstDrawDone) {
                firstDrawDone = true;
                postInvalidateDelayed(120L);
            } else if (mode == Mode.IDLE) {
                postInvalidateDelayed(33L);
            } else {
                postInvalidateOnAnimation();
            }
        }
    }
}
