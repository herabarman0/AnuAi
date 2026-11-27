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
            return modelLoaded;
        } catch (Exception e) {
            if (outFile.exists()) outFile.delete();
            return false;
        }
    }

    public boolean isModelLoaded() {
        return modelLoaded;
    }

    public String chat(String userMessage, List<String> userMemories) {
        if (modelLoaded && llmInference != null) {
            StringBuilder prompt = new StringBuilder();
            prompt.append("You are Anu (also called Anamika or Maya), a warm, caring female personal assistant on Android. ");
            prompt.append("Reply naturally and concisely in Bengali (or English if asked in English).\n");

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

        return offlineConversationalFallback(userMessage, userMemories);
    }

    private String offlineConversationalFallback(String userMessage, List<String> userMemories) {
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

        if (lower.contains("তোমার নাম") || lower.contains("your name") || lower.contains("তুমি কে")) {
            return "আমি অণু—তুমি চাইলে আমাকে অনামিকা বা মায়া বলেও ডাকতে পারো। আমি সবসময় অফলাইনেই তোমার ফোনের সাথে আছি।";
        }
        if (lower.contains("আমার নাম") || lower.contains("who am i")) {
            if (userName != null && !userName.isEmpty()) {
                return "তোমার নাম " + userName + ", আমার ঠিক মনে আছে!";
            }
            return "তুমি এখনো তোমার নাম বলোনি। বলো 'আমার নাম ...', আমি মনে রাখবো।";
        }
        if (lower.contains("কী কী করতে পারো") || lower.contains("কি কি করতে পারো") || lower.contains("what can you do") || lower.contains("help")) {
            return "আমি কল করতে পারি, অ্যাপ খুলতে পারি, Wi-Fi/ডাটা/ব্লুটুথ/ব্রাইটনেস ও ফ্ল্যাশলাইট সামলাতে পারি, অ্যালার্ম ও টাইমার দিতে পারি, মিউজিক কন্ট্রোল করতে পারি, হিসাব কষতে পারি—আর তুমি যা শেখাবে তা মনে রাখতে পারি।";
        }
        if (lower.contains("গল্প") || lower.contains("কৌতুক") || lower.contains("joke")) {
            return "একদিন ফোন চার্জারকে বললো, 'তুমি না থাকলে আমি বাঁচি না!' চার্জার হেসে বললো, 'তাও তো সারাদিন রিলস দেখেই আমাকে গরম করো!'";
        }
        if (lower.contains("মন খারাপ") || lower.contains("ক্লান্ত") || lower.contains("tired") || lower.contains("sad")) {
            return callName + "একটু বিশ্রাম নাও, এক গ্লাস জল খাও। আমি আছি তো—চাইলে প্রিয় কোনো গান চালিয়ে দিই?";
        }
        if (lower.contains("ধন্যবাদ") || lower.contains("thanks") || lower.contains("thank you")) {
            return "স্বাগতম! আর কিছু লাগলে নির্দ্বিধায় বলো।";
        }
        if (lower.contains("ভালোবাসি") || lower.contains("love you")) {
            return "আমিও তোমার সাথে কথা বলতে খুব ভালোবাসি! বলো, এখন কী সাহায্য করবো?";
        }
        if (lower.contains("শুভ সকাল") || lower.contains("good morning")) {
            return "শুভ সকাল" + (userName != null ? " " + userName : "") + "! আজকের দিনটা সুন্দর কাটুক।";
        }
        if (lower.contains("শুভ রাত্রি") || lower.contains("good night")) {
            return "শুভ রাত্রি! ভালো থেকো, কাল সকালে আবার কথা হবে।";
        }

        if (userMemories != null && !userMemories.isEmpty() && (lower.contains("মনে আছে") || lower.contains("memory"))) {
            return "হ্যাঁ, আমি এই কথাগুলো মনে রেখেছি: " + String.join(", ", userMemories);
        }

        return callName + "আমি শুনছি। তুমি ফোনের যেকোনো কাজের কমান্ড দিতে পারো—আর গভীর গল্প ও প্রশ্নের উত্তরের জন্য সেটিংস থেকে একটি অফলাইন .task মডেল যুক্ত করতে পারো।";
    }
}
