package com.herabarman.anuai.voice.stt;

import android.content.Context;
import android.content.Intent;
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
    private SpeechRecognizer speechRecognizer;
    private Intent recognizerIntent;
    private boolean continuousMode = false;
    private boolean isDestroyed = false;

    public OfflineSpeechEngine(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
        initRecognizer();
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
            @Override public void onEndOfSpeech() {}

            @Override
            public void onPartialResults(Bundle partialResults) {
                if (callback == null) return;
                ArrayList<String> partial = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (partial != null && !partial.isEmpty()) {
                    callback.onPartialResult(partial.get(0));
                }
            }

            @Override public void onEvent(int eventType, Bundle params) {}

            @Override
            public void onError(int error) {
                boolean fatal = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS;
                if (callback != null) {
                    callback.onAudioLevel(0f);
                    callback.onError(error, fatal);
                }
                if (continuousMode && !fatal && !isDestroyed) {
                    long delay = (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) ? 1200 : 750;
                    mainHandler.postDelayed(() -> startOnce(true), delay);
                }
            }

            @Override
            public void onResults(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (callback != null) {
                    callback.onAudioLevel(0f);
                    if (matches != null && !matches.isEmpty()) {
                        callback.onFinalResult(matches.get(0));
                    }
                }
                if (continuousMode && !isDestroyed) {
                    mainHandler.postDelayed(() -> startOnce(true), 550);
                }
            }
        });
    }

    public void rebuildRecognizerIntent() {
        recognizerIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);

        String langMode = AnuSettingsPrefs.getLanguageMode(context);
        if (AnuSettingsPrefs.LANG_EN.equals(langMode)) {
            recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US");
            recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-US");
        } else if (AnuSettingsPrefs.LANG_BN.equals(langMode)) {
            recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD");
            recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD");
        } else {
            // Bilingual mode: primary Bengali + English secondary support
            recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD");
            recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD");
            recognizerIntent.putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", new String[]{"en-US"});
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ArrayList<String> supported = new ArrayList<>();
                supported.add("bn-BD");
                supported.add("en-US");
                recognizerIntent.putStringArrayListExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, supported);
            }
        }
    }

    public boolean isAvailable() {
        return SpeechRecognizer.isRecognitionAvailable(context);
    }

    public void startOnce(boolean keepContinuous) {
        if (isDestroyed) return;
        this.continuousMode = keepContinuous;
        rebuildRecognizerIntent();
        if (speechRecognizer == null) {
            initRecognizer();
        }
        if (speechRecognizer == null) {
            if (callback != null) callback.onError(-1, true);
            return;
        }
        mainHandler.post(() -> {
            try {
                speechRecognizer.cancel();
                speechRecognizer.startListening(recognizerIntent);
            } catch (Exception e) {
                if (callback != null) callback.onError(-2, false);
            }
        });
    }

    public void stop() {
        continuousMode = false;
        mainHandler.post(() -> {
            try {
                if (speechRecognizer != null) speechRecognizer.stopListening();
            } catch (Exception ignored) {}
        });
    }

    public void destroy() {
        isDestroyed = true;
        continuousMode = false;
        mainHandler.removeCallbacksAndMessages(null);
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
            } catch (Exception ignored) {}
            speechRecognizer = null;
        }
    }
}
