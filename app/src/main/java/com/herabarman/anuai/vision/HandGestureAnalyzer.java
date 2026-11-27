package com.herabarman.anuai.vision;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RectF;

public class HandGestureAnalyzer {

    public enum GestureEvent {
        NONE,
        MOVE_POINTER,
        CLICK,
        SCROLL_UP,
        SCROLL_DOWN,
        SWIPE_LEFT,
        SWIPE_RIGHT
    }

    public static class Result {
        public final boolean handDetected;
        public final float normX;
        public final float normY;
        public final float areaRatio;
        public final GestureEvent event;

        public Result(boolean handDetected, float normX, float normY, float areaRatio, GestureEvent event) {
            this.handDetected = handDetected;
            this.normX = normX;
            this.normY = normY;
            this.areaRatio = areaRatio;
            this.event = event;
        }
    }

    private float anchorX = -1f;
    private float anchorY = -1f;
    private long anchorTimeMs = 0L;

    private float dwellX = -1f;
    private float dwellY = -1f;
    private long dwellStartMs = 0L;

    private float baselineArea = 0f;
    private long lastActionTimeMs = 0L;

    public Result analyzeBitmap(Bitmap uprightMirroredBitmap, RectF normFaceBox, long nowMs) {
        if (uprightMirroredBitmap == null || uprightMirroredBitmap.isRecycled()) {
            return new Result(false, 0.5f, 0.5f, 0f, GestureEvent.NONE);
        }

        int w = uprightMirroredBitmap.getWidth();
        int h = uprightMirroredBitmap.getHeight();
        int step = Math.max(1, w / 80);

        // Expand face exclusion zone slightly so neck/chin aren't mistaken for a hand
        float fLeft = -1f, fTop = -1f, fRight = -1f, fBottom = -1f;
        if (normFaceBox != null) {
            fLeft = normFaceBox.left - 0.04f;
            fTop = normFaceBox.top - 0.04f;
            fRight = normFaceBox.right + 0.04f;
            fBottom = normFaceBox.bottom + 0.14f;
        }

        int sampleTotal = 0;
        int skinCount = 0;
        double sumX = 0;
        double sumY = 0;

        for (int y = 0; y < h; y += step) {
            float ny = (float) y / h;
            for (int x = 0; x < w; x += step) {
                float nx = (float) x / w;
                sampleTotal++;

                if (normFaceBox != null && nx >= fLeft && nx <= fRight && ny >= fTop && ny <= fBottom) {
                    continue;
                }

                int pixel = uprightMirroredBitmap.getPixel(x, y);
                int r = Color.red(pixel);
                int g = Color.green(pixel);
                int b = Color.blue(pixel);

                if (isSkinTone(r, g, b)) {
                    skinCount++;
                    sumX += nx;
                    sumY += ny;
                }
            }
        }

        float areaRatio = sampleTotal > 0 ? (float) skinCount / sampleTotal : 0f;
        if (skinCount < 14 || areaRatio < 0.025f || areaRatio > 0.42f) {
            anchorX = -1f;
            dwellX = -1f;
            baselineArea = 0f;
            return new Result(false, 0.5f, 0.5f, areaRatio, GestureEvent.NONE);
        }

        float cx = (float) (sumX / skinCount);
        float cy = (float) (sumY / skinCount);

        GestureEvent event = evaluateMotion(cx, cy, areaRatio, nowMs);
        return new Result(true, cx, cy, areaRatio, event);
    }

    public GestureEvent evaluateMotion(float cx, float cy, float areaRatio, long nowMs) {
        if (nowMs - lastActionTimeMs < 900L) {
            return GestureEvent.MOVE_POINTER;
        }

        // 1. Rapid directional hand swipe/wave
        if (anchorX < 0 || nowMs - anchorTimeMs > 520L) {
            anchorX = cx;
            anchorY = cy;
            anchorTimeMs = nowMs;
        } else {
            float dx = cx - anchorX;
            float dy = cy - anchorY;
            if (Math.abs(dx) > 0.23f && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                lastActionTimeMs = nowMs;
                anchorX = cx;
                anchorY = cy;
                return dx > 0 ? GestureEvent.SWIPE_RIGHT : GestureEvent.SWIPE_LEFT;
            }
            if (Math.abs(dy) > 0.22f && Math.abs(dy) > Math.abs(dx) * 1.4f) {
                lastActionTimeMs = nowMs;
                anchorX = cx;
                anchorY = cy;
                return dy > 0 ? GestureEvent.SCROLL_DOWN : GestureEvent.SCROLL_UP;
            }
        }

        // 2. Open-hand to closed-fist pinch contraction -> Click
        if (baselineArea <= 0f) {
            baselineArea = areaRatio;
        } else if (areaRatio > baselineArea) {
            baselineArea = baselineArea * 0.7f + areaRatio * 0.3f;
        } else if (baselineArea >= 0.06f && areaRatio < baselineArea * 0.56f) {
            baselineArea = areaRatio;
            lastActionTimeMs = nowMs;
            dwellX = -1f;
            return GestureEvent.CLICK;
        }

        // 3. Steady hand hover dwell (~1.15s) -> Click
        if (dwellX < 0 || Math.hypot(cx - dwellX, cy - dwellY) > 0.045) {
            dwellX = cx;
            dwellY = cy;
            dwellStartMs = nowMs;
        } else if (nowMs - dwellStartMs >= 1150L) {
            dwellStartMs = nowMs;
            lastActionTimeMs = nowMs;
            return GestureEvent.CLICK;
        }

        return GestureEvent.MOVE_POINTER;
    }

    public static boolean isSkinTone(int r, int g, int b) {
        double y = 0.299 * r + 0.587 * g + 0.114 * b;
        if (y < 48) return false;
        double cb = 128.0 - 0.168736 * r - 0.331264 * g + 0.5 * b;
        double cr = 128.0 + 0.5 * r - 0.418688 * g - 0.081312 * b;
        return cb >= 77.0 && cb <= 128.0 && cr >= 133.0 && cr <= 174.0;
    }
}
