package com.herabarman.anuai.vision;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Size;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleService;
import com.example.R;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.herabarman.anuai.automation.accessibility.AnuAccessibilityService;
import com.herabarman.anuai.core.config.AnuSettingsPrefs;
import com.herabarman.anuai.core.config.AppConstants;
import com.herabarman.anuai.ui.MainActivity;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class AnuVisionCursorService extends LifecycleService {

    public static volatile boolean isRunning = false;
    private static final int VISION_NOTIF_ID = 1002;

    private WindowManager windowManager;
    private View cursorView;
    private View cursorGlow;
    private TextView tvCursorHint;
    private WindowManager.LayoutParams cursorParams;

    private int screenW = 1080;
    private int screenH = 2400;
    private float smoothX = 540f;
    private float smoothY = 1200f;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService cameraExecutor = Executors.newSingleThreadExecutor();
    private final HandGestureAnalyzer handAnalyzer = new HandGestureAnalyzer();
    private final AtomicBoolean mlKitBusy = new AtomicBoolean(false);

    private FaceDetector faceDetector;
    private ProcessCameraProvider cameraProvider;
    private volatile RectF lastNormFaceBox = null;
    private volatile long lastHandDetectedMs = 0L;

    // Eye gesture state
    private long leftWinkStartMs = 0L;
    private long rightWinkStartMs = 0L;
    private boolean bothEyesWereClosed = false;
    private long lastBlinkTimeMs = 0L;
    private long lastEyeActionMs = 0L;
    private long lastScrollEdgeMs = 0L;

    @Override
    public void onCreate() {
        super.onCreate();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                || !Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }

        isRunning = true;
        createNotificationChannel();
        startVisionForeground();

        DisplayMetrics dm = getResources().getDisplayMetrics();
        screenW = Math.max(480, dm.widthPixels);
        screenH = Math.max(800, dm.heightPixels);
        smoothX = screenW * 0.5f;
        smoothY = screenH * 0.5f;

        setupCursorOverlay();
        setupFaceDetector();
        startCameraAnalysis();
    }

    private void startVisionForeground() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 1, openIntent, PendingIntent.FLAG_IMMUTABLE);

        Notification notif = new NotificationCompat.Builder(this, AppConstants.CHANNEL_ID)
                .setContentTitle("অণু ভিশন মাউস চালু")
                .setContentText("চোখ ও হাতের ইশারায় কার্সর নিয়ন্ত্রণ চলছে")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(VISION_NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
        } else {
            startForeground(VISION_NOTIF_ID, notif);
        }
    }

    private void setupCursorOverlay() {
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        cursorView = LayoutInflater.from(this).inflate(R.layout.overlay_mouse_cursor, null);
        cursorGlow = cursorView.findViewById(R.id.cursorGlow);
        tvCursorHint = cursorView.findViewById(R.id.tvCursorHint);

        cursorParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        cursorParams.gravity = Gravity.TOP | Gravity.START;
        cursorParams.x = (int) smoothX;
        cursorParams.y = (int) smoothY;

        if (windowManager != null) {
            windowManager.addView(cursorView, cursorParams);
        }
    }

    private void setupFaceDetector() {
        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setMinFaceSize(0.18f)
                .build();
        faceDetector = FaceDetection.getClient(options);
    }

    private void startCameraAnalysis() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setTargetResolution(new Size(320, 240))
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();

                analysis.setAnalyzer(cameraExecutor, this::processCameraFrame);

                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(
                        this,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        analysis
                );
            } catch (Exception e) {
                updateCursorHint("ক্যামেরা চালু হয়নি");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void processCameraFrame(@NonNull ImageProxy imageProxy) {
        try {
            Bitmap upright = toUprightMirroredBitmap(imageProxy);
            if (upright == null) return;

            long now = System.currentTimeMillis();
            boolean eyeEnabled = AnuSettingsPrefs.isEyeGestureEnabled(this);
            boolean handEnabled = AnuSettingsPrefs.isHandGestureEnabled(this);

            if (handEnabled) {
                HandGestureAnalyzer.Result handRes = handAnalyzer.analyzeBitmap(upright, lastNormFaceBox, now);
                if (handRes.handDetected) {
                    lastHandDetectedMs = now;
                    float targetX = Math.max(20f, Math.min(screenW - 20f, handRes.normX * screenW));
                    float targetY = Math.max(40f, Math.min(screenH - 40f, handRes.normY * screenH));
                    moveCursorSmooth(targetX, targetY, 0.30f);
                    handleHandEvent(handRes.event);
                }
            }

            if (eyeEnabled && mlKitBusy.compareAndSet(false, true)) {
                InputImage inputImage = InputImage.fromBitmap(upright, 0);
                final int bw = upright.getWidth();
                final int bh = upright.getHeight();
                faceDetector.process(inputImage)
                        .addOnSuccessListener(faces -> {
                            if (faces != null && !faces.isEmpty()) {
                                Face face = faces.get(0);
                                Rect box = face.getBoundingBox();
                                lastNormFaceBox = new RectF(
                                        (float) box.left / bw,
                                        (float) box.top / bh,
                                        (float) box.right / bw,
                                        (float) box.bottom / bh
                                );
                                processFaceAndEyeGestures(face);
                            } else {
                                lastNormFaceBox = null;
                            }
                        })
                        .addOnCompleteListener(task -> {
                            upright.recycle();
                            mlKitBusy.set(false);
                        });
            } else {
                upright.recycle();
            }
        } catch (Throwable ignored) {
        } finally {
            imageProxy.close();
        }
    }

    private void processFaceAndEyeGestures(Face face) {
        long now = System.currentTimeMillis();

        // Only drive cursor by head/eye gaze if a hand isn't currently steering it
        if (now - lastHandDetectedMs > 750L) {
            // Note: on mirrored upright bitmap, turning head right gives negative or positive yaw depending on MLKit convention;
            // map smoothly around center +-22 deg horizontally, +-16 deg vertically.
            float yaw = face.getHeadEulerAngleY();
            float pitch = face.getHeadEulerAngleX();

            float normX = 0.5f - (yaw / 36f);
            float normY = 0.5f - (pitch / 28f);
            normX = Math.max(0.03f, Math.min(0.97f, normX));
            normY = Math.max(0.05f, Math.min(0.95f, normY));

            moveCursorSmooth(normX * screenW, normY * screenH, 0.22f);

            // Gaze at very top or bottom edge auto-scrolls smoothly
            if (now - lastScrollEdgeMs > 1600L) {
                AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
                if (acc != null) {
                    if (normY > 0.90f) {
                        lastScrollEdgeMs = now;
                        acc.scrollScreen(true);
                        updateCursorHint("👁️ নিচে স্ক্রল");
                    } else if (normY < 0.10f) {
                        lastScrollEdgeMs = now;
                        acc.scrollScreen(false);
                        updateCursorHint("👁️ উপরে স্ক্রল");
                    }
                }
            }
        }

        Float leftProb = face.getLeftEyeOpenProbability();
        Float rightProb = face.getRightEyeOpenProbability();
        if (leftProb == null || rightProb == null) return;

        if (now - lastEyeActionMs < 950L) return;

        boolean leftClosed = leftProb < 0.26f;
        boolean rightClosed = rightProb < 0.26f;
        boolean leftOpen = leftProb > 0.62f;
        boolean rightOpen = rightProb > 0.62f;

        // 1. Left-eye wink -> Click at cursor
        if (leftClosed && rightOpen) {
            if (leftWinkStartMs == 0L) {
                leftWinkStartMs = now;
            } else if (now - leftWinkStartMs >= 180L) {
                leftWinkStartMs = 0L;
                lastEyeActionMs = now;
                performCursorClick("😉 ক্লিক!");
                return;
            }
        } else {
            leftWinkStartMs = 0L;
        }

        // 2. Right-eye wink -> Go Back
        if (rightClosed && leftOpen) {
            if (rightWinkStartMs == 0L) {
                rightWinkStartMs = now;
            } else if (now - rightWinkStartMs >= 210L) {
                rightWinkStartMs = 0L;
                lastEyeActionMs = now;
                mainHandler.post(() -> {
                    AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
                    if (acc != null) acc.performBack();
                    pulseCursor("😉 ব্যাক");
                });
                return;
            }
        } else {
            rightWinkStartMs = 0L;
        }

        // 3. Double blink (both eyes blink twice within 950ms) -> Click at cursor
        if (leftClosed && rightClosed) {
            bothEyesWereClosed = true;
        } else if (bothEyesWereClosed && leftOpen && rightOpen) {
            bothEyesWereClosed = false;
            if (now - lastBlinkTimeMs < 950L) {
                lastBlinkTimeMs = 0L;
                lastEyeActionMs = now;
                performCursorClick("👁️ ডাবল পলক ক্লিক!");
            } else {
                lastBlinkTimeMs = now;
            }
        }
    }

    private void handleHandEvent(HandGestureAnalyzer.GestureEvent event) {
        if (event == HandGestureAnalyzer.GestureEvent.NONE) return;
        if (event == HandGestureAnalyzer.GestureEvent.MOVE_POINTER) {
            updateCursorHint("✋ হাত মাউস");
            return;
        }
        mainHandler.post(() -> {
            AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
            if (acc == null) {
                updateCursorHint("Accessibility চালু করুন");
                return;
            }
            switch (event) {
                case CLICK:
                    acc.tapAt(smoothX, smoothY);
                    pulseCursor("✋ ক্লিক!");
                    break;
                case SCROLL_DOWN:
                    acc.scrollScreen(true);
                    pulseCursor("👋 নিচে স্ক্রল");
                    break;
                case SCROLL_UP:
                    acc.scrollScreen(false);
                    pulseCursor("👋 উপরে স্ক্রল");
                    break;
                case SWIPE_LEFT:
                    acc.dispatchSwipe(AnuAccessibilityService.SwipeDir.LEFT);
                    pulseCursor("👋 বামে সোয়াইপ");
                    break;
                case SWIPE_RIGHT:
                    acc.dispatchSwipe(AnuAccessibilityService.SwipeDir.RIGHT);
                    pulseCursor("👋 ডানে সোয়াইপ");
                    break;
                default:
                    break;
            }
        });
    }

    private void performCursorClick(String label) {
        mainHandler.post(() -> {
            AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
            if (acc != null) {
                acc.tapAt(smoothX, smoothY);
                pulseCursor(label);
            } else {
                updateCursorHint("Accessibility চালু করুন");
            }
        });
    }

    private void moveCursorSmooth(float targetX, float targetY, float alpha) {
        smoothX = smoothX + (targetX - smoothX) * alpha;
        smoothY = smoothY + (targetY - smoothY) * alpha;
        mainHandler.post(() -> {
            if (cursorView != null && windowManager != null && cursorView.isAttachedToWindow()) {
                cursorParams.x = Math.round(smoothX);
                cursorParams.y = Math.round(smoothY);
                windowManager.updateViewLayout(cursorView, cursorParams);
            }
        });
    }

    private void updateCursorHint(String text) {
        mainHandler.post(() -> {
            if (tvCursorHint != null) {
                tvCursorHint.setText(text);
            }
        });
    }

    private void pulseCursor(String label) {
        if (tvCursorHint != null) {
            tvCursorHint.setText(label);
        }
        if (cursorGlow != null) {
            cursorGlow.animate().scaleX(1.6f).scaleY(1.6f).setDuration(140)
                    .withEndAction(() -> cursorGlow.animate().scaleX(1f).scaleY(1f).setDuration(160).start())
                    .start();
        }
    }

    private Bitmap toUprightMirroredBitmap(ImageProxy imageProxy) {
        ImageProxy.PlaneProxy[] planes = imageProxy.getPlanes();
        if (planes.length == 0) return null;
        ByteBuffer buffer = planes[0].getBuffer();
        buffer.rewind();

        int w = imageProxy.getWidth();
        int h = imageProxy.getHeight();
        Bitmap raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        raw.copyPixelsFromBuffer(buffer);

        int rot = imageProxy.getImageInfo().getRotationDegrees();
        Matrix m = new Matrix();
        m.postRotate(rot);
        m.postScale(-1f, 1f); // Mirror front camera naturally

        Bitmap upright = Bitmap.createBitmap(raw, 0, 0, w, h, m, false);
        if (upright != raw) {
            raw.recycle();
        }
        return upright;
    }

    private void createNotificationChannel() {
        NotificationChannel ch = new NotificationChannel(
                AppConstants.CHANNEL_ID,
                "Anu Voice & Vision Service",
                NotificationManager.IMPORTANCE_LOW
        );
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(ch);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        mainHandler.removeCallbacksAndMessages(null);
        if (cameraProvider != null) {
            try {
                cameraProvider.unbindAll();
            } catch (Exception ignored) {}
        }
        if (faceDetector != null) {
            try {
                faceDetector.close();
            } catch (Exception ignored) {}
        }
        cameraExecutor.shutdownNow();
        if (cursorView != null && windowManager != null) {
            try {
                windowManager.removeView(cursorView);
            } catch (Exception ignored) {}
        }
    }
}
