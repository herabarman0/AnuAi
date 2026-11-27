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

    private LlmInference llmInference;
    private boolean modelLoaded = false;
    private String activeModelName = "";
    private boolean romanticBossMode = true;

    public synchronized void init(Context context) {
        activeModelName = AnuSettingsPrefs.getActiveModelName(context);
        romanticBossMode = AnuSettingsPrefs.isRomanticBossMode(context);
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
                    .setMaxTokens(220)
                    .setMaxTopK(40)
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
                AnuSettingsPrefs.setActiveModelName(context, "Local .task Model");
                activeModelName = "Local .task Model";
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
        String quickReply = matchQuickConversationalReply(userMessage, userMemories, en);
        if (quickReply != null) {
            return quickReply;
        }

        if (modelLoaded && llmInference != null) {
            String normalized = normalizeChatInput(userMessage);
            boolean codeRequested = isCodeRequest(normalized);
            boolean hasBanglaScript = containsBangla(userMessage);
            boolean isTinyEnglishOnlyModel = activeModelName != null
                    && activeModelName.toLowerCase(Locale.ROOT).contains("smollm");

            StringBuilder prompt = new StringBuilder();
            prompt.append("You are Anu (Anamika / Maya), a witty, charming, playful, slightly romantic female personal assistant created by Hera Barman. ");
            prompt.append("Always address the user warmly as Boss. ");
            if (codeRequested) {
                prompt.append("Answer clearly and concisely.");
            } else {
                prompt.append("Reply directly to the user in 1 to 3 short, uplifting, playful plain-text sentences. ");
                prompt.append("Never write programming code, HTML, or scripts.");
            }

            if (isTinyEnglishOnlyModel && !hasBanglaScript) {
                prompt.append(" Reply in simple, charming English.\n");
            } else if (en) {
                prompt.append(" Reply naturally in charming English.\n");
            } else {
                prompt.append(" Reply naturally in sweet, playful Bengali (or simple English if needed).\n");
            }

            if (userMemories != null && !userMemories.isEmpty()) {
                prompt.append("Things remembered about Boss: ");
                int count = Math.min(3, userMemories.size());
                for (int i = 0; i < count; i++) {
                    if (i > 0) prompt.append("; ");
                    prompt.append(userMemories.get(i));
                }
                prompt.append("\n");
            }

            prompt.append("\n").append(normalized);

            String raw = generateWithLowTempSession(prompt.toString());
            String sanitized = sanitizeLlmOutput(raw, codeRequested);
            if (sanitized != null && !sanitized.isEmpty()) {
                return sanitized;
            }
        }

        return offlineConversationalFallback(userMessage, userMemories, en);
    }

    private String generateWithLowTempSession(String prompt) {
        try {
            LlmInferenceSession.LlmInferenceSessionOptions sessionOpts =
                    LlmInferenceSession.LlmInferenceSessionOptions.builder()
                            .setTopK(25)
                            .setTopP(0.85f)
                            .setTemperature(0.35f)
                            .build();
            try (LlmInferenceSession session = LlmInferenceSession.createFromOptions(llmInference, sessionOpts)) {
                session.addQueryChunk(prompt);
                return session.generateResponse();
            }
        } catch (Throwable ignored) {
            try {
                return llmInference.generateResponse(prompt);
            } catch (Throwable e2) {
                return null;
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
                    "ওয়াও " + bossTag + ", ডেকেই মনটা ভালো করে দিলে! তোমার অণু রেডি—বলো জানু—না না, বস! কী খেদমত করবো আজ?"
            );
        }

        if (withoutName.matches("^(kmn acho|kemon acho|kmn aco|kmn aso|ki khobor|ki obostha|how are you|hw r u|how r u|how do you do|whats up|what s up|sup|কেমন আছো|কেমন আছেন|কি খবর|কী খবর|কি অবস্থা)$")) {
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

        if (withoutName.matches("^(ki koro|ki korcho|ki krco|what are you doing|what r u doing|কি করো|কি করছো|কী করো|কী করছো)$")) {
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

        return null;
    }

    private String offlineConversationalFallback(String userMessage, List<String> userMemories, boolean en) {
        String quick = matchQuickConversationalReply(userMessage, userMemories, en);
        if (quick != null) return quick;

        String userName = extractUserName(userMemories);
        String bossTag = (userName != null && !userName.isEmpty()) ? "বস " + userName : "বস";
        String bossTagEn = (userName != null && !userName.isEmpty()) ? "Boss " + userName : "Boss";

        if (modelLoaded) {
            return en
                    ? "Say that again a little more clearly, " + bossTagEn + "? For rich Bengali & witty chats, Qwen 2.5 (0.5B or 1.5B) in Settings shines much brighter than 135M!"
                    : "কথাটা আরেকটু সহজ করে বলবে, " + bossTag + "? ছোট 135M মডেল বাংলায় একটু লজ্জা পায়—দারুণ আড্ডার জন্য সেটিংস থেকে Qwen 2.5 (0.5B বা 1.5B) নামিয়ে নিও!";
        }

        return en
                ? "I'm all ears, " + bossTagEn + "! Ask me to control your phone, steer with eye/hand mouse, or grab an offline .task model in Settings for endless chats."
                : "আমি একদম কান পেতে আছি, " + bossTag + "! ফোনের যেকোনো কাজের অর্ডার দাও—আর জমিয়ে আড্ডার জন্য সেটিংস থেকে একটা অফলাইন .task মডেল নিয়ে নিও!";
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
