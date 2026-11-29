package com.herabarman.anuai.voice.stt;

import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import com.herabarman.anuai.core.config.AnuSettingsPrefs;
import java.util.ArrayList;

public class OfflineSpeechEngine {

    private static final long READY_TIMEOUT_MS = 1500L;
    private static final long CONTINUOUS_STALE_TIMEOUT_MS = 11000L;
    private static final long QUICK_ABORT_WINDOW_MS = 700L;

    public interface Callback {
        void onListeningStarted();
        void onPartialResult(String partialText);
        void onAudioLevel(float normalizedLevel);
        void onFinalResult(String text);
        void onError(int errorCode, boolean isFatal);
    }

    private final Context context;
    private final Callback callback;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;
    private SpeechRecognizer speechRecognizer;
    private Intent recognizerIntent;
    private boolean continuousMode = false;
    private boolean isDestroyed = false;
    private boolean isListening = false;
    private boolean readyReceived = false;
    private boolean quickAbort = false;
    private long listenStartMs = 0L;
    private int consecutiveEngineErrors = 0;

    private final Runnable readyWatchdog = this::onReadyTimeout;
    private final Runnable continuousStaleWatchdog = this::onContinuousStaleTimeout;

    public OfflineSpeechEngine(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
        this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
        initRecognizer();
    }

    private void onReadyTimeout() {
        if (!isDestroyed && !readyReceived) {
            quickAbort = true;
            isListening = false;
            abandonAudioFocus();
            recreateRecognizer();
            if (callback != null) {
                callback.onAudioLevel(0f);
                callback.onError(SpeechRecognizer.ERROR_CLIENT, false);
            }
        }
    }

    private void onContinuousStaleTimeout() {
        if (!isDestroyed && continuousMode) {
            recreateRecognizer();
            mainHandler.postDelayed(() -> {
                if (!isDestroyed && continuousMode) {
                    startOnce(true);
                }
            }, 150L);
        }
    }

