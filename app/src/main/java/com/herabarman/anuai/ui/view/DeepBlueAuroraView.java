package com.herabarman.anuai.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;

public class DeepBlueAuroraView extends View {

    private final Paint topGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bottomGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float topCx, topCy, topRadius;
    private float bottomCx, bottomCy, bottomRadius;
    private boolean shadersReady = false;

    public DeepBlueAuroraView(Context context) {
        super(context);
    }

    public DeepBlueAuroraView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public DeepBlueAuroraView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) {
            shadersReady = false;
            return;
        }
        float maxDim = Math.max(w, h);
        topCx = w * 0.5f;
        topCy = h * 0.24f;
        topRadius = maxDim * 0.52f;
        topGlowPaint.setShader(new RadialGradient(
                topCx, topCy, topRadius,
                new int[]{
                        Color.argb(54, 59, 130, 246),
                        Color.argb(24, 56, 189, 248),
                        Color.argb(0, 7, 9, 15)
                },
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP
        ));

        bottomCx = w * 0.15f;
        bottomCy = h * 0.85f;
        bottomRadius = maxDim * 0.46f;
        bottomGlowPaint.setShader(new RadialGradient(
                bottomCx, bottomCy, bottomRadius,
                new int[]{
                        Color.argb(38, 99, 102, 241),
                        Color.argb(16, 59, 130, 246),
                        Color.argb(0, 7, 9, 15)
                },
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP
        ));
        shadersReady = true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!shadersReady) return;
        canvas.drawCircle(topCx, topCy, topRadius, topGlowPaint);
        canvas.drawCircle(bottomCx, bottomCy, bottomRadius, bottomGlowPaint);
    }
}
