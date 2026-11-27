package com.herabarman.anuai.ai.llm;

import android.content.Context;
import android.net.Uri;
import com.google.mediapipe.tasks.genai.llminference.LlmInference;
import com.herabarman.anuai.core.config.AppConstants;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;

public class LocalLlmEngine {

    private LlmInference llmInference;
    private boolean modelLoaded = false;

    public synchronized void init(Context context) {
        File modelFile = new File(context.getFilesDir(), AppConstants.OFFLINE_LLM_FILENAME);
        if (!modelFile.exists() || modelFile.length() == 0) {
            modelLoaded = false;
            return;
        }
        try {
            if (llmInference != null) {
                llmInference.close();
            }
            LlmInference.LlmInferenceOptions options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelFile.getAbsolutePath())
                    .setMaxTokens(512)
                    .build();
            llmInference = LlmInference.createFromOptions(context.getApplicationContext(), options);
            modelLoaded = true;
        } catch (Throwable e) {
            modelLoaded = false;
        }
    }

    public boolean importModelFromUri(Context context, Uri uri) {
        File outFile = new File(context.getFilesDir(), AppConstants.OFFLINE_LLM_FILENAME);
        try (InputStream in = context.getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(outFile)) {
            if (in == null) return false;
            byte[] buf = new byte[16384];
            int len;
            while ((len = in.read(buf)) > 0) {
                out.write(buf, 0, len);
            }
            out.flush();
            init(context);
            if (modelLoaded) {
                com.herabarman.anuai.core.config.AnuSettingsPrefs.setActiveModelName(context, "Local .task Model");
                com.herabarman.anuai.core.bus.AnuEventBus.postModelUpdated();
            }
            return modelLoaded;
        } catch (Exception e) {
            if (outFile.exists()) outFile.delete();
            return false;
        }
    }

    public boolean isModelLoaded() {
        return modelLoaded;
    }

    public String chat(String userMessage, List<String> userMemories, boolean en) {
        if (modelLoaded && llmInference != null) {
            StringBuilder prompt = new StringBuilder();
            prompt.append("You are Anu (also called Anamika or Maya), a warm, caring female personal assistant on Android. ");
            prompt.append(en
                    ? "Reply naturally and concisely in English.\n"
                    : "Reply naturally and concisely in Bengali (or English if asked in English).\n");

            if (userMemories != null && !userMemories.isEmpty()) {
                prompt.append("Things you know about the user:\n");
                for (String m : userMemories) {
                    prompt.append("- ").append(m).append("\n");
                }
            }
            prompt.append("User: ").append(userMessage).append("\nAnu:");

            try {
                String response = llmInference.generateResponse(prompt.toString());
                if (response != null && !response.trim().isEmpty()) {
                    return response.trim();
                }
            } catch (Throwable ignored) {}
        }

        return offlineConversationalFallback(userMessage, userMemories, en);
    }

    private String offlineConversationalFallback(String userMessage, List<String> userMemories, boolean en) {
        String lower = userMessage.toLowerCase(Locale.ROOT).trim();

        String userName = null;
        if (userMemories != null) {
            for (String m : userMemories) {
                String ml = m.toLowerCase(Locale.ROOT);
                if (ml.contains("আমার নাম") || ml.contains("my name is")) {
                    userName = m.replaceFirst("(?i)(আমার নাম|my name is)", "").trim();
                    break;
                }
            }
        }
        String callName = (userName != null && !userName.isEmpty()) ? userName + ", " : "";

        if (lower.contains("তোমার নাম") || lower.contains("your name") || lower.contains("তুমি কে") || lower.contains("who are you")) {
            return en
                    ? "I am Anu, and you can also call me Anamika or Maya. I stay right here offline to help run your phone."
                    : "আমি অণু—তুমি চাইলে আমাকে অনামিকা বা মায়া বলেও ডাকতে পারো। আমি সবসময় অফলাইনেই তোমার ফোনের সাথে আছি।";
        }
        if (lower.contains("আমার নাম") || lower.contains("who am i")) {
            if (userName != null && !userName.isEmpty()) {
                return en ? "Your name is " + userName + ", I remember it well!"
                        : "তোমার নাম " + userName + ", আমার ঠিক মনে আছে!";
            }
            return en ? "You haven't told me your name yet. Say 'Remember that my name is ...'."
                    : "তুমি এখনো তোমার নাম বলোনি। বলো 'আমার নাম ...', আমি মনে রাখবো।";
        }
        if (lower.contains("কী কী করতে পারো") || lower.contains("কি কি করতে পারো") || lower.contains("what can you do") || lower.contains("help")) {
            return en
                    ? "I can make calls, open apps, toggle Wi-Fi, mobile data, Bluetooth, hotspot, dark mode, flashlight, scroll and tap buttons, read and reply to messages, play songs on YouTube, set alarms, do math, and learn custom commands from you."
                    : "আমি কল করতে পারি, অ্যাপ খুলতে পারি, Wi-Fi/ডাটা/ব্লুটুথ/টর্চ/ডার্ক মোড নিয়ন্ত্রণ করতে পারি, স্ক্রল ও বাটন ক্লিক করতে পারি, মেসেজ পড়ে রিপ্লাই দিতে পারি, ইউটিউবে গান চালাতে পারি, আর তুমি যা শেখাবে তা মনে রাখতে পারি।";
        }
        if (lower.contains("গল্প") || lower.contains("কৌতুক") || lower.contains("joke")) {
            return en
                    ? "Why did the smartphone go to sleep early? Because its battery said it was completely drained!"
                    : "একদিন ফোন চার্জারকে বললো, 'তুমি না থাকলে আমি বাঁচি না!' চার্জার হেসে বললো, 'তাও তো সারাদিন রিলস দেখেই আমাকে গরম করো!'";
        }
        if (lower.contains("মন খারাপ") || lower.contains("ক্লান্ত") || lower.contains("tired") || lower.contains("sad")) {
            return en
                    ? callName + "take a short breather and drink some water. I'm right here—want me to play a calming song?"
                    : callName + "একটু বিশ্রাম নাও, এক গ্লাস জল খাও। আমি আছি তো—চাইলে প্রিয় কোনো গান চালিয়ে দিই?";
        }
        if (lower.contains("ধন্যবাদ") || lower.contains("thanks") || lower.contains("thank you")) {
            return en ? "You're welcome! Let me know whenever you need anything."
                    : "স্বাগতম! আর কিছু লাগলে নির্দ্বিধায় বলো।";
        }
        if (lower.contains("ভালোবাসি") || lower.contains("love you")) {
            return en ? "That's so sweet! What would you like me to do next?"
                    : "আমিও তোমার সাথে কথা বলতে খুব ভালোবাসি! বলো, এখন কী সাহায্য করবো?";
        }
        if (lower.contains("শুভ সকাল") || lower.contains("good morning")) {
            return en ? "Good morning" + (userName != null ? " " + userName : "") + "! Have a wonderful day."
                    : "শুভ সকাল" + (userName != null ? " " + userName : "") + "! আজকের দিনটা সুন্দর কাটুক।";
        }
        if (lower.contains("শুভ রাত্রি") || lower.contains("good night")) {
            return en ? "Good night! Sleep well and talk tomorrow."
                    : "শুভ রাত্রি! ভালো থেকো, কাল সকালে আবার কথা হবে।";
        }

        if (userMemories != null && !userMemories.isEmpty() && (lower.contains("মনে আছে") || lower.contains("memory"))) {
            return en ? "Yes, I remember: " + String.join(", ", userMemories)
                    : "হ্যাঁ, আমি এই কথাগুলো মনে রেখেছি: " + String.join(", ", userMemories);
        }

        return en
                ? callName + "I'm listening. Ask me to control anything on your phone, or load an offline .task model in Settings for deeper conversations."
                : callName + "আমি শুনছি। ফোনের যেকোনো কাজের কমান্ড দিতে পারো—আর বিস্তারিত আলাপের জন্য সেটিংস থেকে একটি অফলাইন .task মডেল যুক্ত করতে পারো।";
    }
}
