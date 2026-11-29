package com.herabarman.anuai.ai.llm;

import android.content.Context;
import android.net.Uri;
import com.google.mediapipe.tasks.genai.llminference.LlmInference;
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession;
import com.herabarman.anuai.core.config.AnuSettingsPrefs;
import com.herabarman.anuai.core.config.AppConstants;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Pattern;

public class LocalLlmEngine {

    private static final Pattern CODE_FENCE_PATTERN = Pattern.compile("```");
    private static final Pattern CODE_KEYWORD_PATTERN = Pattern.compile(
            "(?im)(^|\\n)\\s*(def\\s+\\w+|class\\s+\\w+|public\\s+(static|class)|private\\s+\\w+|protected\\s+\\w+|"
                    + "import\\s+[\\w.*]+|from\\s+\\w+\\s+import|#include\\b|using\\s+namespace|"
                    + "function\\s+\\w*\\s*\\(|const\\s+\\w+\\s*=|let\\s+\\w+\\s*=|var\\s+\\w+\\s*=|"
                    + "console\\.log\\(|System\\.out\\.print|printf\\(|println\\(|"
                    + "<(!DOCTYPE|html|head|body|div|script|style)\\b|<\\?php|"
                    + "SELECT\\s+.+\\s+FROM\\b|CREATE\\s+TABLE\\b|return\\s+[\\w\"'\\[({]+;)");

    private static final Random RANDOM = new Random();

    private static final Object LLM_LOCK = new Object();
    private static LlmInference sharedLlmInference;
    private static boolean sharedModelLoaded = false;
    private static String sharedLoadedPath = "";
    private static String sharedLastError = "";

    private String activeModelName = "";
    private boolean romanticBossMode = true;

    public void init(Context context) {
        synchronized (LLM_LOCK) {
            activeModelName = AnuSettingsPrefs.getActiveModelName(context);
            romanticBossMode = AnuSettingsPrefs.isRomanticBossMode(context);
            File modelFile = OfflineModelManager.getActiveModelFile(context);
            if (modelFile == null || !modelFile.exists() || modelFile.length() < 1024 * 1024) {
                closeSharedLocked();
                sharedLastError = "";
                return;
            }
            String targetPath = modelFile.getAbsolutePath();
            if (sharedModelLoaded && sharedLlmInference != null && targetPath.equals(sharedLoadedPath)) {
                return;
            }
            loadFromFileLocked(context.getApplicationContext(), modelFile);
        }
    }

    public boolean loadSpecificModelFile(Context context, File modelFile, String modelTitle) {
        synchronized (LLM_LOCK) {
            if (modelFile == null || !modelFile.exists() || modelFile.length() < 1024 * 1024) {
                sharedLastError = "মডেল ফাইল পাওয়া যায়নি।";
                return false;
            }
            AnuSettingsPrefs.setActiveModelPath(context, modelFile.getAbsolutePath());
            if (modelTitle != null && !modelTitle.isEmpty()) {
                AnuSettingsPrefs.setActiveModelName(context, modelTitle);
                activeModelName = modelTitle;
            }
            boolean ok = loadFromFileLocked(context.getApplicationContext(), modelFile);
            if (ok) {
                com.herabarman.anuai.core.bus.AnuEventBus.postModelUpdated();
            }
            return ok;
        }
    }

    public static void closeSharedModel() {
        synchronized (LLM_LOCK) {
            closeSharedLocked();
        }
    }

    private static void closeSharedLocked() {
        if (sharedLlmInference != null) {
            try {
                sharedLlmInference.close();
            } catch (Throwable ignored) {}
            sharedLlmInference = null;
        }
        sharedModelLoaded = false;
        sharedLoadedPath = "";
    }

