package com.herabarman.anuai.voice.tts;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import com.herabarman.anuai.core.bus.AnuEventBus;
import java.util.Locale;
import java.util.Set;

public class FemaleVoiceManager implements TextToSpeech.OnInitListener {

    private final TextToSpeech tts;
    private boolean isReady = false;
    private final Locale banglaLocale = new Locale("bn", "BD");

    public FemaleVoiceManager(Context context) {
        tts = new TextToSpeech(context.getApplicationContext(), this);
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            isReady = true;
            // মেয়ের কণ্ঠের জন্য মিষ্টি ও স্পষ্ট পিচ এবং স্বাভাবিক গতি
            tts.setPitch(1.18f);
            tts.setSpeechRate(0.96f);
            selectBestFemaleVoice(banglaLocale);

            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override
                public void onStart(String utteranceId) {
                    AnuEventBus.postSpeaking(true);
                }

                @Override
                public void onDone(String utteranceId) {
                    AnuEventBus.postSpeaking(false);
                }

                @Override
                public void onError(String utteranceId) {
                    AnuEventBus.postSpeaking(false);
                }
            });
        }
    }

    private void selectBestFemaleVoice(Locale preferredLocale) {
        try {
            int res = tts.setLanguage(preferredLocale);
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(new Locale("bn", "IN"));
            }

            Set<Voice> voices = tts.getVoices();
            if (voices != null) {
                for (Voice v : voices) {
                    String name = v.getName().toLowerCase(Locale.ROOT);
                    boolean isOffline = !v.isNetworkConnectionRequired();
                    boolean isBangla = "bn".equals(v.getLocale().getLanguage());
                    boolean looksFemale = name.contains("female")
                            || name.contains("f00")
                            || name.contains("bn-bd-x-ban")
                            || name.contains("bn-in-x-bnf")
                            || name.contains("sfg");

                    if (isBangla && isOffline && looksFemale) {
                        tts.setVoice(v);
                        return;
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    private void selectEnglishFemaleVoice() {
        try {
            tts.setLanguage(Locale.US);
            Set<Voice> voices = tts.getVoices();
            if (voices != null) {
                for (Voice v : voices) {
                    String name = v.getName().toLowerCase(Locale.ROOT);
                    boolean isOffline = !v.isNetworkConnectionRequired();
                    boolean isEnglish = "en".equals(v.getLocale().getLanguage());
                    boolean looksFemale = name.contains("female")
                            || name.contains("sfg")
                            || name.contains("tpf")
                            || name.contains("iob");

                    if (isEnglish && isOffline && looksFemale) {
                        tts.setVoice(v);
                        return;
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    public void speak(String text) {
        if (!isReady || text == null || text.trim().isEmpty()) return;

        boolean hasBangla = text.chars().anyMatch(c -> c >= 0x0980 && c <= 0x09FF);
        if (hasBangla) {
            selectBestFemaleVoice(banglaLocale);
        } else {
            selectEnglishFemaleVoice();
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "anu_tts_" + System.currentTimeMillis());
    }

    public boolean isReady() {
        return isReady;
    }

    public void stop() {
        if (tts != null) tts.stop();
        AnuEventBus.postSpeaking(false);
    }

    public void shutdown() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        AnuEventBus.postSpeaking(false);
    }
}
