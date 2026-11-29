package com.herabarman.anuai.voice.tts;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import com.herabarman.anuai.core.bus.AnuEventBus;
import com.herabarman.anuai.core.config.AnuSettingsPrefs;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class FemaleVoiceManager implements TextToSpeech.OnInitListener {

    public static class VoiceOption {
        public final String name;
        public final String displayLabel;
        public final boolean isFemale;
        public final boolean isOffline;

        public VoiceOption(String name, String displayLabel, boolean isFemale, boolean isOffline) {
            this.name = name;
            this.displayLabel = displayLabel;
            this.isFemale = isFemale;
            this.isOffline = isOffline;
        }
    }

    private static final String GOOGLE_TTS_PKG = "com.google.android.tts";

    private static volatile boolean globalSpeaking = false;

    private final Context context;
    private TextToSpeech tts;
    private boolean isReady = false;
    private boolean triedGoogleEngine = false;
    private volatile boolean instanceSpeaking = false;

    private final Locale banglaBdLocale = new Locale("bn", "BD");
    private final Locale banglaInLocale = new Locale("bn", "IN");

    private Voice cachedBanglaVoice;
    private Voice cachedEnglishVoice;
    private boolean banglaIsVerifiedFemale = false;
    private boolean englishIsVerifiedFemale = false;
    private String activeLangTag = "";

    public FemaleVoiceManager(Context context) {
        this.context = context.getApplicationContext();
        initTtsEngine(isPackageInstalled(GOOGLE_TTS_PKG));
    }

    private void initTtsEngine(boolean preferGoogle) {
        triedGoogleEngine = preferGoogle;
        if (preferGoogle) {
            tts = new TextToSpeech(context, this, GOOGLE_TTS_PKG);
        } else {
            tts = new TextToSpeech(context, this);
        }
    }

    private boolean isPackageInstalled(String pkg) {
        try {
            context.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @Override
    public void onInit(int status) {
        if (status != TextToSpeech.SUCCESS) {
            if (triedGoogleEngine) {
                try {
                    if (tts != null) tts.shutdown();
                } catch (Exception ignored) {}
                initTtsEngine(false);
            }
            return;
        }

        isReady = true;
        refreshCachedVoices();
        applyVoiceForLanguage(true);

        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String utteranceId) {
                instanceSpeaking = true;
                globalSpeaking = true;
                AnuEventBus.postSpeaking(true);
            }

            @Override
            public void onDone(String utteranceId) {
                instanceSpeaking = false;
                globalSpeaking = false;
                AnuEventBus.postSpeaking(false);
            }

            @Override
            public void onError(String utteranceId) {
                instanceSpeaking = false;
                globalSpeaking = false;
                AnuEventBus.postSpeaking(false);
            }

            @Override
            public void onStop(String utteranceId, boolean interrupted) {
                instanceSpeaking = false;
                globalSpeaking = false;
                AnuEventBus.postSpeaking(false);
            }
        });
    }

    public synchronized void refreshCachedVoices() {
        if (!isReady || tts == null) return;
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices == null || voices.isEmpty()) return;

            String savedBn = AnuSettingsPrefs.getSelectedBanglaVoice(context);
            String savedEn = AnuSettingsPrefs.getSelectedEnglishVoice(context);

            VoiceSelection bnSel = pickBestVoice(voices, true, savedBn);
            cachedBanglaVoice = bnSel.voice;
            banglaIsVerifiedFemale = bnSel.verifiedFemale;

            VoiceSelection enSel = pickBestVoice(voices, false, savedEn);
            cachedEnglishVoice = enSel.voice;
            englishIsVerifiedFemale = enSel.verifiedFemale;
            activeLangTag = "";
        } catch (Exception ignored) {}
    }

    private static class VoiceSelection {
        final Voice voice;
        final boolean verifiedFemale;

        VoiceSelection(Voice voice, boolean verifiedFemale) {
            this.voice = voice;
            this.verifiedFemale = verifiedFemale;
        }
    }

    private VoiceSelection pickBestVoice(Set<Voice> voices, boolean wantBangla, String savedName) {
        Voice best = null;
        int bestScore = Integer.MIN_VALUE;
        boolean bestFemale = false;

        for (Voice v : voices) {
            if (v == null || v.getLocale() == null) continue;
            String lang = v.getLocale().getLanguage();
            if (wantBangla && !"bn".equalsIgnoreCase(lang)) continue;
            if (!wantBangla && !"en".equalsIgnoreCase(lang)) continue;

            if (savedName != null && !savedName.isEmpty() && savedName.equals(v.getName())) {
                return new VoiceSelection(v, isKnownFemaleVoice(v));
            }

            int score = scoreVoice(v, wantBangla);
            if (score > bestScore) {
                bestScore = score;
                best = v;
                bestFemale = isKnownFemaleVoice(v);
            }
        }
        return new VoiceSelection(best, bestFemale);
    }

    private int scoreVoice(Voice v, boolean wantBangla) {
        String name = v.getName().toLowerCase(Locale.ROOT);
        int score = 0;

        if (isKnownMaleVoice(v)) {
            score -= 250;
        }
        if (isKnownFemaleVoice(v)) {
            score += 150;
        }
        if (!v.isNetworkConnectionRequired()) {
            score += 30;
        }
        if (v.getQuality() >= Voice.QUALITY_HIGH) {
            score += 20;
        } else if (v.getQuality() <= Voice.QUALITY_LOW) {
            score -= 20;
        }
        if (wantBangla) {
            String country = v.getLocale().getCountry();
            if ("BD".equalsIgnoreCase(country)) score += 15;
            if (name.contains("ban") || name.contains("bnf")) score += 40;
        } else {
            String country = v.getLocale().getCountry();
            if ("IN".equalsIgnoreCase(country)) score += 12; // Natural Indian/South-Asian English tone
            if ("US".equalsIgnoreCase(country)) score += 10;
            if (name.contains("sfg") || name.contains("tpf") || name.contains("ena") || name.contains("iob")) {
                score += 35;
            }
        }
        if (name.contains("-local")) score += 10;
        return score;
    }

    public static boolean isKnownFemaleVoice(Voice v) {
        if (v == null) return false;
        String name = v.getName().toLowerCase(Locale.ROOT);
        if (isKnownMaleVoice(v)) return false;
        if (name.contains("female") || name.contains("woman") || name.contains("girl") || name.contains("f00")) {
            return true;
        }
        // Google TTS verified female identifiers (Bangla & English)
        return name.contains("-ban-") || name.endsWith("-ban")
                || name.contains("-bnf-") || name.endsWith("-bnf")
                || name.contains("-bna-") || name.contains("-bnd-")
                || name.contains("-sfg-") || name.contains("-tpf-")
                || name.contains("-iob-") || name.contains("-iol-")
                || name.contains("-ena-") || name.contains("-enc-")
                || name.contains("-gba-") || name.contains("-gbc-");
    }

    public static boolean isKnownMaleVoice(Voice v) {
        if (v == null) return false;
        String name = v.getName().toLowerCase(Locale.ROOT);
        return name.contains("#male") || name.contains("_male") || name.contains("-male")
                || name.contains("-bar-") || name.contains("-abd-")
                || name.contains("-bnm-") || name.contains("-ahm-")
                || name.contains("-bnc-") || name.contains("-tpd-")
                || name.contains("-iom-") || name.contains("-iog-")
                || name.contains("-rjs-") || name.contains("-gbb-")
                || name.contains("-enb-") || name.contains("-end-");
    }

    private void applyVoiceForLanguage(boolean useBangla) {
        if (!isReady || tts == null) return;
        String targetTag = useBangla ? "bn" : "en";
        Voice targetVoice = useBangla ? cachedBanglaVoice : cachedEnglishVoice;
        boolean verifiedFemale = useBangla ? banglaIsVerifiedFemale : englishIsVerifiedFemale;

        // Avoid unnatural pitch distortion on already-female neural voices
        float basePitch = AnuSettingsPrefs.getTtsPitch(context);
        float finalPitch = verifiedFemale ? basePitch : Math.min(1.12f, basePitch + 0.06f);
        float rate = AnuSettingsPrefs.getTtsRate(context);

        tts.setPitch(finalPitch);
        tts.setSpeechRate(rate);

        if (targetTag.equals(activeLangTag)) {
            return;
        }
        activeLangTag = targetTag;

        try {
            if (targetVoice != null) {
                tts.setVoice(targetVoice);
            } else if (useBangla) {
                int res = tts.setLanguage(banglaBdLocale);
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(banglaInLocale);
                }
            } else {
                tts.setLanguage(Locale.US);
            }
        } catch (Exception ignored) {}
    }

    public void speak(String text) {
        if (!AnuSettingsPrefs.isAutoSpeakEnabled(context)) return;
        speakForce(text);
    }

    public void speakForce(String text) {
        if (!isReady || tts == null || text == null) return;
        String cleaned = cleanForSpeech(text, triedGoogleEngine);
        if (cleaned.isEmpty()) return;

        boolean hasBangla = cleaned.chars().anyMatch(c -> c >= 0x0980 && c <= 0x09FF);
        applyVoiceForLanguage(hasBangla);

        Bundle params = new Bundle();
        params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
        int res = tts.speak(cleaned, TextToSpeech.QUEUE_FLUSH, params, "anu_tts_" + System.currentTimeMillis());
        if (res == TextToSpeech.SUCCESS) {
            instanceSpeaking = true;
            globalSpeaking = true;
            AnuEventBus.postSpeaking(true);
        }
    }

    public List<VoiceOption> getAvailableVoices(boolean bangla) {
        if (!isReady || tts == null) return Collections.emptyList();
        List<VoiceOption> list = new ArrayList<>();
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices == null) return list;
            for (Voice v : voices) {
                if (v == null || v.getLocale() == null) continue;
                String lang = v.getLocale().getLanguage();
                if (bangla && !"bn".equalsIgnoreCase(lang)) continue;
                if (!bangla && !"en".equalsIgnoreCase(lang)) continue;
                if (isKnownMaleVoice(v)) continue;

                boolean female = isKnownFemaleVoice(v);
                boolean offline = !v.isNetworkConnectionRequired();
                String shortTag = formatVoiceLabel(v, female, offline);
                list.add(new VoiceOption(v.getName(), shortTag, female, offline));
            }
            list.sort((a, b) -> Boolean.compare(b.isFemale, a.isFemale));
        } catch (Exception ignored) {}
        return list;
    }

    private String formatVoiceLabel(Voice v, boolean female, boolean offline) {
        String loc = v.getLocale().toLanguageTag();
        String raw = v.getName();
        String code = raw;
        int idx = raw.indexOf("-x-");
        if (idx >= 0 && idx + 3 < raw.length()) {
            code = raw.substring(idx + 3);
        }
        String tag = female ? "Female" : "Natural";
        String net = offline ? "Offline" : "HD Network";
        return loc + " • " + code + " (" + tag + ", " + net + ")";
    }

    public String getActiveVoiceLabel(boolean bangla) {
        Voice v = bangla ? cachedBanglaVoice : cachedEnglishVoice;
        if (v == null) return bangla ? "ডিফল্ট বাংলা কণ্ঠ" : "Default English Voice";
        return formatVoiceLabel(v, isKnownFemaleVoice(v), !v.isNetworkConnectionRequired());
    }

    public static String cleanForSpeech(String raw) {
        return cleanForSpeech(raw, true);
    }

    public static String cleanForSpeech(String raw, boolean preferLoanwordBoss) {
        if (raw == null) return "";
        String bossReplacement = preferLoanwordBoss ? "Boss" : "বস্\u200C";
        String cleaned = raw
                .replaceAll("https?://\\S+", "")
                .replaceAll("[●•✓✕→←↑↓★☆#_`~*🤫😉😊❤️]", " ")
                .replace("—", ", ")
                .replace("।", "। ")
                .replace("বসের", preferLoanwordBoss ? "Boss-এর" : "বস্\u200C-এর")
                .replace("বসকে", preferLoanwordBoss ? "Boss-কে" : "বস্\u200C-কে")
                .replaceAll("(?<![\\u0980-\\u09FF])বস(?![\\u0980-\\u09FF])", bossReplacement)
                .replaceAll("\\s+", " ")
                .trim();
        return cleaned;
    }

    public boolean isReady() {
        return isReady;
    }

    public boolean isSpeaking() {
        return instanceSpeaking || (tts != null && safeIsTtsSpeaking());
    }

    public static boolean isAnySpeaking() {
        return globalSpeaking;
    }

    private boolean safeIsTtsSpeaking() {
        try {
            return tts != null && tts.isSpeaking();
        } catch (Exception ignored) {
            return false;
        }
    }

    public void stop() {
        instanceSpeaking = false;
        globalSpeaking = false;
        if (tts != null) {
            try {
                tts.stop();
            } catch (Exception ignored) {}
        }
        AnuEventBus.postSpeaking(false);
    }

    public void shutdown() {
        instanceSpeaking = false;
        globalSpeaking = false;
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignored) {}
        }
        AnuEventBus.postSpeaking(false);
    }
}