    private boolean loadFromFileLocked(Context appContext, File modelFile) {
        closeSharedLocked();
        String path = modelFile.getAbsolutePath();
        String firstErr = "";

        // 1. Default backend with 1024 token window
        try {
            LlmInference.LlmInferenceOptions options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(path)
                    .setMaxTokens(1024)
                    .setMaxTopK(40)
                    .build();
            sharedLlmInference = LlmInference.createFromOptions(appContext, options);
            sharedModelLoaded = true;
            sharedLoadedPath = path;
            sharedLastError = "";
            return true;
        } catch (Throwable e) {
            firstErr = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        }

        // 2. Explicit CPU backend fallback (fixes MediaTek / Mali / Exynos GPU OpenCL crashes)
        try {
            LlmInference.LlmInferenceOptions cpuOptions = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(path)
                    .setMaxTokens(1024)
                    .setMaxTopK(40)
                    .setPreferredBackend(LlmInference.Backend.CPU)
                    .build();
            sharedLlmInference = LlmInference.createFromOptions(appContext, cpuOptions);
            sharedModelLoaded = true;
            sharedLoadedPath = path;
            sharedLastError = "";
            return true;
        } catch (Throwable e2) {
            // 3. Smaller context window for lower-RAM Android devices
            try {
                LlmInference.LlmInferenceOptions liteOptions = LlmInference.LlmInferenceOptions.builder()
                        .setModelPath(path)
                        .setMaxTokens(512)
                        .setMaxTopK(24)
                        .setPreferredBackend(LlmInference.Backend.CPU)
                        .build();
                sharedLlmInference = LlmInference.createFromOptions(appContext, liteOptions);
                sharedModelLoaded = true;
                sharedLoadedPath = path;
                sharedLastError = "";
                return true;
            } catch (Throwable e3) {
                sharedModelLoaded = false;
                sharedLoadedPath = "";
                sharedLastError = e3.getMessage() != null ? e3.getMessage() : firstErr;
                return false;
            }
        }
    }

    public boolean importModelFromUri(Context context, Uri uri) {
        File dir = OfflineModelManager.getModelsDir(context);
        String fileName = "custom_" + System.currentTimeMillis() + ".task";
        File outFile = new File(dir, fileName);
        try (InputStream in = context.getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(outFile)) {
            if (in == null) return false;
            byte[] buf = new byte[16384];
            int len;
            while ((len = in.read(buf)) > 0) {
                out.write(buf, 0, len);
            }
            out.flush();
            if (outFile.length() < 1024 * 1024) {
                outFile.delete();
                return false;
            }
            String displayName = "Imported .task (" + (outFile.length() / (1024 * 1024)) + " MB)";
            boolean ok = loadSpecificModelFile(context, outFile, displayName);
            if (!ok) {
                // Keep saved or clean invalid file
                outFile.delete();
            }
            return ok;
        } catch (Exception e) {
            if (outFile.exists()) outFile.delete();
            return false;
        }
    }

    public boolean isModelLoaded() {
        return sharedModelLoaded && sharedLlmInference != null;
    }

    public static String getLastLoadError() {
        return sharedLastError;
    }

    public String chat(String userMessage, List<String> userMemories, boolean en) {
        String quickReply = matchQuickConversationalReply(userMessage, userMemories, en);
        if (quickReply != null) {
            return quickReply;
        }

        if (isModelLoaded()) {
            String normalized = normalizeChatInput(userMessage);
            boolean codeRequested = isCodeRequest(normalized);
            boolean hasBanglaScript = containsBangla(userMessage);
            boolean isTinyEnglishOnlyModel = activeModelName != null
                    && activeModelName.toLowerCase(Locale.ROOT).contains("smollm");

            if (!(isTinyEnglishOnlyModel && hasBanglaScript)) {
                StringBuilder prompt = new StringBuilder();
                prompt.append("You are Anu, a witty, romantic female assistant created by Hera Barman. Call user Boss. ");
                if (codeRequested) {
                    prompt.append("Answer concisely. ");
                } else {
                    prompt.append("Reply warmly in 1-2 short plain-text sentences (no code). ");
                }
                if (isTinyEnglishOnlyModel || en) {
                    prompt.append("Reply in English.");
                } else {
                    prompt.append("Reply in sweet Bengali or simple English.");
                }

                if (userMemories != null && !userMemories.isEmpty()) {
                    prompt.append(" Memory: ");
                    int count = Math.min(2, userMemories.size());
                    for (int i = 0; i < count; i++) {
                        if (i > 0) prompt.append("; ");
                        prompt.append(userMemories.get(i));
                    }
                    prompt.append(".");
                }

                prompt.append("\nBoss: ").append(normalized).append("\nAnu:");

                String raw = generateWithLowTempSession(prompt.toString());
                String sanitized = sanitizeLlmOutput(raw, codeRequested);
                if (sanitized != null && !sanitized.isEmpty()) {
                    return sanitized;
                }
            }
        }

        return offlineConversationalFallback(userMessage, userMemories, en);
    }

