package com.herabarman.anuai.core.config;

import android.content.Context;
import android.content.SharedPreferences;

public final class AnuSettingsPrefs {

    private static final String PREFS_NAME = "anu_settings_prefs";
    private static final String KEY_LANG_MODE = "lang_mode"; // "auto", "bn", "en"
    private static final String KEY_TTS_PITCH = "tts_pitch";
    private static final String KEY_TTS_RATE = "tts_rate";
    private static final String KEY_VOICE_BN = "tts_voice_bn";
    private static final String KEY_VOICE_EN = "tts_voice_en";
    private static final String KEY_AUTO_SPEAK = "auto_speak";
    private static final String KEY_ACTIVE_MODEL_NAME = "active_model_name";
    private static final String KEY_ACTIVE_MODEL_PATH = "active_model_path";
    private static final String KEY_ROMANTIC_BOSS_MODE = "romantic_boss_mode";
    private static final String KEY_EYE_GESTURE_ENABLED = "eye_gesture_enabled";
    private static final String KEY_HAND_GESTURE_ENABLED = "hand_gesture_enabled";

    public static final String LANG_AUTO = "auto";
    public static final String LANG_BN = "bn";
    public static final String LANG_EN = "en";

    public static final float DEFAULT_PITCH = 1.02f;
    public static final float DEFAULT_RATE = 0.98f;

    private AnuSettingsPrefs() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getActiveModelName(Context context) {
        return prefs(context).getString(KEY_ACTIVE_MODEL_NAME, "");
    }

    public static void setActiveModelName(Context context, String name) {
        prefs(context).edit().putString(KEY_ACTIVE_MODEL_NAME, name == null ? "" : name).apply();
    }

    public static String getActiveModelPath(Context context) {
        return prefs(context).getString(KEY_ACTIVE_MODEL_PATH, "");
    }

    public static void setActiveModelPath(Context context, String path) {
        prefs(context).edit().putString(KEY_ACTIVE_MODEL_PATH, path == null ? "" : path).apply();
    }

    public static String getLanguageMode(Context context) {
        return prefs(context).getString(KEY_LANG_MODE, LANG_AUTO);
    }

    public static void setLanguageMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_LANG_MODE, mode).apply();
    }

    public static float getTtsPitch(Context context) {
        return prefs(context).getFloat(KEY_TTS_PITCH, DEFAULT_PITCH);
    }

    public static void setTtsPitch(Context context, float pitch) {
        float clamped = Math.max(0.80f, Math.min(1.25f, pitch));
        prefs(context).edit().putFloat(KEY_TTS_PITCH, clamped).apply();
    }

    public static float getTtsRate(Context context) {
        return prefs(context).getFloat(KEY_TTS_RATE, DEFAULT_RATE);
    }

    public static void setTtsRate(Context context, float rate) {
        float clamped = Math.max(0.70f, Math.min(1.30f, rate));
        prefs(context).edit().putFloat(KEY_TTS_RATE, clamped).apply();
    }

    public static String getSelectedBanglaVoice(Context context) {
        return prefs(context).getString(KEY_VOICE_BN, "");
    }

    public static void setSelectedBanglaVoice(Context context, String voiceName) {
        prefs(context).edit().putString(KEY_VOICE_BN, voiceName == null ? "" : voiceName).apply();
    }

    public static String getSelectedEnglishVoice(Context context) {
        return prefs(context).getString(KEY_VOICE_EN, "");
    }

    public static void setSelectedEnglishVoice(Context context, String voiceName) {
        prefs(context).edit().putString(KEY_VOICE_EN, voiceName == null ? "" : voiceName).apply();
    }

    public static boolean isAutoSpeakEnabled(Context context) {
        return prefs(context).getBoolean(KEY_AUTO_SPEAK, true);
    }

    public static void setAutoSpeakEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_AUTO_SPEAK, enabled).apply();
    }

    public static boolean isRomanticBossMode(Context context) {
        return prefs(context).getBoolean(KEY_ROMANTIC_BOSS_MODE, true);
    }

    public static void setRomanticBossMode(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_ROMANTIC_BOSS_MODE, enabled).apply();
    }

    public static boolean isEyeGestureEnabled(Context context) {
        return prefs(context).getBoolean(KEY_EYE_GESTURE_ENABLED, true);
    }

    public static void setEyeGestureEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_EYE_GESTURE_ENABLED, enabled).apply();
    }

    public static boolean isHandGestureEnabled(Context context) {
        return prefs(context).getBoolean(KEY_HAND_GESTURE_ENABLED, true);
    }

    public static void setHandGestureEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_HAND_GESTURE_ENABLED, enabled).apply();
    }

    public static boolean shouldReplyInEnglish(Context context, String userInput) {
        String mode = getLanguageMode(context);
        if (LANG_EN.equals(mode)) return true;
        if (LANG_BN.equals(mode)) return false;
        if (userInput == null) return false;
        boolean hasBangla = userInput.chars().anyMatch(c -> c >= 0x0980 && c <= 0x09FF);
        boolean hasLatin = userInput.chars().anyMatch(c -> (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z'));
        return !hasBangla && hasLatin;
    }

    public static String msg(Context context, String userInput, String bn, String en) {
        return shouldReplyInEnglish(context, userInput) ? en : bn;
    }
}
