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
    public static volatile boolean isRunning = false;

    private OfflineSpeechEngine speechEngine;
    private FemaleVoiceManager voiceManager;
    private AnuBrain anuBrain;
    private final ExecutorService aiExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean awaitFollowUpCommand = false;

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
                    AnuEventBus.postState("ভয়েস সার্ভিস অনুপলব্ধ", false);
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
            awaitFollowUpCommand = true;
            boolean en = AnuSettingsPrefs.LANG_EN.equals(AnuSettingsPrefs.getLanguageMode(this));
            if (voiceManager != null) {
                voiceManager.speak(en ? "Yes Boss, I'm all ears!" : "হ্যাঁ বস, হুকুম করো—আমি শুনছি!");
            }
            if (speechEngine != null && speechEngine.isAvailable()) {
                speechEngine.startOnce(true);
            }
        }
        return START_STICKY;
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
        WakeWordMatcher.MatchResult match = WakeWordMatcher.check(text);

        if (match.woken) {
            AnuEventBus.postUserSpoke(text);
            if (match.remainingCommand.isEmpty()) {
                awaitFollowUpCommand = true;
                boolean en = AnuSettingsPrefs.shouldReplyInEnglish(this, text);
                String reply = en ? "Yes Boss, I'm listening!" : "হ্যাঁ বস, বলো—তোমার জন্যই অপেক্ষা করছিলাম!";
                AnuEventBus.postAnuReplied(reply);
                voiceManager.speak(reply);
            } else {
                awaitFollowUpCommand = false;
                executeWithAi(match.remainingCommand);
            }
        } else if (awaitFollowUpCommand) {
            awaitFollowUpCommand = false;
            AnuEventBus.postUserSpoke(text);
            executeWithAi(text);
        }
    }

    private void executeWithAi(String command) {
        aiExecutor.execute(() -> {
            String reply = anuBrain.processInput(command);
            AnuEventBus.postAnuReplied(reply);
            mainHandler.post(() -> voiceManager.speak(reply));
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

    @Override public void onUserSpoke(String text) {}
    @Override public void onAnuReplied(String text) {}
    @Override public void onStateChanged(String statusText, boolean active) {}
    @Override public void onSpeakingChanged(boolean speaking) {}
    @Override public void onAudioLevelChanged(float level) {}
    @Override public void onPartialSpeech(String partialText) {}

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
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