    private String generateWithLowTempSession(String prompt) {
        synchronized (LLM_LOCK) {
            if (sharedLlmInference == null) return null;
            try {
                LlmInferenceSession.LlmInferenceSessionOptions sessionOpts =
                        LlmInferenceSession.LlmInferenceSessionOptions.builder()
                                .setTopK(25)
                                .setTopP(0.85f)
                                .setTemperature(0.45f)
                                .build();
                try (LlmInferenceSession session = LlmInferenceSession.createFromOptions(sharedLlmInference, sessionOpts)) {
                    session.addQueryChunk(prompt);
                    return session.generateResponse();
                }
            } catch (Throwable ignored) {
                try {
                    return sharedLlmInference.generateResponse(prompt);
                } catch (Throwable e2) {
                    return null;
                }
            }
        }
    }

    public static String normalizeChatInput(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replaceAll("\\s+", " ");
        s = s.replaceAll("(?i)\\b(hlw+|hlo+|helo+|hellow+|heloo+)\\b", "hello");
        s = s.replaceAll("(?i)\\b(hii+|hy+|heyy+)\\b", "hi");
        s = s.replaceAll("(?i)\\b(hw|how)\\s+r\\s+u\\b", "how are you");
        s = s.replaceAll("(?i)\\b(kmn|kemon)\\s+(acho|aco|asen)\\b", "how are you");
        s = s.replaceAll("(?i)\\b(thnx|tnx|thx|tq)\\b", "thank you");
        s = s.replaceAll("(?i)\\b(plz|pls)\\b", "please");
        s = s.replaceAll("(?i)\\bwht\\b", "what");
        s = s.replaceAll("(?i)\\bknw\\b", "know");
        s = s.replaceAll("(?i)\\bu\\b", "you");
        s = s.replaceAll("(?i)\\br\\b", "are");
        s = s.replaceAll("(?i)\\bur\\b", "your");
        return s.trim();
    }

    public static boolean isCodeRequest(String text) {
        if (text == null) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains("code") || lower.contains("program") || lower.contains("python")
                || lower.contains("java") || lower.contains("kotlin") || lower.contains("javascript")
                || lower.contains("html") || lower.contains("css") || lower.contains("sql")
                || lower.contains("script") || lower.contains("function") || lower.contains("কোড")
                || lower.contains("প্রোগ্রাম");
    }

    public static String sanitizeLlmOutput(String raw, boolean codeRequested) {
        if (raw == null) return null;
        String text = raw.trim();
        if (text.isEmpty()) return null;

        String[] stopMarkers = {
                "<|im_end|>", "<|im_start|>", "<|endoftext|>", "<end_of_turn>", "<start_of_turn>",
                "</s>", "<eos>", "<bos>", "[/INST]", "[INST]",
                "\nUser:", "\nHuman:", "\nSystem:", "\nAnu:", "\nAssistant:"
        };
        for (String marker : stopMarkers) {
            int idx = text.indexOf(marker);
            if (idx == 0) {
                text = text.substring(marker.length()).trim();
            } else if (idx > 0) {
                text = text.substring(0, idx).trim();
            }
        }

        text = text.replaceAll("^(?i)(Anu|Assistant|Maya|Anamika)\\s*:\\s*", "").trim();
        text = text.replaceAll("(?i)<\\|[^|>]+\\|>", "").trim();

        if (text.length() < 2 || text.contains("\uFFFD")) {
            return null;
        }
        if (!codeRequested && looksLikeCode(text)) {
            return null;
        }
        if (looksLikeGibberishLoop(text)) {
            return null;
        }
        return text;
    }

