package com.herabarman.anuai.core.config;

public final class AppConstants {
    private AppConstants() {}

    public static final String CHANNEL_ID = "anu_assistant_channel";
    public static final int NOTIFICATION_ID = 1001;

    // Wake Words (ইংরেজি + বাংলা + সম্ভাব্য STT উচ্চারণ)
    public static final String[] WAKE_WORDS = {
        "anamika", "অনামিকা", "আনামিকা", "onamika",
        "maya", "মায়া", "মায়া", "maiya",
        "anu", "অণু", "অনু", "আনু", "অন্নু", "অনুয়া", "অনুয়া", "annu", "anuu"
    };

    // অফলাইন AI মডেল ফাইল নাম (অ্যাপের প্রাইভেট ফাইল ডিরেক্টরিতে সংরক্ষিত হবে)
    public static final String OFFLINE_LLM_FILENAME = "anu_model.task";
}