    private void initRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            return;
        }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context);
        rebuildRecognizerIntent();

        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
                readyReceived = true;
                mainHandler.removeCallbacks(readyWatchdog);
                isListening = true;
                consecutiveEngineErrors = 0;
                if (callback != null) callback.onListeningStarted();
            }

            @Override
            public void onBeginningOfSpeech() {}

            @Override
            public void onRmsChanged(float rmsdB) {
                if (callback != null) {
                    float normalized = Math.max(0f, Math.min(1f, (rmsdB + 2f) / 12f));
                    callback.onAudioLevel(normalized);
                }
            }

            @Override public void onBufferReceived(byte[] buffer) {}

            @Override
            public void onEndOfSpeech() {
                isListening = false;
            }

            @Override
            public void onPartialResults(Bundle partialResults) {
                if (callback == null || partialResults == null) return;
                ArrayList<String> partial = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (partial != null && !partial.isEmpty()) {
                    callback.onPartialResult(partial.get(0));
                }
            }

            @Override public void onEvent(int eventType, Bundle params) {}

            @Override
            public void onError(int error) {
                mainHandler.removeCallbacks(readyWatchdog);
                mainHandler.removeCallbacks(continuousStaleWatchdog);
                isListening = false;
                abandonAudioFocus();

                long elapsed = System.currentTimeMillis() - listenStartMs;
                boolean permissionMissing = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS;
                boolean noSpeech = isNoSpeechOrTimeout(error);
                quickAbort = (!readyReceived || noSpeech) && elapsed < QUICK_ABORT_WINDOW_MS;

                if (!noSpeech) {
                    consecutiveEngineErrors++;
                } else {
                    consecutiveEngineErrors = 0;
                }

                boolean tooManyErrors = consecutiveEngineErrors >= 4;
                boolean fatal = permissionMissing || (continuousMode && tooManyErrors);

                if (callback != null) {
                    callback.onAudioLevel(0f);
                    callback.onError(error, fatal);
                }

                if (continuousMode && !fatal && !isDestroyed) {
                    if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                        recreateRecognizer();
                    }
                    long delay = noSpeech ? 150L : 550L;
                    mainHandler.postDelayed(() -> {
                        if (continuousMode && !isDestroyed) {
                            startOnce(true);
                        }
                    }, delay);
                }
            }

            @Override
            public void onResults(Bundle results) {
                mainHandler.removeCallbacks(readyWatchdog);
                mainHandler.removeCallbacks(continuousStaleWatchdog);
                isListening = false;
                quickAbort = false;
                consecutiveEngineErrors = 0;
                abandonAudioFocus();

                ArrayList<String> matches = (results != null)
                        ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        : null;
                if (callback != null) {
                    callback.onAudioLevel(0f);
                    if (matches != null && !matches.isEmpty()) {
                        callback.onFinalResult(matches.get(0));
                    }
                }
                if (continuousMode && !isDestroyed) {
                    mainHandler.postDelayed(() -> {
                        if (continuousMode && !isDestroyed) {
                            startOnce(true);
                        }
                    }, 180L);
                }
            }
        });
    }

    private void recreateRecognizer() {
        try {
            if (speechRecognizer != null) {
                speechRecognizer.destroy();
            }
        } catch (Exception ignored) {}
        speechRecognizer = null;
        isListening = false;
        readyReceived = false;
        initRecognizer();
    }

    private void requestAudioFocus() {
        if (audioManager == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (audioFocusRequest == null) {
                    audioFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                            .setAudioAttributes(new AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .build())
                            .setOnAudioFocusChangeListener(focusChange -> {})
                            .build();
                }
                audioManager.requestAudioFocus(audioFocusRequest);
            } else {
                audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE);
            }
        } catch (Exception ignored) {}
    }

    private void abandonAudioFocus() {
        if (audioManager == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (audioFocusRequest != null) {
                    audioManager.abandonAudioFocusRequest(audioFocusRequest);
                }
            } else {
                audioManager.abandonAudioFocus(null);
            }
        } catch (Exception ignored) {}
    }

    public static boolean isNoSpeechOrTimeout(int errorCode) {
        return errorCode == SpeechRecognizer.ERROR_NO_MATCH
                || errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
    }

    public boolean wasQuickAbort() {
        return quickAbort;
    }

    public void rebuildRecognizerIntent() {
        recognizerIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.getPackageName());
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 400L);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 750L);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 600L);

        String langMode = AnuSettingsPrefs.getLanguageMode(context);
        if (AnuSettingsPrefs.LANG_EN.equals(langMode)) {
            recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US");
            recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-US");
        } else {
            // bn-BD reliably recognizes Bengali speech as well as common English/Banglish commands
            recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD");
            recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD");
        }
    }

    public boolean isAvailable() {
        return SpeechRecognizer.isRecognitionAvailable(context);
    }

    public boolean isListening() {
        return isListening;
    }

    public void startOnce(boolean keepContinuous) {
        if (isDestroyed) return;
        this.continuousMode = keepContinuous;
        this.quickAbort = false;
        mainHandler.removeCallbacksAndMessages(null);
        rebuildRecognizerIntent();

        mainHandler.post(() -> {
            if (isDestroyed) return;
            if (speechRecognizer == null) {
                initRecognizer();
            }
            if (speechRecognizer == null) {
                if (callback != null) callback.onError(-1, true);
                return;
            }
            if (isListening) {
                try {
                    speechRecognizer.cancel();
                } catch (Exception ignored) {}
                isListening = false;
                mainHandler.postDelayed(this::safeStartListening, 110L);
            } else {
                safeStartListening();
            }
        });
    }

    private void safeStartListening() {
        if (isDestroyed || speechRecognizer == null) return;
        try {
            readyReceived = false;
            quickAbort = false;
            listenStartMs = System.currentTimeMillis();
            if (!continuousMode) {
                requestAudioFocus();
            }
            speechRecognizer.startListening(recognizerIntent);
            if (!continuousMode) {
                mainHandler.postDelayed(readyWatchdog, READY_TIMEOUT_MS);
            } else {
                mainHandler.postDelayed(continuousStaleWatchdog, CONTINUOUS_STALE_TIMEOUT_MS);
            }
        } catch (Exception e) {
            mainHandler.removeCallbacks(readyWatchdog);
            mainHandler.removeCallbacks(continuousStaleWatchdog);
            isListening = false;
            abandonAudioFocus();
            if (callback != null) callback.onError(SpeechRecognizer.ERROR_CLIENT, false);
        }
    }

    public void pause() {
        mainHandler.removeCallbacksAndMessages(null);
        mainHandler.post(() -> {
            isListening = false;
            readyReceived = false;
            abandonAudioFocus();
            try {
                if (speechRecognizer != null) speechRecognizer.cancel();
            } catch (Exception ignored) {}
        });
    }

    public void stop() {
        continuousMode = false;
        mainHandler.removeCallbacksAndMessages(null);
        mainHandler.post(() -> {
            isListening = false;
            readyReceived = false;
            abandonAudioFocus();
            try {
                if (speechRecognizer != null) speechRecognizer.stopListening();
            } catch (Exception ignored) {}
        });
    }

    public void destroy() {
        isDestroyed = true;
        continuousMode = false;
        isListening = false;
        readyReceived = false;
        mainHandler.removeCallbacksAndMessages(null);
        abandonAudioFocus();
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
            } catch (Exception ignored) {}
            speechRecognizer = null;
        }
    }
}
