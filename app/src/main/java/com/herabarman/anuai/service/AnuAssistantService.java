package com.herabarman.anuai.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import androidx.core.app.NotificationCompat;
import com.herabarman.anuai.ai.brain.AnuBrain;
import com.herabarman.anuai.core.bus.AnuEventBus;
import com.herabarman.anuai.core.config.AnuSettingsPrefs;
import com.herabarman.anuai.core.config.AppConstants;
import com.herabarman.anuai.ui.MainActivity;
import com.herabarman.anuai.voice.stt.OfflineSpeechEngine;
import com.herabarman.anuai.voice.tts.FemaleVoiceManager;
import com.herabarman.anuai.voice.wakeword.WakeWordMatcher;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AnuAssistantService extends Service implements AnuEventBus.Listener {

    public static final String ACTION_TRIGGER_LISTEN = "com.herabarman.anuai.ACTION_TRIGGER_LISTEN";
    public static final String EXTRA_AUTO_LISTEN = "com.herabarman.anuai.EXTRA_AUTO_LISTEN";
    public static volatile boolean isRunning = false;

    private OfflineSpeechEngine speechEngine;
    private FemaleVoiceManager voiceManager;
    private AnuBrain anuBrain;
    private final ExecutorService aiExecutor = Executors.newCachedThreadPool();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean awaitFollowUpCommand = false;
    private long activeConversationUntilMs = 0L;
    private static final long CONVERSATION_WINDOW_MS = 30000L;
    private boolean foregroundMicLock = false;

    private final Runnable resumeListeningRunnable = () -> {
        if (isRunning && !foregroundMicLock && !FemaleVoiceManager.isAnySpeaking()
                && speechEngine != null && speechEngine.isAvailable()) {
            speechEngine.startOnce(true);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        isRunning = true;
        createNotificationChannel();
        startForegroundCompat();

        AnuEventBus.register(this);
        voiceManager = new FemaleVoiceManager(this);
        anuBrain = new AnuBrain(this);

        speechEngine = new OfflineSpeechEngine(this, new OfflineSpeechEngine.Callback() {
            @Override
            public void onListeningStarted() {
                boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(AnuAssistantService.this));
                AnuEventBus.postState(en ? "Listening..." : "অণু শুনছে...", true);
            }

            @Override
            public void onPartialResult(String partialText) {
                AnuEventBus.postPartialSpeech(partialText);
            }

            @Override
            public void onAudioLevel(float normalizedLevel) {
                AnuEventBus.postAudioLevel(normalizedLevel);
            }

            @Override
            public void onFinalResult(String text) {
                handleSpokenText(text);
            }

            @Override
            public void onError(int errorCode, boolean isFatal) {
                if (isFatal) {
                    AnuEventBus.postState("ভয়েস ট্যাপ করুন অথবা টাইপ করুন", false);
                    if (awaitFollowUpCommand && !foregroundMicLock) {
                        awaitFollowUpCommand = false;
                        openMainAutoListenFallback();
                    }
                } else if (awaitFollowUpCommand && !foregroundMicLock && speechEngine != null && speechEngine.wasQuickAbort()) {
                    awaitFollowUpCommand = false;
                    openMainAutoListenFallback();
                }
            }
        });

        if (speechEngine.isAvailable()) {
            boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
            AnuEventBus.postState(en ? "Listening..." : "অণু শুনছে...", true);
            speechEngine.startOnce(true);
        } else {
            AnuEventBus.postState("টাইপ করে কথা বলুন", false);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_TRIGGER_LISTEN.equals(intent.getAction())) {
            if (voiceManager != null && voiceManager.isSpeaking()) {
                voiceManager.stop();
            }
            if (speechEngine == null || !speechEngine.isAvailable()) {
                openMainAutoListenFallback();
                return START_STICKY;
            }
            awaitFollowUpCommand = true;
            activeConversationUntilMs = System.currentTimeMillis() + CONVERSATION_WINDOW_MS;
            mainHandler.removeCallbacks(resumeListeningRunnable);
            mainHandler.postDelayed(() -> {
                if (speechEngine != null && speechEngine.isAvailable() && !foregroundMicLock) {
                    speechEngine.startOnce(true);
                } else if (!foregroundMicLock) {
                    awaitFollowUpCommand = false;
                    openMainAutoListenFallback();
                }
            }, 120L);
        }
        return START_STICKY;
    }

    private void openMainAutoListenFallback() {
        try {
            Intent openIntent = new Intent(this, MainActivity.class);
            openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            openIntent.putExtra(EXTRA_AUTO_LISTEN, true);
            startActivity(openIntent);
        } catch (Exception ignored) {}
    }

    private void startForegroundCompat() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(this, AppConstants.CHANNEL_ID)
                .setContentTitle("অণু সক্রিয় আছে")
                .setContentText("কথা বলার জন্য ডাকুন...")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(AppConstants.NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(AppConstants.NOTIFICATION_ID, notification);
        }
    }

    private void handleSpokenText(String text) {
        if (text == null || text.trim().isEmpty()) return;

        if (AnuBrain.isStopSpeechCommand(text) && (FemaleVoiceManager.isAnySpeaking() || (voiceManager != null && voiceManager.isSpeaking()))) {
            awaitFollowUpCommand = false;
            AnuEventBus.postStopSpeakingRequested();
            if (voiceManager != null) voiceManager.stop();
            return;
        }

        WakeWordMatcher.MatchResult match = WakeWordMatcher.check(text);
        boolean inFollowUpWindow = System.currentTimeMillis() <= activeConversationUntilMs;

        if (match.woken) {
            activeConversationUntilMs = System.currentTimeMillis() + CONVERSATION_WINDOW_MS;
            AnuEventBus.postUserSpoke(text);
            if (match.remainingCommand.isEmpty()) {
                awaitFollowUpCommand = true;
                boolean en = AnuSettingsPrefs.shouldReplyInEnglish(this, text);
                String reply = en ? "Yes Boss, I'm listening!" : "হ্যাঁ বস, বলো—শুনছি!";
                AnuEventBus.postAnuReplied(reply);
                voiceManager.speak(reply);
            } else {
                awaitFollowUpCommand = false;
                executeWithAi(match.remainingCommand);
            }
        } else if (awaitFollowUpCommand || inFollowUpWindow || AnuBrain.isDirectDeviceControlCommand(text)) {
            awaitFollowUpCommand = false;
            activeConversationUntilMs = System.currentTimeMillis() + CONVERSATION_WINDOW_MS;
            AnuEventBus.postUserSpoke(text);
            executeWithAi(text);
        }
    }

    private void executeWithAi(String command) {
        boolean stopOnly = AnuBrain.isStopSpeechCommand(command);
        aiExecutor.execute(() -> {
            String reply = anuBrain.processInput(command);
            AnuEventBus.postAnuReplied(reply);
            if (!stopOnly) {
                mainHandler.post(() -> {
                    if (voiceManager != null) voiceManager.speak(reply);
                });
            }
        });
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                AppConstants.CHANNEL_ID,
                "Anu Voice Service",
                NotificationManager.IMPORTANCE_LOW
        );
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(channel);
    }

    @Override
    public void onSettingsUpdated() {
        if (voiceManager != null) voiceManager.refreshCachedVoices();
        if (speechEngine != null) speechEngine.rebuildRecognizerIntent();
    }

    @Override
    public void onModelUpdated() {
        if (anuBrain != null) {
            aiExecutor.execute(() -> anuBrain.getLlm().init(this));
        }
    }

    @Override
    public void onStopSpeakingRequested() {
        awaitFollowUpCommand = false;
        if (voiceManager != null) {
            voiceManager.stop();
        }
    }

    @Override
    public void onPauseBackgroundListening(boolean pause) {
        foregroundMicLock = pause;
        mainHandler.removeCallbacks(resumeListeningRunnable);
        if (pause) {
            if (speechEngine != null) speechEngine.pause();
        } else {
            mainHandler.postDelayed(resumeListeningRunnable, 200L);
        }
    }

    @Override public void onUserSpoke(String text) {}
    @Override public void onAnuReplied(String text) {}
    @Override public void onStateChanged(String statusText, boolean active) {}

    @Override
    public void onSpeakingChanged(boolean speaking) {
        mainHandler.removeCallbacks(resumeListeningRunnable);
        if (speaking) {
            if (speechEngine != null) speechEngine.pause();
        } else if (isRunning && !foregroundMicLock) {
            mainHandler.postDelayed(resumeListeningRunnable, 250L);
        }
    }

    @Override public void onAudioLevelChanged(float level) {}
    @Override public void onPartialSpeech(String partialText) {}

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        mainHandler.removeCallbacksAndMessages(null);
        AnuEventBus.unregister(this);
        AnuEventBus.postState("কথা বলতে ট্যাপ করুন", false);
        if (speechEngine != null) speechEngine.destroy();
        if (voiceManager != null) voiceManager.shutdown();
        aiExecutor.shutdown();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
