package com.herabarman.anuai.ai.brain;

import android.content.Context;
import android.view.KeyEvent;
import com.herabarman.anuai.ai.llm.LocalLlmEngine;
import com.herabarman.anuai.ai.memory.SelfLearningEngine;
import com.herabarman.anuai.automation.accessibility.AnuAccessibilityService;
import com.herabarman.anuai.automation.system.DeviceActionHelper;
import com.herabarman.anuai.core.bus.AnuEventBus;
import com.herabarman.anuai.core.config.AnuSettingsPrefs;
import com.herabarman.anuai.core.hybrid.HybridControlManager;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AnuBrain {

    private final Context context;
    private final HybridControlManager controlManager;
    private final SelfLearningEngine memory;
    private final LocalLlmEngine llm;

    public AnuBrain(Context context) {
        this.context = context.getApplicationContext();
        this.controlManager = new HybridControlManager(this.context);
        this.memory = new SelfLearningEngine(this.context);
        this.llm = new LocalLlmEngine();
        Thread warmup = new Thread(() -> {
            try {
                Thread.sleep(600L);
            } catch (InterruptedException ignored) {}
            this.llm.init(this.context);
        }, "AnuLlmWarmup");
        warmup.setPriority(Thread.MIN_PRIORITY);
        warmup.start();
    }

    public enum IntentType {
        EMPTY,
        STOP_SPEECH,
        LANGUAGE_EN,
        LANGUAGE_BN,
        LANGUAGE_AUTO,
        REMEMBER_FACT,
        TEACH_SKILL_BN,
        TEACH_SKILL_EN,
        LEARNED_SKILL,
        MATH,
        VISION_MOUSE,
        DOUBLE_TAP,
        LONG_PRESS,
        SCROLL_OR_SWIPE,
        GO_HOME,
        GO_BACK,
        SCREENSHOT,
        LOCK_SCREEN,
        POWER_MENU,
        SPLIT_SCREEN,
        QUICK_SETTINGS,
        NOTIFICATIONS,
        RECENTS,
        MEDIA_PAUSE,
        MEDIA_NEXT,
        MEDIA_PREVIOUS,
        CLICK_SCREEN,
        READ_MESSAGES,
        REPLY_MESSAGE,
        TIME_QUERY,
        DATE_QUERY,
        DEVICE_STATUS,
        SET_ALARM,
        SET_TIMER,
        TOGGLE_WIFI,
        TOGGLE_HOTSPOT,
        TOGGLE_AIRPLANE,
        TOGGLE_DATA,
        TOGGLE_BLUETOOTH,
        TOGGLE_DARK_MODE,
        TOGGLE_LOCATION,
        TOGGLE_AUTO_ROTATE,
        TOGGLE_DND,
        ADJUST_BRIGHTNESS,
        TOGGLE_FLASHLIGHT,
        MUTE_VOLUME,
        ADJUST_VOLUME,
        CALL_CONTACT,
        PLAY_MEDIA,
        WHATSAPP_ACTION,
        SMS_ACTION,
        WEB_SEARCH,
        OPEN_APP,
        TYPE_ON_SCREEN,
        CHAT
    }

    public static final class ParsedIntent {
        public final IntentType type;
        public final String target;
        public final boolean flag;

        public ParsedIntent(IntentType type, String target, boolean flag) {
            this.type = type;
            this.target = target == null ? "" : target;
            this.flag = flag;
        }
    }

    private static final Pattern STRICT_CALL_PATTERN = Pattern.compile(
            "(?:^|[\\s,।?!.\\-])(?:কল|ফোন|রিং|ডায়াল|ডায়াল)\\s*(?:করো|করুন|করিস|কর|দাও|দিন|দে|লাগাও|লাগান|লাগা|করে\\s*(?:দাও|দিন|দে|দিও))(?=$|[\\s,।?!.\\-])"
                    + "|(?:^|\\s)(?:call|dial|redial)(?=$|\\s|[?!.,])"
                    + "|(?:^|\\s)ring\\s+(?!tone)[\\p{L}0-9]+"
                    + "|নম্বরে\\s+কল|নাম্বারে\\s+কল|শেষ\\s+কল|আবার\\s+কল|মিসড\\s+কল|last\\s+call|missed\\s+call|screen\\s+number|স্ক্রিনের\\s+নম্বর");

    private static final Pattern STRICT_TIME_QUERY_PATTERN = Pattern.compile(
            "^(?:এখন\\s+)?(?:সময়|সময়|time)(?:\\s+কত)?[?!।\\s]*$"
                    + "|কয়টা\\s+বাজে|কটা\\s+বাজে|এখন\\s+কয়টা|এখন\\s+কটা|সময়\\s+কত|সময়\\s+কত|কতটা\\s+বাজে"
                    + "|\\bwhat\\s+time\\b|\\bcurrent\\s+time\\b|\\btime\\s+now\\b|\\btell\\s+me\\s+the\\s+time\\b");

    private static final Pattern STRICT_DATE_QUERY_PATTERN = Pattern.compile(
            "^(?:আজকের\\s+|আজ\\s+)?(?:তারিখ|date)(?:\\s+কত)?[?!।\\s]*$"
                    + "|আজ\\s+কত\\s+তারিখ|তারিখ\\s+কত|কত\\s+তারিখ|আজ\\s+কি\\s+বার|আজ\\s+কী\\s+বার|কী\\s+বার\\s+আজ|কি\\s+বার\\s+আজ"
                    + "|\\bwhat\\s+date\\b|\\btoday'?s\\s+date\\b|\\bwhat\\s+day\\b|\\bwhat'?s\\s+the\\s+date\\b");

    private static final Pattern STRICT_HOME_PATTERN = Pattern.compile(
            "(?:^|[\\s,।?!.\\-])(?:go\\s+home|home\\s+screen|home|হোমে\\s+যাও|হোম\\s+স্ক্রিনে\\s+যাও|হোম\\s+স্ক্রিন|হোমে\\s+ফিরে\\s+যাও|হোমে\\s+যা|হোম\\s+বাটন|হোম)(?=$|[\\s,।?!.\\-])");

    private static final Pattern STRICT_BACK_PATTERN = Pattern.compile(
            "(?:^|[\\s,।?!.\\-])(?:go\\s+back|back|ব্যাক\\s+করো|ব্যাক\\s+কর|ব্যাক\\s+দাও|ব্যাক\\s+দে|ব্যাক\\s+যাও|ব্যাক|পেছনে\\s+যাও|পেছনে\\s+যা|পেছনে\\s+ফিরে\\s+যাও|আগের\\s+পেজে\\s+যাও|ফিরে\\s+যাও)(?=$|[\\s,।?!.\\-])");

    private static final Pattern STRICT_OPEN_APP_PATTERN = Pattern.compile(
            "^(?:open|launch|go\\s+to|navigate\\s+to)\\s+"
                    + "|(?:^|[\\s,।?!.\\-])(?:খোলো|খুলো|খুলে\\s+দাও|খুলে\\s+দিন|খুলে\\s+দে|ওপেন\\s+করো|ওপেন\\s+কর|ওপেন|চালু\\s+করো|চালু\\s+কর|ভেতরে\\s+যাও|ভেতরে\\s+ঢোকো|ঢোকো)(?=$|[\\s,।?!.\\-])"
                    + "|\\S+(?:-এ|এ|তে)\\s+(?:যাও|যান|ঢোকো)(?=$|[\\s,।?!.\\-])");

    private static final Pattern MEDIA_PLAY_VERB_PATTERN = Pattern.compile(
            "(?:^|[\\s,।?!.\\-])(?:বাজাও|বাজান|বাজা|শোনাও|শোনান|শোনা|শুনবো|দেখবো|দেখাও|দেখান|চালিয়ে\\s+দাও|চালিয়ে\\s+দাও|চালাও|চালান|চালু\\s+করো|চালু\\s+কর|প্লে\\s+করো|প্লে\\s+কর|সার্চ\\s+করো|সার্চ\\s+কর|খুঁজে\\s+দাও|খুঁজে\\s+দে)(?=$|[\\s,।?!.\\-])"
                    + "|\\b(?:play|watch|listen|search)\\b");

    private static final Pattern CLICK_VERB_PATTERN = Pattern.compile(
            "(?:^|[\\s,।?!.\\-])(?:ক্লিক(?:\\s+(?:করো|কর|দাও|দে))?|চাপ\\s+দাও|চাপ\\s+দে|চাপো|ট্যাপ(?:\\s+(?:করো|কর|দাও|দে))?|টাচ(?:\\s+(?:করো|কর))?|টিপ\\s+দাও|টিপ\\s+দে|টিপো|সিলেক্ট(?:\\s+(?:করো|কর))?|প্রথমটা|দ্বিতীয়টা|দ্বিতীয়টা|তৃতীয়টা|তৃতীয়টা)(?=$|[\\s,।?!.\\-])"
                    + "|(?:^|\\s)(?:click|tap|press|select)(?=$|\\s|[?!.,])");

    private static final Pattern TOGGLE_ACTION_VERB_PATTERN = Pattern.compile(
            "(?:^|[\\s,।?!.\\-])(?:অন|চালু|অফ|বন্ধ|বাড়াও|বাড়া|বাড়িয়ে|বাড়িয়ে|কমাও|কমা|কমিয়ে|কমিয়ে|জ্বালাও|জ্বালিয়ে|জ্বালিয়ে|নিভাও|নিভিয়ে|নিভিয়ে|দাও|দে|করো|কর)(?=$|[\\s,।?!.\\-])"
                    + "|\\b(?:on|off|enable|disable|toggle|turn|up|down|increase|decrease|raise|lower|high|low|max|min)\\b");

    public static boolean isNegatedCommand(String lower) {
        if (lower == null) return false;
        return lower.contains("করো না") || lower.contains("করোনা") || lower.contains("করিও না")
                || lower.contains("করিস না") || lower.contains("করবেন না") || lower.contains("করবে না")
                || lower.contains("করতে হবে না") || lower.contains("করার দরকার নেই") || lower.contains("করার দরকার নাই")
                || lower.contains("দিও না") || lower.contains("দিস না") || lower.contains("দেবেন না")
                || lower.contains("খুলো না") || lower.contains("খুলিও না") || lower.contains("খুলিস না")
                || lower.contains("খুলবেন না") || lower.contains("খুলবে না")
                || lower.contains("যাও না") || lower.contains("যাবে না") || lower.contains("যাস না") || lower.contains("যাবেন না")
                || lower.contains("চালাও না") || lower.contains("চালিও না") || lower.contains("চালাবে না")
                || lower.contains("বাজাও না") || lower.contains("বাজিও না") || lower.contains("বাজাবে না")
                || lower.contains("চাপো না") || lower.contains("সার্চ করো না") || lower.contains("খুঁজো না")
                || lower.contains("দরকার নেই") || lower.contains("দরকার নাই") || lower.contains("লাগবে না")
                || lower.contains("চাই না") || lower.contains("বন্ধ রাখো")
                || lower.matches(".*\\b(don'?t|do not|never|no need|won't)\\b.*");
    }

    public static boolean isPastOrHypotheticalNarration(String lower) {
        if (lower == null) return false;
        return lower.contains("করেছিলাম") || lower.contains("করেছিলে") || lower.contains("করেছি")
                || lower.contains("করেছে") || lower.contains("করেছিলেন") || lower.contains("করছিলাম")
                || lower.contains("করছিলে") || lower.contains("করছিল") || lower.contains("করছিলেন")
                || lower.contains("দিয়েছিলাম") || lower.contains("দিয়েছিলাম") || lower.contains("দিয়েছি")
                || lower.contains("দিয়েছি") || lower.contains("দিয়েছে") || lower.contains("দিয়েছে")
                || lower.contains("দিয়েছিল") || lower.contains("দিয়েছিল")
                || lower.contains("বলেছিলাম") || lower.contains("বলেছি") || lower.contains("বলেছে") || lower.contains("বলেছিল")
                || lower.contains("খুলেছিলাম") || lower.contains("খুলেছি") || lower.contains("খুলেছে") || lower.contains("খুলেছিল")
                || lower.contains("গিয়েছিলাম") || lower.contains("গিয়েছিলাম") || lower.contains("গেছিলাম")
                || lower.contains("গেছে") || lower.contains("গিয়েছিল") || lower.contains("গিয়েছিল")
                || lower.contains("দেখেছিলাম") || lower.contains("দেখেছি") || lower.contains("দেখেছে") || lower.contains("দেখেছিল")
                || lower.contains("শুনেছিলাম") || lower.contains("শুনেছি") || lower.contains("শুনেছে") || lower.contains("শুনেছিল")
                || lower.contains("ক্লিক করেছিলাম") || lower.contains("সার্চ করেছিলাম")
                || lower.contains("করলে কেমন") || lower.contains("করলে ভালো") || lower.contains("করলে কি")
                || lower.contains("গতকাল") || lower.contains("আগে একবার") || lower.contains("কালকে আমি")
                || lower.matches(".*\\b(called|had called|opened|played|searched|scrolled|yesterday|last night|used to|would have|if i)\\b.*");
    }

    public static boolean isInformationalQuestion(String lower) {
        if (lower == null) return false;
        return lower.contains("কিভাবে") || lower.contains("কীভাবে") || lower.contains("কেমনে")
                || lower.contains("কেন") || lower.contains("সম্পর্কে") || lower.contains("নিয়ে বল")
                || lower.contains("নিয়ে বল") || lower.contains("নিয়ে কিছু বল") || lower.contains("নিয়ে কিছু বল")
                || lower.contains("ব্যাপারে বল") || lower.contains("মানে কি") || lower.contains("মানে কী")
                || lower.contains("কাকে বলে") || lower.contains("পারো কি") || lower.contains("পারবে কি")
                || lower.contains("কি পারো") || lower.contains("কী পারো") || lower.contains("করতে পারো")
                || lower.contains("গাইতে পারো") || lower.contains("করতে পারিস")
                || lower.contains("করা যায়") || lower.contains("করা যায়") || lower.contains("হয় কিনা")
                || lower.contains("কি কাজ করে") || lower.contains("কী কাজ করে") || lower.contains("কেমন অ্যাপ")
                || lower.contains("পাসওয়ার্ড") || lower.contains("পাসওয়ার্ড")
                || lower.matches(".*\\b(how to|how do|how does|why|what is|what are|who is|can you|could you tell|do you know|tell me about|explain)\\b.*");
    }

    private static boolean hasOffWord(String lower) {
        return lower.matches(".*\\b(off|disable|stop)\\b.*")
                || lower.contains("বন্ধ") || lower.contains("অফ")
                || lower.contains("নিভা") || lower.contains("নিভি");
    }

    private static boolean hasDownWord(String lower) {
        return lower.matches(".*\\b(down|decrease|lower|min)\\b.*")
                || lower.contains("কমা") || lower.contains("কমিয়ে") || lower.contains("কমিয়ে") || lower.contains("কম ");
    }

    private static boolean isInvalidTargetToken(String target) {
        if (target == null) return true;
        String t = target.toLowerCase(Locale.ROOT).trim();
        if (t.isEmpty()) return true;
        return t.equals("আমাকে") || t.equals("তোমাকে") || t.equals("নিজেকে") || t.equals("কাউকে")
                || t.equals("কাকে") || t.equals("কেউ") || t.equals("একজনকে") || t.equals("একটা") || t.equals("একটু")
                || t.equals("কিছু") || t.equals("কোনো") || t.equals("তুমি") || t.equals("আমি")
                || t.equals("ওকে") || t.equals("তাকে") || t.equals("প্লিজ") || t.equals("দয়া করে")
                || t.equals("দয়া করে") || t.equals("me") || t.equals("you") || t.equals("myself")
                || t.equals("yourself") || t.equals("someone") || t.equals("anyone")
                || t.equals("something") || t.equals("anything") || t.equals("please");
    }

    private static boolean containsScrollIntent(String lower) {
        return lower.contains("স্ক্রল") || lower.matches(".*\\b(scroll|swipe|page down|page up)\\b.*")
                || lower.contains("সোয়াইপ") || lower.contains("সোয়াপ")
                || lower.contains("সরাও") || lower.contains("সরা")
                || lower.contains("নিচে নাম") || lower.contains("নিচের দিকে নাম")
                || lower.contains("নিচে যা") || lower.contains("নিচের দিকে যা")
                || lower.contains("নিচে দেখ") || lower.contains("নিচের দিকে দেখ")
                || lower.contains("একটু নিচে") || lower.contains("আরও নিচে")
                || lower.contains("উপরে ওঠ") || lower.contains("উপরে উঠ")
                || lower.contains("উপরে যা") || lower.contains("উপরের দিকে যা")
                || lower.contains("উপরে দেখ") || lower.contains("উপরের দিকে দেখ")
                || lower.contains("একটু উপরে") || lower.contains("আরও উপরে");
    }

    public static ParsedIntent analyzeIntent(String input) {
        if (input == null || input.trim().isEmpty()) {
            return new ParsedIntent(IntentType.EMPTY, "", false);
        }
        String trimmed = input.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);

        if (isStopSpeechCommand(trimmed)) {
            return new ParsedIntent(IntentType.STOP_SPEECH, "", false);
        }

        if (lower.contains("speak in english") || lower.contains("switch to english") || lower.contains("ইংরেজিতে কথা বলো")) {
            return new ParsedIntent(IntentType.LANGUAGE_EN, "", false);
        }
        if (lower.contains("speak in bengali") || lower.contains("speak in bangla")
                || lower.contains("বাংলায় কথা বলো") || lower.contains("বাংলায় কথা বলো")) {
            return new ParsedIntent(IntentType.LANGUAGE_BN, "", false);
        }
        if (lower.contains("bilingual") || lower.contains("both language")
                || lower.contains("দুই ভাষায়") || lower.contains("দুই ভাষায়")) {
            return new ParsedIntent(IntentType.LANGUAGE_AUTO, "", false);
        }

        if (lower.startsWith("মনে রাখো") || lower.startsWith("remember that") || lower.startsWith("remember ")
                || lower.startsWith("আমার নাম ") || lower.startsWith("my name is ")) {
            String fact = (lower.startsWith("আমার নাম ") || lower.startsWith("my name is "))
                    ? trimmed
                    : trimmed.replaceFirst("(?i)(মনে রাখো|remember that|remember)", "").trim();
            return new ParsedIntent(IntentType.REMEMBER_FACT, fact, false);
        }

        if ((lower.startsWith("যখন বলবো") || lower.startsWith("শিখে রাখো")) && lower.contains("তখন")) {
            return new ParsedIntent(IntentType.TEACH_SKILL_BN, trimmed, false);
        }
        if ((lower.startsWith("when i say") || lower.startsWith("if i say")) && lower.contains(" then ")) {
            return new ParsedIntent(IntentType.TEACH_SKILL_EN, trimmed, false);
        }

        boolean negated = isNegatedCommand(lower);
        boolean pastOrHypo = isPastOrHypotheticalNarration(lower);
        boolean question = isInformationalQuestion(lower);
        boolean actionable = !negated && !pastOrHypo && !question;

        if (!question && !pastOrHypo && (lower.contains("মাউস") || lower.contains("কার্সর")
                || lower.contains("চোখের ইশারা") || lower.contains("চোখের কন্ট্রোল")
                || lower.contains("হাতের ইশারা") || lower.contains("হাতের কন্ট্রোল")
                || lower.matches(".*\\b(mouse|cursor|eye control|hand control|hand gesture|vision control)\\b.*"))) {
            return new ParsedIntent(IntentType.VISION_MOUSE, "", !hasOffWord(lower));
        }

        if (actionable && (lower.contains("double click") || lower.contains("double tap")
                || lower.contains("ডাবল ক্লিক") || lower.contains("ডাবল ট্যাপ"))) {
            return new ParsedIntent(IntentType.DOUBLE_TAP, "", false);
        }

        if (actionable && (lower.contains("long press") || lower.contains("লং প্রেস")
                || lower.contains("চাপ দিয়ে ধরো") || lower.contains("চাপ দিয়ে ধরো"))) {
            return new ParsedIntent(IntentType.LONG_PRESS, "", false);
        }

        // স্ক্রিন নেভিগেশন ও অ্যাক্সেসিবিলিটি (অ্যাপ ওপেন ও মিডিয়া সার্চের আগেই চেক করতে হবে!)
        if (actionable && containsScrollIntent(lower)) {
            if (lower.contains("ডানে") || lower.contains("swipe left")) {
                return new ParsedIntent(IntentType.SCROLL_OR_SWIPE, "LEFT", false);
            }
            if (lower.contains("বামে") || lower.contains("swipe right")) {
                return new ParsedIntent(IntentType.SCROLL_OR_SWIPE, "RIGHT", false);
            }
            boolean up = lower.matches(".*\\bup\\b.*") || lower.contains("উপর")
                    || lower.contains("ওঠ") || lower.contains("উঠ");
            return new ParsedIntent(IntentType.SCROLL_OR_SWIPE, up ? "UP" : "DOWN", !up);
        }

        if (actionable && !CLICK_VERB_PATTERN.matcher(lower).find() && STRICT_HOME_PATTERN.matcher(lower).find()) {
            return new ParsedIntent(IntentType.GO_HOME, "", false);
        }

        if (actionable && STRICT_BACK_PATTERN.matcher(lower).find()) {
            return new ParsedIntent(IntentType.GO_BACK, "", false);
        }

        if (actionable && (lower.contains("screenshot") || lower.contains("স্ক্রিনশট"))) {
            return new ParsedIntent(IntentType.SCREENSHOT, "", false);
        }
        if (actionable && (lower.contains("lock screen") || lower.contains("lock phone")
                || lower.contains("স্ক্রিন লক") || lower.contains("ফোন লক"))) {
            return new ParsedIntent(IntentType.LOCK_SCREEN, "", false);
        }
        if (actionable && (lower.contains("power menu") || lower.contains("পাওয়ার মেনু") || lower.contains("পাওয়ার মেনু"))) {
            return new ParsedIntent(IntentType.POWER_MENU, "", false);
        }
        if (actionable && (lower.contains("split screen") || lower.contains("স্প্লিট স্ক্রিন"))) {
            return new ParsedIntent(IntentType.SPLIT_SCREEN, "", false);
        }
        if (actionable && (lower.contains("quick settings") || lower.contains("কুইক সেটিংস"))) {
            return new ParsedIntent(IntentType.QUICK_SETTINGS, "", false);
        }
        if (actionable && (lower.matches(".*\\bnotifications?\\b.*") || lower.contains("নোটিফিকেশন"))
                && !lower.contains("পড়") && !lower.contains("read")) {
            return new ParsedIntent(IntentType.NOTIFICATIONS, "", false);
        }
        if (actionable && (lower.matches(".*\\brecent(\\s+apps)?\\b.*") || lower.contains("রিসেন্ট"))) {
            return new ParsedIntent(IntentType.RECENTS, "", false);
        }

        // মিডিয়া ট্রান্সপোর্ট (থামাও / পরের / আগের)
        if (actionable && (lower.contains("গান") || lower.contains("মিউজিক") || lower.contains("ভিডিও")
                || lower.matches(".*\\b(song|music|video)\\b.*"))) {
            if (lower.contains("থামাও") || lower.contains("পজ") || lower.matches(".*\\b(pause|stop)\\b.*")) {
                return new ParsedIntent(IntentType.MEDIA_PAUSE, "", false);
            }
            if (lower.contains("পরের") || lower.matches(".*\\bnext\\b.*")) {
                return new ParsedIntent(IntentType.MEDIA_NEXT, "", false);
            }
            if (lower.contains("আগের") || lower.matches(".*\\bprevious\\b.*")) {
                return new ParsedIntent(IntentType.MEDIA_PREVIOUS, "", false);
            }
        }

        // স্ক্রিনে বাটন / অর্ডিনাল আইটেম ক্লিক (মিডিয়া ও অ্যাপ ওপেনের আগে!)
        if (actionable && CLICK_VERB_PATTERN.matcher(lower).find()) {
            String target;
            if (lower.contains("প্রথম") || lower.matches(".*\\b(first|1st)\\b.*")) {
                target = "প্রথম";
            } else if (lower.contains("দ্বিতীয়") || lower.contains("দ্বিতীয়") || lower.matches(".*\\b(second|2nd)\\b.*")) {
                target = "দ্বিতীয়";
            } else if (lower.contains("তৃতীয়") || lower.contains("তৃতীয়") || lower.matches(".*\\b(third|3rd)\\b.*")) {
                target = "তৃতীয়";
            } else {
                target = trimmed.replaceAll(
                        "(?i)(ইউটিউবে|ইউটিউবের|ফেসবুকে|ফেসবুকের|স্ক্রিনে|বাটনে|বাটন|বোতামে|বোতাম|লেখায়|লেখা|অপশনে|অপশন|আইটেম|ভিডিওটা|ভিডিওতে|ভিডিও|ক্লিক করো|ক্লিক কর|ক্লিক|click|চাপ দাও|চাপ দে|চাপো|ট্যাপ করো|ট্যাপ কর|ট্যাপ|টাচ করো|টাচ কর|টাচ|টিপ দাও|টিপ দে|টিপো|সিলেক্ট করো|সিলেক্ট কর|সিলেক্ট|tap|press|select|button|টা)",
                        "").trim();
            }
            return new ParsedIntent(IntentType.CLICK_SCREEN, target, false);
        }

        // মেসেজ পড়া ও রিপ্লাই
        if (!negated && !pastOrHypo && (lower.contains("মেসেজ পড়") || lower.contains("মেসেজ পড়")
                || lower.contains("কে মেসেজ") || lower.contains("read message")
                || lower.contains("check message") || lower.contains("read screen")
                || lower.contains("স্ক্রিন পড়") || lower.contains("স্ক্রিন পড়"))) {
            return new ParsedIntent(IntentType.READ_MESSAGES, "", false);
        }
        if (actionable && (lower.contains("রিপ্লাই দাও") || lower.contains("রিপ্লাই দে")
                || lower.contains("রিপ্লাই করো") || lower.contains("রিপ্লাই কর")
                || lower.contains("রিপ্লাই লিখ") || lower.contains("রিপ্লাই পাঠা")
                || lower.matches(".*\\b(send reply|reply to|reply)\\b.*"))) {
            return new ParsedIntent(IntentType.REPLY_MESSAGE, trimmed, false);
        }

        // সময়, তারিখ ও ডিভাইস স্ট্যাটাস
        if (STRICT_TIME_QUERY_PATTERN.matcher(lower).find()) {
            return new ParsedIntent(IntentType.TIME_QUERY, "", false);
        }
        if (STRICT_DATE_QUERY_PATTERN.matcher(lower).find()) {
            return new ParsedIntent(IntentType.DATE_QUERY, "", false);
        }
        if (!negated && (lower.matches(".*\\b(battery|ram|storage)\\b.*") || lower.contains("ব্যাটারি")
                || lower.contains("চার্জ") || lower.contains("র‍্যাম") || lower.contains("স্টোরেজ"))) {
            return new ParsedIntent(IntentType.DEVICE_STATUS, "", false);
        }

        // অ্যালার্ম ও টাইমার
        if (actionable && (lower.matches(".*\\balarm\\b.*") || lower.contains("অ্যালার্ম") || lower.contains("এলার্ম"))) {
            return new ParsedIntent(IntentType.SET_ALARM, trimmed, false);
        }
        if (actionable && (lower.matches(".*\\btimer\\b.*") || lower.contains("টাইমার"))) {
            return new ParsedIntent(IntentType.SET_TIMER, trimmed, false);
        }

        // সিস্টেম টগল (অবশ্যই প্রশ্ন/অতীত/নিষেধ ছাড়া)
        if (actionable) {
            boolean off = hasOffWord(lower);
            boolean hasActionVerb = TOGGLE_ACTION_VERB_PATTERN.matcher(lower).find();

            if (lower.contains("wifi") || lower.contains("wi-fi") || lower.contains("ওয়াইফাই") || lower.contains("ওয়াইফাই")) {
                if (hasActionVerb || lower.matches("^(?:wifi|wi-fi|ওয়াইফাই|ওয়াইফাই)$")) {
                    return new ParsedIntent(IntentType.TOGGLE_WIFI, "", !off);
                }
            }
            if (lower.matches(".*\\bhotspot\\b.*") || lower.contains("হটস্পট")) {
                if (hasActionVerb || lower.matches("^(?:hotspot|হটস্পট)$")) {
                    return new ParsedIntent(IntentType.TOGGLE_HOTSPOT, "", !off);
                }
            }
            if (lower.matches(".*\\b(airplane|flight mode)\\b.*") || lower.contains("এয়ারপ্লেন") || lower.contains("ফ্লাইট মোড")) {
                return new ParsedIntent(IntentType.TOGGLE_AIRPLANE, "", !off);
            }
            if ((lower.contains("mobile data") || lower.matches(".*\\bdata\\b.*")
                    || lower.contains("ডাটা") || lower.contains("ইন্টারনেট")) && hasActionVerb
                    && !lower.contains("সার্চ") && !lower.contains("search")) {
                return new ParsedIntent(IntentType.TOGGLE_DATA, "", !off);
            }
            if (lower.matches(".*\\bbluetooth\\b.*") || lower.contains("ব্লুটুথ")) {
                if (hasActionVerb || lower.matches("^(?:bluetooth|ব্লুটুথ)$")) {
                    return new ParsedIntent(IntentType.TOGGLE_BLUETOOTH, "", !off);
                }
            }
            if (lower.contains("dark mode") || lower.contains("dark theme") || lower.contains("ডার্ক মোড")) {
                return new ParsedIntent(IntentType.TOGGLE_DARK_MODE, "", !off);
            }
            if (lower.matches(".*\\b(location|gps)\\b.*") || lower.contains("লোকেশন")) {
                if (hasActionVerb || lower.matches("^(?:location|gps|লোকেশন)$")) {
                    return new ParsedIntent(IntentType.TOGGLE_LOCATION, "", !off);
                }
            }
            if (lower.contains("auto rotate") || lower.contains("auto-rotate") || lower.contains("অটো রোটেট")
                    || lower.contains("স্ক্রিন ঘুরাও") || lower.contains("স্ক্রিন ঘোরাও")
                    || (lower.contains("রোটেট") && hasActionVerb)) {
                return new ParsedIntent(IntentType.TOGGLE_AUTO_ROTATE, "", !off);
            }
            if (lower.contains("do not disturb") || lower.matches(".*\\bdnd\\b.*") || lower.contains("ডু নট ডিস্টার্ব")) {
                return new ParsedIntent(IntentType.TOGGLE_DND, "", !off);
            }
            if (lower.matches(".*\\bbrightness\\b.*") || lower.contains("ব্রাইটনেস") || lower.contains("স্ক্রিনের আলো")) {
                if (hasActionVerb) {
                    return new ParsedIntent(IntentType.ADJUST_BRIGHTNESS, "", !hasDownWord(lower));
                }
            }
            if (lower.matches(".*\\b(flashlight|torch|flash)\\b.*")
                    || lower.contains("ফ্ল্যাশ") || lower.contains("টর্চ")
                    || ((lower.contains("লাইট") || lower.contains("বাতি")) && hasActionVerb)) {
                return new ParsedIntent(IntentType.TOGGLE_FLASHLIGHT, "", !off);
            }
            if (lower.matches(".*\\bunmute\\b.*") || lower.contains("আনমিউট")) {
                return new ParsedIntent(IntentType.MUTE_VOLUME, "", false);
            }
            if (lower.matches(".*\\bmute\\b.*") || lower.contains("মিউট")) {
                return new ParsedIntent(IntentType.MUTE_VOLUME, "", true);
            }
            if ((lower.matches(".*\\b(volume|sound)\\b.*") || lower.contains("সাউন্ড")
                    || lower.contains("আওয়াজ") || lower.contains("ভলিউম")) && hasActionVerb) {
                return new ParsedIntent(IntentType.ADJUST_VOLUME, "", !hasDownWord(lower));
            }
        }

        // স্মার্ট ফোন কল (কঠোর ইমপারেটিভ নিয়ম + অর্থ যাচাই)
        if (actionable && STRICT_CALL_PATTERN.matcher(lower).find()) {
            String target = trimmed.replaceAll(
                    "(?i)(নম্বরে|নাম্বারে|ফোনে|খুঁজে|কল করে দাও|কল করে দিন|কল করে দে|কল করে দিও|কল করো|কল করুন|কল করিস|কল কর|কল দাও|কল দিন|কল দে|কল লাগাও|কল লাগান|রিং করো|রিং কর|রিং দাও|ফোন করে দাও|ফোন করে দে|ফোন করো|ফোন কর|ফোন দাও|ফোন দিন|ফোন দে|ফোন লাগাও|ডায়াল করো|ডায়াল করো|ডায়াল কর|ডায়াল কর|ডায়াল|ডায়াল|\\bcall\\b|\\bdial\\b|\\bring\\b)",
                    " ");
            target = target.replaceAll("(?i)(?:^|\\s)(একটু|একটা|প্লিজ|দয়া করে|দয়া করে|আমার)(?=$|\\s)", " ")
                    .replaceAll("\\s+", " ").trim();

            boolean specialCallLog = lower.contains("শেষ কল") || lower.contains("আবার কল")
                    || lower.contains("redial") || lower.contains("last call")
                    || lower.contains("মিসড কল") || lower.contains("missed")
                    || lower.contains("স্ক্রিনের নম্বর") || lower.contains("screen number");

            if (!specialCallLog) {
                if (isInvalidTargetToken(target)) {
                    target = "";
                } else {
                    if (target.endsWith("-কে")) {
                        target = target.substring(0, target.length() - 3).trim();
                    } else if (target.endsWith(" কে")) {
                        target = target.substring(0, target.length() - 3).trim();
                    } else if (target.endsWith("কে") && target.length() > 3) {
                        target = target.substring(0, target.length() - 2).trim();
                    }
                    if (target.endsWith("-")) {
                        target = target.substring(0, target.length() - 1).trim();
                    }
                    if (isInvalidTargetToken(target)) {
                        target = "";
                    }
                }
            }
            return new ParsedIntent(IntentType.CALL_CONTACT, target, false);
        }

        // স্মার্ট ইউটিউব / গান / ভিডিও (শুধু ইউটিউব খুলতে বললে সার্চ করবে না!)
        if (actionable && (lower.contains("ইউটিউব") || lower.matches(".*\\byoutube\\b.*")
                || lower.contains("গান") || lower.contains("মিউজিক") || lower.contains("ভিডিও")
                || lower.contains("নাটক") || lower.contains("গজল")
                || lower.matches(".*\\b(song|music|video)\\b.*")
                || lower.startsWith("play ") || lower.startsWith("watch "))) {
            boolean mentionsYoutube = lower.contains("ইউটিউব") || lower.matches(".*\\byoutube\\b.*");
            boolean hasPlayVerb = MEDIA_PLAY_VERB_PATTERN.matcher(lower).find();
            boolean hasOpenOnlyVerb = lower.contains("খোলো") || lower.contains("খুলো")
                    || lower.contains("খুলে দাও") || lower.contains("খুলে দে") || lower.contains("খুলে দিন")
                    || lower.contains("ওপেন") || lower.contains("যাও")
                    || lower.matches(".*\\b(open|launch|go to)\\b.*");

            String cleanedMediaQuery = trimmed.replaceAll(
                    "(?i)(ইউটিউবের|ইউটিউবে|ইউটিউব|গানটি|গানটা|গান|মিউজিক|ভিডিওটি|ভিডিওটা|ভিডিও|একটা|একটু|ভালো|যেকোনো|দেখে|খুঁজে|খুলে দাও|খুলে দিন|খুলে দে|খোলো|খুলো|ওপেন করো|ওপেন কর|ওপেন|ভেতরে যাও|যাও|দাও|দিন|দে|চালিয়ে|চালিয়ে|চালু করো|চালু কর|চালাও|চালান|বাজাও|বাজান|বাজা|শোনাও|শোনান|শোনা|দেখাও|দেখান|সার্চ করো|সার্চ কর|প্লে করো|প্লে কর|on youtube|in youtube|youtube|open|launch|go to|play|watch|listen to|listen|search for|search|song|music|video)",
                    "").replaceAll("\\s+", " ").trim();
            if (cleanedMediaQuery.endsWith(" এ") || cleanedMediaQuery.endsWith(" তে")) {
                cleanedMediaQuery = cleanedMediaQuery.substring(0, cleanedMediaQuery.length() - 2).trim();
            }

            if (mentionsYoutube && (hasOpenOnlyVerb || (!hasPlayVerb && cleanedMediaQuery.isEmpty()))
                    && cleanedMediaQuery.isEmpty()) {
                return new ParsedIntent(IntentType.OPEN_APP, "youtube", false);
            }

            if (hasPlayVerb || (!mentionsYoutube && !cleanedMediaQuery.isEmpty() && !isInvalidTargetToken(cleanedMediaQuery))) {
                if (mentionsYoutube && cleanedMediaQuery.isEmpty() && (lower.contains("চালু") || lower.contains("চালাও"))) {
                    return new ParsedIntent(IntentType.OPEN_APP, "youtube", false);
                }
                if (isInvalidTargetToken(cleanedMediaQuery)) {
                    cleanedMediaQuery = "";
                }
                return new ParsedIntent(IntentType.PLAY_MEDIA, cleanedMediaQuery, false);
            }
        }

        // হোয়াটসঅ্যাপ ও এসএমএস
        if (actionable && (lower.matches(".*\\bwhatsapp\\b.*") || lower.contains("হোয়াটসঅ্যাপ") || lower.contains("হোয়াটসঅ্যাপ"))) {
            String msg = trimmed.replaceAll(
                    "(?i)(whatsapp|হোয়াটসঅ্যাপে|হোয়াটসঅ্যাপে|হোয়াটসঅ্যাপ|হোয়াটসঅ্যাপ|মেসেজ|পাঠাও|পাঠা|লেখো|লেখ|খোলো|খুলো|খুলে দে|খুলে দাও|খুল|ওপেন|send|message|open)",
                    "").trim();
            if (isInvalidTargetToken(msg)) msg = "";
            return new ParsedIntent(IntentType.WHATSAPP_ACTION, msg, false);
        }
        if (actionable && (lower.matches(".*\\bsms\\b.*") || lower.contains("এসএমএস"))) {
            String msg = trimmed.replaceAll("(?i)(\\bsms\\b|এসএমএস|পাঠাও|পাঠা|লেখো|লেখ|send)", "").trim();
            return new ParsedIntent(IntentType.SMS_ACTION, msg, false);
        }

        // গুগল / ওয়েব সার্চ
        if (actionable && (lower.contains("গুগলে সার্চ") || lower.contains("গুগল সার্চ")
                || lower.contains("সার্চ করো") || lower.contains("সার্চ কর")
                || lower.contains("খুঁজে দাও") || lower.contains("খুঁজে দে")
                || lower.startsWith("search ") || lower.startsWith("google "))) {
            String q = trimmed.replaceAll(
                    "(?i)(\\bgoogle\\b|\\bsearch for\\b|\\bsearch\\b|গুগলে সার্চ করো|গুগলে সার্চ কর|গুগলে সার্চ|গুগল সার্চ|গুগলে|সার্চ করো|সার্চ কর|সার্চ|খুঁজে দাও|খুঁজে দে|করে দাও|করে দে)",
                    "").trim();
            return new ParsedIntent(IntentType.WEB_SEARCH, q, false);
        }

        // অ্যাপ খোলা / যেকোনো জায়গায় যাওয়া
        if (actionable && STRICT_OPEN_APP_PATTERN.matcher(lower).find()) {
            String dest = trimmed.replaceAll(
                    "(?i)(\\bnavigate to\\b|\\bgo to\\b|\\bopen\\b|\\blaunch\\b|\\bapp\\b|একটু|প্লিজ|দয়া করে|দয়া করে|আমাকে|অ্যাপটি|অ্যাপটা|অ্যাপ|খোলো|খুলো|খুলে দাও|খুলে দিন|খুলে দে|খুল|খোল|ওপেন করো|ওপেন কর|ওপেন|চালু করো|চালু কর|অন করো|অন কর|স্টার্ট করো|স্টার্ট কর|ভেতরে যাও|ভেতরে ঢোকো|-এ যাও|এ যাও|তে যাও|যাও|যান|ঢোকো)",
                    "").replaceAll("\\s+", " ").trim();
            if (dest.endsWith(" এ") || dest.endsWith(" তে")) {
                dest = dest.substring(0, dest.length() - 2).trim();
            } else if (dest.endsWith("-এ")) {
                dest = dest.substring(0, dest.length() - 2).trim();
            }
            if (isInvalidTargetToken(dest)) dest = "";
            return new ParsedIntent(IntentType.OPEN_APP, dest, false);
        }

        // স্ক্রিনে টাইপ করা
        if (actionable && (lower.startsWith("type ") || lower.startsWith("লেখো ")
                || lower.startsWith("লেখ ") || lower.startsWith("টাইপ করো "))) {
            String text = trimmed.replaceFirst("(?i)(type|টাইপ করো|লেখো|লেখ)", "").trim();
            return new ParsedIntent(IntentType.TYPE_ON_SCREEN, text, false);
        }

        return new ParsedIntent(IntentType.CHAT, trimmed, false);
    }

    public static boolean isDirectDeviceControlCommand(String input) {
        if (input == null || input.trim().isEmpty()) return false;
        ParsedIntent parsed = analyzeIntent(input);
        switch (parsed.type) {
            case STOP_SPEECH:
            case SCROLL_OR_SWIPE:
            case GO_HOME:
            case GO_BACK:
            case SCREENSHOT:
            case LOCK_SCREEN:
            case POWER_MENU:
            case SPLIT_SCREEN:
            case QUICK_SETTINGS:
            case RECENTS:
            case CLICK_SCREEN:
            case MEDIA_PAUSE:
            case MEDIA_NEXT:
            case MEDIA_PREVIOUS:
            case TOGGLE_WIFI:
            case TOGGLE_HOTSPOT:
            case TOGGLE_AIRPLANE:
            case TOGGLE_DATA:
            case TOGGLE_BLUETOOTH:
            case TOGGLE_DARK_MODE:
            case TOGGLE_LOCATION:
            case TOGGLE_AUTO_ROTATE:
            case TOGGLE_DND:
            case ADJUST_BRIGHTNESS:
            case TOGGLE_FLASHLIGHT:
            case MUTE_VOLUME:
            case ADJUST_VOLUME:
            case VISION_MOUSE:
            case DOUBLE_TAP:
            case LONG_PRESS:
                return true;
            default:
                return false;
        }
    }

    public String processInput(String input) {
        boolean en = AnuSettingsPrefs.shouldReplyInEnglish(context, input);
        if (input == null || input.trim().isEmpty()) {
            return en ? "Yes Boss, I'm listening!" : "হ্যাঁ বস, বলো—আমি শুনছি!";
        }

        String trimmed = input.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        ParsedIntent intent = analyzeIntent(trimmed);
        String reply = null;

        // আগে শেখানো শর্টকাট কমান্ড (প্রয়োজনে স্ক্রল/স্টপের বাইরে)
        if (intent.type != IntentType.STOP_SPEECH
                && intent.type != IntentType.LANGUAGE_EN
                && intent.type != IntentType.LANGUAGE_BN
                && intent.type != IntentType.LANGUAGE_AUTO
                && intent.type != IntentType.REMEMBER_FACT
                && intent.type != IntentType.TEACH_SKILL_BN
                && intent.type != IntentType.TEACH_SKILL_EN) {
            String[] skill = memory.findLearnedSkill(lower);
            if (skill != null) {
                executeScript(skill[0], en);
                reply = skill[1];
                memory.logInteraction(trimmed, reply);
                return reply;
            }
            String mathReply = tryEvaluateMath(trimmed, en);
            if (mathReply != null) {
                memory.logInteraction(trimmed, mathReply);
                return mathReply;
            }
        }

        switch (intent.type) {
            case EMPTY:
                return en ? "Yes Boss, I'm listening!" : "হ্যাঁ বস, বলো—আমি শুনছি!";
            case STOP_SPEECH:
                AnuEventBus.postStopSpeakingRequested();
                reply = en ? "Quiet now, Boss." : "ঠিক আছে বস, চুপ করলাম 🤫";
                break;
            case LANGUAGE_EN:
                AnuSettingsPrefs.setLanguageMode(context, AnuSettingsPrefs.LANG_EN);
                AnuEventBus.postSettingsUpdated();
                reply = "Switched to English. How can I help you?";
                break;
            case LANGUAGE_BN:
                AnuSettingsPrefs.setLanguageMode(context, AnuSettingsPrefs.LANG_BN);
                AnuEventBus.postSettingsUpdated();
                reply = "ঠিক আছে, এখন থেকে বাংলায় কথা বলবো।";
                break;
            case LANGUAGE_AUTO:
                AnuSettingsPrefs.setLanguageMode(context, AnuSettingsPrefs.LANG_AUTO);
                AnuEventBus.postSettingsUpdated();
                reply = en ? "Both Bengali and English modes are now active." : "বাংলা ও ইংরেজি দুই ভাষাতেই কথা বলবো।";
                break;
            case REMEMBER_FACT:
                memory.rememberFact(intent.target);
                reply = en ? "Got it, I'll remember: " + intent.target : "ঠিক আছে, এটা মনে রাখলাম: " + intent.target;
                break;
            case TEACH_SKILL_BN: {
                String[] parts = trimmed.replaceFirst("(?i)(যখন বলবো|শিখে রাখো)", "").split("তখন", 2);
                if (parts.length == 2) {
                    String trigger = parts[0].trim();
                    String script = inferScriptFromSentence(parts[1].trim());
                    if (!trigger.isEmpty() && !script.isEmpty()) {
                        String ack = "ঠিক আছে, '" + trigger + "' বললে কাজটা করে দেব।";
                        memory.teachSkill(trigger, script, ack);
                        memory.logInteraction(trimmed, ack);
                        return "শিখে নিয়েছি! এখন থেকে '" + trigger + "' বললেই আমি সেটা করবো।";
                    }
                }
                reply = llm.chat(trimmed, memory.getRecentMemories(10), en);
                break;
            }
            case TEACH_SKILL_EN: {
                String[] parts = trimmed.replaceFirst("(?i)(when i say|if i say)", "").split("(?i)\\bthen\\b", 2);
                if (parts.length == 2) {
                    String trigger = parts[0].trim();
                    String script = inferScriptFromSentence(parts[1].trim());
                    if (!trigger.isEmpty() && !script.isEmpty()) {
                        String ack = "Done! Running your shortcut for " + trigger + ".";
                        memory.teachSkill(trigger, script, ack);
                        memory.logInteraction(trimmed, ack);
                        return "Learned! Whenever you say '" + trigger + "', I will do that.";
                    }
                }
                reply = llm.chat(trimmed, memory.getRecentMemories(10), en);
                break;
            }
            case VISION_MOUSE:
                reply = controlManager.toggleVisionMouse(intent.flag, en);
                break;
            case DOUBLE_TAP:
                reply = controlManager.doubleTapCenter(en);
                break;
            case LONG_PRESS:
                reply = controlManager.longPressCenter(en);
                break;
            case SCROLL_OR_SWIPE:
                if ("LEFT".equals(intent.target)) {
                    reply = controlManager.swipe(AnuAccessibilityService.SwipeDir.LEFT, en);
                } else if ("RIGHT".equals(intent.target)) {
                    reply = controlManager.swipe(AnuAccessibilityService.SwipeDir.RIGHT, en);
                } else {
                    reply = controlManager.scroll(intent.flag, en);
                }
                break;
            case GO_HOME:
                reply = controlManager.goHome(en);
                break;
            case GO_BACK:
                reply = controlManager.goBack(en);
                break;
            case SCREENSHOT:
                reply = controlManager.takeScreenshot(en);
                break;
            case LOCK_SCREEN:
                reply = controlManager.lockScreen(en);
                break;
            case POWER_MENU:
                reply = controlManager.openPowerMenu(en);
                break;
            case SPLIT_SCREEN:
                reply = controlManager.splitScreen(en);
                break;
            case QUICK_SETTINGS:
                reply = controlManager.openQuickSettings(en);
                break;
            case NOTIFICATIONS:
                reply = controlManager.openNotifications(en);
                break;
            case RECENTS:
                reply = controlManager.openRecents(en);
                break;
            case MEDIA_PAUSE:
                reply = DeviceActionHelper.controlMedia(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        en ? "Music paused." : "মিউজিক পজ করেছি।");
                break;
            case MEDIA_NEXT:
                reply = DeviceActionHelper.controlMedia(context, KeyEvent.KEYCODE_MEDIA_NEXT,
                        en ? "Skipped to next track." : "পরের গানে গিয়েছি।");
                break;
            case MEDIA_PREVIOUS:
                reply = DeviceActionHelper.controlMedia(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                        en ? "Back to previous track." : "আগের গানে ফিরেছি।");
                break;
            case CLICK_SCREEN:
                reply = addBossFlavor(controlManager.clickTextOnScreen(intent.target, en), en);
                break;
            case READ_MESSAGES:
                reply = controlManager.readIncomingMessages(en);
                break;
            case REPLY_MESSAGE: {
                String body = trimmed.replaceAll("(?i)(মেসেজে|মেসেজ|রিপ্লাই দাও|রিপ্লাই দে|রিপ্লাই করো|রিপ্লাই কর|রিপ্লাই লিখ|রিপ্লাই পাঠা|রিপ্লাই|send reply|reply to|reply)", "").trim();
                String targetSender = null;
                if (body.contains("কে ")) {
                    String[] sp = body.split("কে ", 2);
                    if (sp.length == 2 && !sp[0].trim().isEmpty()) {
                        targetSender = sp[0].trim();
                        body = sp[1].trim();
                    }
                }
                reply = controlManager.replyToMessage(targetSender, body, en);
                break;
            }
            case TIME_QUERY: {
                String time = new SimpleDateFormat("hh:mm a", Locale.getDefault()).format(new Date());
                reply = en ? "The time is " + time + "." : "এখন সময় " + time + "।";
                break;
            }
            case DATE_QUERY: {
                String date = new SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(new Date());
                reply = en ? "Today is " + date + "." : "আজ " + date + "।";
                break;
            }
            case DEVICE_STATUS:
                reply = DeviceActionHelper.getFullDeviceStatus(context, en);
                break;
            case SET_ALARM:
                reply = DeviceActionHelper.setAlarmFromText(context, trimmed, en);
                break;
            case SET_TIMER:
                reply = DeviceActionHelper.setTimerFromText(context, trimmed, en);
                break;
            case TOGGLE_WIFI:
                reply = controlManager.setWifi(intent.flag, en);
                break;
            case TOGGLE_HOTSPOT:
                reply = controlManager.setHotspot(intent.flag, en);
                break;
            case TOGGLE_AIRPLANE:
                reply = controlManager.setAirplaneMode(intent.flag, en);
                break;
            case TOGGLE_DATA:
                reply = controlManager.setMobileData(intent.flag, en);
                break;
            case TOGGLE_BLUETOOTH:
                reply = controlManager.setBluetooth(intent.flag, en);
                break;
            case TOGGLE_DARK_MODE:
                reply = controlManager.setDarkMode(intent.flag, en);
                break;
            case TOGGLE_LOCATION:
                reply = controlManager.setLocation(intent.flag, en);
                break;
            case TOGGLE_AUTO_ROTATE:
                reply = controlManager.setAutoRotate(intent.flag, en);
                break;
            case TOGGLE_DND:
                reply = controlManager.setDoNotDisturb(intent.flag, en);
                break;
            case ADJUST_BRIGHTNESS:
                reply = controlManager.setBrightness(intent.flag, en);
                break;
            case TOGGLE_FLASHLIGHT:
                reply = DeviceActionHelper.toggleFlashlight(context, intent.flag, en);
                break;
            case MUTE_VOLUME:
                reply = DeviceActionHelper.muteVolume(context, intent.flag, en);
                break;
            case ADJUST_VOLUME:
                reply = DeviceActionHelper.adjustVolume(context, intent.flag, en);
                break;
            case CALL_CONTACT:
                reply = intent.target.isEmpty()
                        ? (en ? "Who should I call, or what number, Boss?" : "কাকে কল করবো বা কোন নম্বর দেবো বলো, বস?")
                        : DeviceActionHelper.callContactOrNumber(context, intent.target, en);
                break;
            case PLAY_MEDIA:
                reply = DeviceActionHelper.playSongOrVideo(context, intent.target, en);
                break;
            case WHATSAPP_ACTION:
                reply = intent.target.isEmpty()
                        ? DeviceActionHelper.openAppByName(context, "whatsapp", en)
                        : DeviceActionHelper.openWhatsAppWithText(context, intent.target, en);
                break;
            case SMS_ACTION:
                reply = DeviceActionHelper.sendSmsIntent(context, intent.target, en);
                break;
            case WEB_SEARCH:
                reply = DeviceActionHelper.searchWeb(context, intent.target, en);
                break;
            case OPEN_APP:
                reply = addBossFlavor(controlManager.navigateAnywhere(intent.target, en), en);
                break;
            case TYPE_ON_SCREEN:
                reply = addBossFlavor(controlManager.typeOnScreen(intent.target, en), en);
                break;
            case CHAT:
            default:
                reply = llm.chat(trimmed, memory.getRecentMemories(10), en);
                break;
        }

        memory.logInteraction(trimmed, reply);
        return reply;
    }

    private String addBossFlavor(String baseReply, boolean en) {
        if (baseReply == null || !AnuSettingsPrefs.isRomanticBossMode(context)) return baseReply;
        String lower = baseReply.toLowerCase(Locale.ROOT);
        if (lower.contains("বস") || lower.contains("boss") || lower.contains("accessibility") || lower.contains("permission")) {
            return baseReply;
        }
        return en ? "Right away, Boss! " + baseReply : "যে আদেশ বস! " + baseReply;
    }

    private String inferScriptFromSentence(String sentence) {
        String s = sentence.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        if (s.contains("wifi") || s.contains("ওয়াইফাই") || s.contains("ওয়াইফাই")) {
            sb.append((s.contains("বন্ধ") || s.contains("off")) ? "WIFI_OFF;" : "WIFI_ON;");
        }
        if (s.contains("data") || s.contains("ডাটা")) {
            sb.append((s.contains("বন্ধ") || s.contains("off")) ? "DATA_OFF;" : "DATA_ON;");
        }
        if (s.contains("bluetooth") || s.contains("ব্লুটুথ")) {
            sb.append((s.contains("বন্ধ") || s.contains("off")) ? "BT_OFF;" : "BT_ON;");
        }
        if (s.contains("flash") || s.contains("টর্চ") || s.contains("লাইট")) {
            sb.append((s.contains("বন্ধ") || s.contains("off")) ? "FLASH_OFF;" : "FLASH_ON;");
        }
        if (s.contains("হোম") || s.contains("home")) sb.append("HOME;");
        if (s.contains("মিউট") || s.contains("mute")) sb.append("MUTE;");
        return sb.toString();
    }

    private String tryEvaluateMath(String raw, boolean en) {
        String s = DeviceActionHelper.normalizeBengaliDigits(raw)
                .replace("যোগ", "+")
                .replace("plus", "+")
                .replace("বিয়োগ", "-")
                .replace("বিয়োগ", "-")
                .replace("minus", "-")
                .replace("গুণ", "*")
                .replace("times", "*")
                .replace("ভাগ", "/")
                .replace("divided by", "/")
                .replace("x", "*")
                .replace("×", "*")
                .replace("÷", "/");
        Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(\\d+(?:\\.\\d+)?)").matcher(s);
        if (!m.find()) return null;
        try {
            double a = Double.parseDouble(m.group(1));
            String op = m.group(2);
            double b = Double.parseDouble(m.group(3));
            double res;
            switch (op) {
                case "+": res = a + b; break;
                case "-": res = a - b; break;
                case "*": res = a * b; break;
                case "/":
                    if (b == 0) return en ? "Cannot divide by zero." : "শূন্য দিয়ে ভাগ করা যায় না।";
                    res = a / b;
                    break;
                default: return null;
            }
            if (res == Math.floor(res)) {
                return en ? "The answer is " + (long) res + "." : "হিসাব করে পেলাম " + (long) res + "।";
            }
            return en
                    ? String.format(Locale.US, "The answer is %.2f.", res)
                    : String.format(Locale.US, "হিসাব করে পেলাম %.2f।", res);
        } catch (Exception e) {
            return null;
        }
    }

    private void executeScript(String script, boolean en) {
        if (script == null || script.trim().isEmpty()) return;
        for (String act : script.split(";")) {
            switch (act.trim().toUpperCase(Locale.ROOT)) {
                case "WIFI_OFF": controlManager.setWifi(false, en); break;
                case "WIFI_ON": controlManager.setWifi(true, en); break;
                case "DATA_ON": controlManager.setMobileData(true, en); break;
                case "DATA_OFF": controlManager.setMobileData(false, en); break;
                case "BT_ON": controlManager.setBluetooth(true, en); break;
                case "BT_OFF": controlManager.setBluetooth(false, en); break;
                case "FLASH_ON": DeviceActionHelper.toggleFlashlight(context, true, en); break;
                case "FLASH_OFF": DeviceActionHelper.toggleFlashlight(context, false, en); break;
                case "MUTE": DeviceActionHelper.muteVolume(context, true, en); break;
                case "HOME": controlManager.goHome(en); break;
                case "BACK": controlManager.goBack(en); break;
                case "SCREENSHOT": controlManager.takeScreenshot(en); break;
            }
        }
    }

    public static boolean isStopSpeechCommand(String input) {
        if (input == null) return false;
        String lower = input.toLowerCase(Locale.ROOT)
                .replaceAll("[!?,।.~]+", " ")
                .replaceAll("\\b(anu|anamika|maya)\\b", "")
                .replaceAll("(অণু|অন্নু|অনু|অনুয়া|অনুয়া|অনামিকা|মায়া|মায়া)", "")
                .replaceAll("\\s+", " ")
                .trim();
        return lower.equals("চুপ") || lower.equals("চুপ করো") || lower.equals("চুপ কর")
                || lower.equals("চুপ থাকো") || lower.equals("থামো") || lower.equals("থাম")
                || lower.equals("থামুন") || lower.contains("কথা থামাও") || lower.contains("কথা বন্ধ")
                || lower.contains("বলা বন্ধ") || lower.equals("stop") || lower.equals("stop talking")
                || lower.equals("stop speaking") || lower.equals("shut up") || lower.equals("be quiet")
                || lower.equals("quiet");
    }

    public HybridControlManager getControlManager() { return controlManager; }
    public SelfLearningEngine getMemory() { return memory; }
    public LocalLlmEngine getLlm() { return llm; }
}
