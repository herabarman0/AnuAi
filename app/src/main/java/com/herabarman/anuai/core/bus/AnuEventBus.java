package com.herabarman.anuai.core.bus;

import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.CopyOnWriteArrayList;

public final class AnuEventBus {

    public interface Listener {
        void onUserSpoke(String text);
        void onAnuReplied(String text);
        void onStateChanged(String statusText, boolean active);
        void onSpeakingChanged(boolean speaking);
        void onAudioLevelChanged(float level);
        void onPartialSpeech(String partialText);
        default void onSettingsUpdated() {}
        default void onModelUpdated() {}
        default void onClearChatRequested() {}
        default void onStopSpeakingRequested() {}
        default void onPauseBackgroundListening(boolean pause) {}
    }

    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());

    private AnuEventBus() {}

    public static void register(Listener l) {
        listeners.addIfAbsent(l);
    }

    public static void unregister(Listener l) {
        listeners.remove(l);
    }

    public static void postUserSpoke(String text) {
        mainHandler.post(() -> {
            for (Listener l : listeners) l.onUserSpoke(text);
        });
    }

    public static void postAnuReplied(String text) {
        mainHandler.post(() -> {
            for (Listener l : listeners) l.onAnuReplied(text);
        });
    }

    public static void postState(String status, boolean active) {
        mainHandler.post(() -> {
            for (Listener l : listeners) l.onStateChanged(status, active);
        });
    }

    public static void postSpeaking(boolean speaking) {
        mainHandler.post(() -> {
            for (Listener l : listeners) l.onSpeakingChanged(speaking);
        });
    }

    public static void postAudioLevel(float level) {
        mainHandler.post(() -> {
            for (Listener l : listeners) l.onAudioLevelChanged(level);
        });
    }

    public static void postPartialSpeech(String partialText) {
        mainHandler.post(() -> {
            for (Listener l : listeners) l.onPartialSpeech(partialText);
        });
    }

    public static void postSettingsUpdated() {
        mainHandler.post(() -> {
            for (Listener l : listeners) l.onSettingsUpdated();
        });
    }

    public static void postModelUpdated() {
        mainHandler.post(() -> {
            for (Listener l : listeners) l.onModelUpdated();
        });
    }

    public static void postClearChatRequested() {
        mainHandler.post(() -> {
            for (Listener l : listeners) l.onClearChatRequested();
        });
    }

    public static void postStopSpeakingRequested() {
        mainHandler.post(() -> {
            for (Listener l : listeners) l.onStopSpeakingRequested();
        });
    }

    public static void postPauseBackgroundListening(boolean pause) {
        mainHandler.post(() -> {
            for (Listener l : listeners) l.onPauseBackgroundListening(pause);
        });
    }
}
