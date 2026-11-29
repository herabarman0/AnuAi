package com.herabarman.anuai.service;

import android.annotation.SuppressLint;
import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.IBinder;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import com.example.R;
import com.herabarman.anuai.ui.MainActivity;

public class FloatingOrbService extends Service {

    public static volatile boolean isRunning = false;

    private WindowManager windowManager;
    private View orbView;

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public void onCreate() {
        super.onCreate();
        isRunning = true;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        orbView = LayoutInflater.from(this).inflate(R.layout.overlay_floating_orb, null);

        final WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 40;
        params.y = 320;

        orbView.setOnTouchListener(new View.OnTouchListener() {
            private int initialX, initialY;
            private float initialTouchX, initialTouchY;
            private long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downTime = System.currentTimeMillis();
                        initialX = params.x;
                        initialY = params.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        params.x = initialX + (int) (event.getRawX() - initialTouchX);
                        params.y = initialY + (int) (event.getRawY() - initialTouchY);
                        if (windowManager != null && orbView.isAttachedToWindow()) {
                            windowManager.updateViewLayout(orbView, params);
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (System.currentTimeMillis() - downTime < 220) {
                            if (AnuAssistantService.isRunning) {
                                Intent trigger = new Intent(FloatingOrbService.this, AnuAssistantService.class);
                                trigger.setAction(AnuAssistantService.ACTION_TRIGGER_LISTEN);
                                startService(trigger);
                            } else {
                                Intent i = new Intent(FloatingOrbService.this, MainActivity.class);
                                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                                i.putExtra(AnuAssistantService.EXTRA_AUTO_LISTEN, true);
                                startActivity(i);
                            }
                        }
                        return true;
                }
                return false;
            }
        });

        if (windowManager != null) {
            windowManager.addView(orbView, params);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        if (orbView != null && windowManager != null) {
            try {
                windowManager.removeView(orbView);
            } catch (Exception ignored) {}
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