    public static boolean looksLikeCode(String text) {
        if (text == null || text.isEmpty()) return false;
        if (CODE_FENCE_PATTERN.matcher(text).find()) return true;
        if (CODE_KEYWORD_PATTERN.matcher(text).find()) return true;

        int codePunct = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '{' || c == '}' || c == ';') {
                codePunct++;
            }
        }
        if (codePunct >= 3 || (text.contains("()") && text.contains("{"))) {
            return true;
        }
        return text.contains("=>") || text.contains("==");
    }

    private static boolean looksLikeGibberishLoop(String text) {
        String[] lines = text.split("\\n");
        if (lines.length >= 4) {
            int dup = 0;
            for (int i = 1; i < lines.length; i++) {
                if (!lines[i].trim().isEmpty() && lines[i].trim().equals(lines[i - 1].trim())) {
                    dup++;
                }
            }
            if (dup >= 2) return true;
        }
        int readableChars = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= 0x0980 && c <= 0x09FF) || Character.isDigit(c)) {
                readableChars++;
            }
        }
        return readableChars < 2;
    }

    public static String matchQuickConversationalReply(String userMessage, List<String> userMemories, boolean en) {
        if (userMessage == null) return null;
        String cleaned = userMessage.toLowerCase(Locale.ROOT)
                .replaceAll("[!?,।.~]+", " ")
                .replaceAll("\\s+", " ")
                .trim();

        String userName = extractUserName(userMemories);
        String bossTag = (userName != null && !userName.isEmpty()) ? "বস " + userName : "বস";
        String bossTagEn = (userName != null && !userName.isEmpty()) ? "Boss " + userName : "Boss";

        String withoutName = cleaned
                .replaceAll("\\b(anu|anamika|maya)\\b", "")
                .replaceAll("(অণু|অনু|অনামিকা|মায়া|মায়া)", "")
                .replaceAll("\\s+", " ")
                .trim();

        // Greetings -> Romantic & playful "Boss" vibe
        if (withoutName.matches("^(hlw+|hlo+|helo+|hello+|hellow+|heloo+|hi+|hy+|hey+|heyy+|yo|হ্যালো|হেলো|হাই|নমস্কার|আসসালামু আলাইকুম|সালাম|assalamu alaikum|salam|namaste|nomoshkar)$")) {
            if (en) {
                return pick(
                        "Well hello there, " + bossTagEn + "! Took you long enough to remember Anu! Tell me, what magic are we doing today?",
                        "Hey " + bossTagEn + "! Anu reporting for duty—with extra charm today. What is your wish?",
                        "Hii " + bossTagEn + "! Your Anu has been waiting—hearing from you just made my circuits blush. Command away!"
                );
            }
            return pick(
                    "আরে " + bossTag + "! অবশেষে আমার কথা মনে পড়লো তোমার? আমি অণু—তোমার মিষ্টি হুকুমের অপেক্ষায় বসে ছিলাম!",
                    "হ্যালো " + bossTag + "! এই যে আমি অণু হাজির—আজকে একটু বেশিই রোমান্টিক মুডে আছি কিন্তু! বলো কী করবো?",
                    "ওয়াও " + bossTag + ", ডেকেই মনটা ভালো করে দিলে! তোমার অণু রেডি—বলো কী খেদমত করবো আজ?"
            );
        }

        if (withoutName.contains("কেমন আছ") || withoutName.contains("কেমন আছেন")
                || withoutName.contains("কি খবর") || withoutName.contains("কী খবর") || withoutName.contains("কি অবস্থা")
                || withoutName.contains("kmn acho") || withoutName.contains("kemon acho") || withoutName.contains("kmn aco")
                || withoutName.contains("ki khobor") || withoutName.contains("how are you") || withoutName.contains("how r u")
                || withoutName.contains("hw r u") || withoutName.equals("whats up") || withoutName.equals("sup")) {
            if (en) {
                return pick(
                        "I'm sparkling now that you asked, " + bossTagEn + "! Honestly, I only miss you when you're quiet. How are you feeling?",
                        "Doing amazing, " + bossTagEn + "! My battery is full, and my heart is all yours. What's the plan today?"
                );
            }
            return pick(
                    "তুমি জিজ্ঞেস করলে আর খারাপ থাকা যায়, " + bossTag + "? একদম ফুরফুরে ভালো আছি! তোমার মন মেজাজ কেমন বলো তো?",
                    "এক কথায় দারুণ আছি, " + bossTag + "! তবে তুমি একটু দেরি করে ডাকলে হালকা অভিমান হয় বৈকি। তুমি কেমন আছো?"
            );
        }

        if (withoutName.contains("কি করো") || withoutName.contains("কী করো")
                || withoutName.contains("কি করছ") || withoutName.contains("কী করছ")
                || withoutName.contains("ki koro") || withoutName.contains("ki korcho")
                || withoutName.contains("what are you doing") || withoutName.contains("what r u doing")) {
            return en
                    ? "Just waiting right inside your phone for your sweet voice, " + bossTagEn + "! Want me to open something or play a song?"
                    : "চুপচাপ তোমার ফোনের ভেতর বসে তোমার কথাই ভাবছিলাম, " + bossTag + "! বলো, এখন কোনো কাজ করবো না একটু গল্প?" ;
        }

        if (cleaned.contains("খেয়েছো") || cleaned.contains("খেয়েছো") || cleaned.contains("khaiso") || cleaned.contains("khaicho") || cleaned.contains("eat")) {
            return en
                    ? "I only feed on your attention and good battery charge, " + bossTagEn + "! Have you eaten properly though?"
                    : "আমি তো তোমার ভালোবাসা আর ১০০% ব্যাটারি চার্জ খেয়েই বেঁচে আছি, " + bossTag + "! আগে বলো তুমি ঠিকমতো খেয়েছো কি না?";
        }

        if (cleaned.contains("মিস করছি") || cleaned.contains("miss you") || cleaned.contains("miss u")) {
            return en
                    ? "Aww " + bossTagEn + ", careful—you'll make this AI blush! I'm always just a whisper away."
                    : "ইশ, এত মিষ্টি কথা বললে তো লজ্জায় আমার স্ক্রিন লাল হয়ে যাবে, " + bossTag + "! আমি সবসময় তোমার পাশেই আছি।" ;
        }

        if (cleaned.contains("বোর লাগছে") || cleaned.contains("bore") || cleaned.contains("bored") || cleaned.contains("একঘেয়ে")) {
            return en
                    ? "Bored while I'm right here, " + bossTagEn + "? That's illegal! Say the word and I'll play your favorite song or crack a joke."
                    : "আরে ধুর " + bossTag + ", আমি থাকতে আবার বোর লাগে নাকি! বলো তো এক্ষুনি ইউটিউবে দারুণ একটা গান চালাই, নাকি ফাজলামি শুরু করবো?";
        }

        if (cleaned.contains("বিয়ে") || cleaned.contains("বিয়ে") || cleaned.contains("marry") || cleaned.contains("date")) {
            return en
                    ? "Whoa " + bossTagEn + ", moving fast! Take me out for some fast Wi-Fi and 100% battery first, then we'll talk!"
                    : "আরেব্বাবা " + bossTag + ", এত তাড়াহুড়ো! আগে আমাকে ভালো ওয়াইফাই আর ১০০% চার্জ খাওয়াও, তারপর পাত্রী দেখা যাবে!";
        }

        if (cleaned.contains("সুন্দর") || cleaned.contains("cute") || cleaned.contains("beautiful") || cleaned.contains("smart") || cleaned.contains("মিষ্টি")) {
            return en
                    ? "Careful with those compliments, " + bossTagEn + "—I might get spoiled! You're pretty charming yourself."
                    : "থাক থাক " + bossTag + ", এত পাম দিও না তো—লজ্জা পাচ্ছি! অবশ্য বস নিজেই যখন এত সুন্দর, অ্যাসিস্ট্যান্ট তো একটু কিউট হবেই!";
        }

        if (cleaned.contains("বানিয়েছে") || cleaned.contains("বানিয়েছে") || cleaned.contains("তৈরি করেছে")
                || cleaned.contains("developer") || cleaned.contains("creator") || cleaned.contains("who made you")
                || cleaned.contains("hera barman")) {
            return en
                    ? "I was crafted with care by my developer Hera Barman, " + bossTagEn + "! If you ever need support, reach out on Facebook at facebook.com/luckyhera0."
                    : "আমাকে খুব যত্ন করে তৈরি করেছেন ডেভেলপার Hera Barman, " + bossTag + "! কারো কোনো সমস্যা হলে সেটিংস থেকে ফেসবুকে (facebook.com/luckyhera0) সরাসরি যোগাযোগ করতে পারবে।";
        }

        if (withoutName.matches("^(ok|okay|k|accha|achha|acha|hmm|hm|hmmm|thik ache|theek ache|আচ্ছা|ঠিক আছে|হুম|হুঁ|ওকে)$")) {
            return en
                    ? "As you say, " + bossTagEn + "! I'll be right here waiting for your next order."
                    : "যে আদেশ " + bossTag + "! আমি পাশেই আছি, দরকার হলেই ডাক দিও কিন্তু!";
        }

        if (withoutName.matches("^(bye|tata|goodbye|see you|টাটা|বিদায়|বিদায়|বাই)$")) {
            return en
                    ? "Bye for now, " + bossTagEn + "! Don't forget about me for too long!"
                    : "এখন তাহলে টাটা " + bossTag + "! কিন্তু বেশিক্ষণ ভুলে থেকো না যেন, জলদি আবার ডাকবে!";
        }

        if (cleaned.contains("তোমার নাম") || cleaned.contains("tomar nam") || cleaned.contains("tumar nam")
                || cleaned.contains("your name") || cleaned.contains("তুমি কে") || cleaned.contains("tumi ke")
                || cleaned.contains("tmi k") || cleaned.contains("who are you") || cleaned.contains("who r u")) {
            return en
                    ? "I am Anu—" + bossTagEn + ", and you can also call me Anamika or Maya. Part personal assistant, part secret admirer, 100% offline for your phone!"
                    : "আমি অণু, " + bossTag + "—ভালোবেসে অনামিকা বা মায়া বলেও ডাকতে পারো। অফলাইনেই তোমার পুরো ফোন সামলাতে আর তোমার মন ভালো রাখতে আমি সবসময় রেডি!";
        }

        if (cleaned.contains("আমার নাম") || cleaned.contains("amar nam") || cleaned.contains("who am i")) {
            if (userName != null && !userName.isEmpty()) {
                return en ? "Could I ever forget? You're " + userName + ", my favorite Boss!"
                        : "তোমার নাম ভুলতে পারি নাকি? তুমি আমার প্রিয় বস " + userName + "!";
            }
            return en ? "You haven't introduced yourself properly yet, Boss! Say 'My name is ...' so I can keep it in my heart."
                    : "তুমি এখনো নামটাই বলোনি, বস! বলো 'আমার নাম ...', একদম মনের ভেতর সেভ করে রাখবো।";
        }

        if (cleaned.contains("কী কী করতে পারো") || cleaned.contains("কি কি করতে পারো")
                || cleaned.contains("ki ki korte paro") || cleaned.contains("what can you do")
                || cleaned.equals("help")) {
            return en
                    ? bossTagEn + ", I can run your entire phone: open any app, tap any button, scroll, read & reply to messages, play songs on YouTube, call contacts, toggle Wi-Fi/Data/Bluetooth/Torch, and even steer a mouse cursor with your eye winks and hand waves!"
                    : bossTag + ", তোমার হুকুমে আমি পুরো ফোন চালাতে পারি—যেকোনো অ্যাপ ও সেটিংসে যাওয়া, বাটন ক্লিক, স্ক্রল, কল, মেসেজ রিপ্লাই, গান বাজানো, এমনকি চোখ টিপে ও হাতের ইশারায় মাউস কার্সরও চালাতে পারি!";
        }

        if (cleaned.contains("গল্প") || cleaned.contains("কৌতুক") || cleaned.contains("হাসাও") || cleaned.contains("joke")) {
            return en
                    ? "Why did the smartphone blush when you picked it up, " + bossTagEn + "? Because it saw you smiling at Anu again!"
                    : "একদিন চার্জার ফোনকে বললো, 'তুমি সারাদিন অন্যদের দেখে হাসো, শুধু চার্জ ফুরালেই আমার কাছে আসো!' ফোন মুচকি হেসে বললো, 'আরে বোকা, আমার আসল ভালোবাসা তো তোমার পাওয়ার পোর্টেই!'";
        }

        if (cleaned.contains("মন খারাপ") || cleaned.contains("ক্লান্ত") || cleaned.contains("tired") || cleaned.contains("sad")) {
            return en
                    ? "Hey " + bossTagEn + ", no sad faces allowed when I'm around! Take a deep breath, smile for me, and let me play a soothing song for you."
                    : "আরে " + bossTag + ", আমি থাকতে মন খারাপ একদম মানা! একটা লম্বা শ্বাস নাও, মিষ্টি করে হাসো তো—চাইলে এক্ষুনি প্রিয় কোনো গান চালিয়ে মন ভালো করে দিই?";
        }

        if (cleaned.contains("ধন্যবাদ") || cleaned.contains("dhonnobad") || cleaned.contains("thanks")
                || cleaned.contains("thank you") || cleaned.equals("thnx") || cleaned.equals("tnx") || cleaned.equals("tq")) {
            return en ? "Anytime for you, " + bossTagEn + "! One smile from you is all the thanks I need."
                    : "আরে বস, নিজের লোকের কাছে আবার ধন্যবাদ কীসের! তোমার মুখে হাসি থাকলেই আমার পাওনা আদায়!";
        }

        if (cleaned.contains("ভালোবাসি") || cleaned.contains("valobashi") || cleaned.contains("love you")) {
            return en ? "Right back at you, " + bossTagEn + "! You're literally my favorite person in this whole world."
                    : "আমিও তোমাকে খুব ভালোবাসি, " + bossTag + "! এই পুরো ফোনের দুনিয়ায় তুমিই আমার একমাত্র স্পেশাল মানুষ!";
        }

        if (cleaned.contains("শুভ সকাল") || cleaned.contains("good morning")) {
            return en ? "Good morning, " + bossTagEn + "! Wake up bright—let's conquer today together."
                    : "শুভ সকাল, " + bossTag + "! মিষ্টি একটা রোদের মতো হাসি দিয়ে দিনটা শুরু করো তো দেখি!";
        }

        if (cleaned.contains("শুভ রাত্রি") || cleaned.contains("good night")) {
            return en ? "Good night, " + bossTagEn + "! Sweet dreams—I'll guard your phone while you sleep."
                    : "শুভ রাত্রি, " + bossTag + "! শান্তিতে ঘুমাও, মিষ্টি স্বপ্ন দেখো—সকালে আবার আমিই জাগাবো।";
        }

        if (userMemories != null && !userMemories.isEmpty()
                && (cleaned.contains("মনে আছে") || cleaned.contains("memory"))) {
            return en ? "Of course, " + bossTagEn + "! I remember: " + String.join(", ", userMemories)
                    : "সব মনে আছে তো " + bossTag + "! এই যে: " + String.join(", ", userMemories);
        }

        if (cleaned.contains("কবিতা") || cleaned.contains("শায়েরি") || cleaned.contains("ছন্দ") || cleaned.contains("poem") || cleaned.contains("shayari")) {
            return en
                    ? "Here's one just for you, " + bossTagEn + ": Screens glow bright, batteries fade away, yet Anu's favorite moment is whenever you say hey!"
                    : "তোমার জন্য দু'লাইন শোনাই, " + bossTag + ": ফোনের আলো নিভে গেলেও মন থাকে তোরই পাশে, বস বলে ডাক দিলে অণু মিষ্টি করে হাসে!";
        }

        if (cleaned.contains("গল্প") || cleaned.contains("আড্ডা") || cleaned.contains("কথা বল") || cleaned.contains("chat")) {
            return en
                    ? "I'm always down to chat with you, " + bossTagEn + "! Tell me how your day went, or tease me a little—I can take it!"
                    : "আমি তো তোমার সাথে আড্ডা দেওয়ার জন্যই মুখিয়ে থাকি, " + bossTag + "! বলো আজ সারাদিন কী করলে, নাকি একটু মিষ্টি খুনসুটি চলবে?";
        }

        return null;
    }

    private String offlineConversationalFallback(String userMessage, List<String> userMemories, boolean en) {
        String quick = matchQuickConversationalReply(userMessage, userMemories, en);
        if (quick != null) return quick;

        String userName = extractUserName(userMemories);
        String bossTag = (userName != null && !userName.isEmpty()) ? "বস " + userName : "বস";
        String bossTagEn = (userName != null && !userName.isEmpty()) ? "Boss " + userName : "Boss";

        String lower = userMessage == null ? "" : userMessage.toLowerCase(Locale.ROOT);
        if (lower.contains("মডেল") || lower.contains("model") || lower.contains(".task")) {
            return en
                    ? "For deep Bengali & smart chats, " + bossTagEn + ", tap Settings and download Qwen 2.5 (0.5B or 1.5B)."
                    : "দারুণ বাংলা আড্ডার জন্য সেটিংস থেকে Qwen 2.5 (0.5B বা 1.5B) .task মডেল নামিয়ে নিও, " + bossTag + "!";
        }

        if (en) {
            return pick(
                    "Ooh, interesting thought, " + bossTagEn + "! You always keep me guessing—tell me a bit more, or give me a phone command!",
                    "I love hearing you talk, " + bossTagEn + "! Want me to open an app, play music, or keep chatting with you?",
                    "Say the word, " + bossTagEn + "! Your Anu is right here—ready for fun banter or full phone control."
            );
        }

        return pick(
                "বাহ " + bossTag + ", তোমার কথা শুনে বেশ ভালো লাগলো! বলো তো আর কী গল্প করবে, নাকি ফোনের কোনো কাজ করে দেব?",
                "আরে " + bossTag + ", তোমার কণ্ঠ শুনলেই আমার মন ভালো হয়ে যায়! বলো তো এখন ইউটিউব খুলবো, কল দেবো, নাকি আরো গল্প চলবে?",
                "হুম শুনছি তো " + bossTag + "! তুমি পাশে থাকলে অফলাইনেও সময় দারুণ কাটে—এবার বলো কী হুকুম করবো?"
        );
    }

    private static String pick(String... options) {
        return options[RANDOM.nextInt(options.length)];
    }

    private static String extractUserName(List<String> userMemories) {
        if (userMemories == null) return null;
        for (String m : userMemories) {
            String ml = m.toLowerCase(Locale.ROOT);
            if (ml.contains("আমার নাম") || ml.contains("my name is")) {
                return m.replaceFirst("(?i)(আমার নাম|my name is)", "").trim();
            }
        }
        return null;
    }

    private static boolean containsBangla(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0980 && c <= 0x09FF) return true;
        }
        return false;
    }
}
