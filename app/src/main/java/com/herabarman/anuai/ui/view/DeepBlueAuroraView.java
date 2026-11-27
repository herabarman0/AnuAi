package com.herabarman.anuai.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;

public class DeepBlueAuroraView extends View {

    private final Paint blobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public DeepBlueAuroraView(Context context) {
        super(context);
        init();
    }

    public DeepBlueAuroraView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public DeepBlueAuroraView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRenderEffect(RenderEffect.createBlurEffect(110f, 110f, Shader.TileMode.CLAMP));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        // Whisper-soft sapphire ambient halo behind the upper orb region
        drawGlow(canvas, w * 0.5f, h * 0.24f, Math.max(w, h) * 0.48f,
                Color.argb(48, 59, 130, 246), Color.argb(0, 7, 9, 15));

        // Subtle cool indigo depth at bottom-left
        drawGlow(canvas, w * 0.15f, h * 0.85f, Math.max(w, h) * 0.42f,
                Color.argb(32, 99, 102, 241), Color.argb(0, 7, 9, 15));
    }

    private void drawGlow(Canvas canvas, float cx, float cy, float radius, int centerColor, int edgeColor) {
        blobPaint.setShader(new RadialGradient(
                cx, cy, radius,
                new int[]{centerColor, edgeColor},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(cx, cy, radius, blobPaint);
    }
}
