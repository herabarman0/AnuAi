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
        new Thread(() -> this.llm.init(this.context)).start();
    }

    public String processInput(String input) {
        boolean en = AnuSettingsPrefs.shouldReplyInEnglish(context, input);
        if (input == null || input.trim().isEmpty()) {
            return en ? "Yes Boss, I'm listening!" : "হ্যাঁ বস, বলো—আমি শুনছি!";
        }

        String trimmed = input.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        String reply;

        if (isStopSpeechCommand(trimmed)) {
            AnuEventBus.postStopSpeakingRequested();
            reply = en ? "Quiet now, Boss." : "ঠিক আছে বস, চুপ করলাম 🤫";
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ০.১ চোখ ও হাতের ইশারায় মাউস কার্সর নিয়ন্ত্রণ
        if (lower.contains("মাউস") || lower.contains("কার্সর") || lower.contains("চোখের ইশারা")
                || lower.contains("চোখের কন্ট্রোল") || lower.contains("হাতের ইশারা") || lower.contains("হাতের কন্ট্রোল")
                || lower.contains("mouse") || lower.contains("cursor") || lower.contains("eye control")
                || lower.contains("hand control") || lower.contains("hand gesture") || lower.contains("vision control")) {
            boolean off = lower.contains("off") || lower.contains("disable") || lower.contains("stop")
                    || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.toggleVisionMouse(!off, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("double click") || lower.contains("double tap") || lower.contains("ডাবল ক্লিক") || lower.contains("ডাবল ট্যাপ")) {
            reply = controlManager.doubleTapCenter(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("long press") || lower.contains("hold") || lower.contains("লং প্রেস") || lower.contains("চাপ দিয়ে ধরো")) {
            reply = controlManager.longPressCenter(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ০. ভয়েস দিয়ে ভাষা পরিবর্তন (বাংলা <-> English)
        if (lower.contains("speak in english") || lower.contains("switch to english") || lower.contains("ইংরেজিতে কথা বলো")) {
            AnuSettingsPrefs.setLanguageMode(context, AnuSettingsPrefs.LANG_EN);
            AnuEventBus.postSettingsUpdated();
            reply = "Switched to English. How can I help you?";
            memory.logInteraction(trimmed, reply);
            return reply;
        }
        if (lower.contains("speak in bengali") || lower.contains("speak in bangla") || lower.contains("বাংলায় কথা বলো") || lower.contains("বাংলায় কথা বলো")) {
            AnuSettingsPrefs.setLanguageMode(context, AnuSettingsPrefs.LANG_BN);
            AnuEventBus.postSettingsUpdated();
            reply = "ঠিক আছে, এখন থেকে বাংলায় কথা বলবো।";
            memory.logInteraction(trimmed, reply);
            return reply;
        }
        if (lower.contains("bilingual") || lower.contains("both language") || lower.contains("দুই ভাষায়")) {
            AnuSettingsPrefs.setLanguageMode(context, AnuSettingsPrefs.LANG_AUTO);
            AnuEventBus.postSettingsUpdated();
            reply = en ? "Both Bengali and English modes are now active." : "বাংলা ও ইংরেজি দুই ভাষাতেই কথা বলবো।";
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ১. কথা দিয়ে সরাসরি মনে রাখা
        if (lower.startsWith("মনে রাখো") || lower.startsWith("remember that") || lower.startsWith("remember ")
                || lower.startsWith("আমার নাম ") || lower.startsWith("my name is ")) {
            String fact = (lower.startsWith("আমার নাম ") || lower.startsWith("my name is "))
                    ? trimmed
                    : trimmed.replaceFirst("(?i)(মনে রাখো|remember that|remember)", "").trim();
            memory.rememberFact(fact);
            reply = en ? "Got it, I'll remember: " + fact : "ঠিক আছে, এটা মনে রাখলাম: " + fact;
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ২. কথা দিয়েই নতুন অটোমেশন স্কিল শেখানো
        if ((lower.startsWith("যখন বলবো") || lower.startsWith("শিখে রাখো")) && lower.contains("তখন")) {
            String[] parts = trimmed.replaceFirst("(?i)(যখন বলবো|শিখে রাখো)", "").split("তখন", 2);
            if (parts.length == 2) {
                String trigger = parts[0].trim();
                String actionPart = parts[1].trim();
                String script = inferScriptFromSentence(actionPart);
                if (!trigger.isEmpty() && !script.isEmpty()) {
                    String ack = "ঠিক আছে, '" + trigger + "' বললে কাজটা করে দেব।";
                    memory.teachSkill(trigger, script, ack);
                    memory.logInteraction(trimmed, ack);
                    return "শিখে নিয়েছি! এখন থেকে '" + trigger + "' বললেই আমি সেটা করবো।";
                }
            }
        }
        if ((lower.startsWith("when i say") || lower.startsWith("if i say")) && lower.contains(" then ")) {
            String[] parts = trimmed.replaceFirst("(?i)(when i say|if i say)", "").split("(?i)\\bthen\\b", 2);
            if (parts.length == 2) {
                String trigger = parts[0].trim();
                String actionPart = parts[1].trim();
                String script = inferScriptFromSentence(actionPart);
                if (!trigger.isEmpty() && !script.isEmpty()) {
                    String ack = "Done! Running your shortcut for " + trigger + ".";
                    memory.teachSkill(trigger, script, ack);
                    memory.logInteraction(trimmed, ack);
                    return "Learned! Whenever you say '" + trigger + "', I will do that.";
                }
            }
        }

        // ৩. আগে শেখানো শর্টকাট কমান্ড চেক করা
        String[] skill = memory.findLearnedSkill(lower);
        if (skill != null) {
            executeScript(skill[0], en);
            reply = skill[1];
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ৪. অফলাইন অংক / হিসাব কষা
        String mathReply = tryEvaluateMath(trimmed, en);
        if (mathReply != null) {
            memory.logInteraction(trimmed, mathReply);
            return mathReply;
        }

        // ৫. মেসেজ পড়া ও মেসেজের রিপ্লাই দেওয়া
        if (lower.contains("মেসেজ পড়") || lower.contains("মেসেজ পড়") || lower.contains("কে মেসেজ")
                || lower.contains("read message") || lower.contains("check message")
                || lower.contains("read screen") || lower.contains("স্ক্রিন পড়")) {
            reply = controlManager.readIncomingMessages(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("রিপ্লাই") || lower.contains("reply")) {
            String body = trimmed.replaceAll("(?i)(মেসেজে|মেসেজ|রিপ্লাই দাও|রিপ্লাই করো|রিপ্লাই|send reply|reply to|reply)", "").trim();
            String targetSender = null;
            if (body.contains("কে ")) {
                String[] sp = body.split("কে ", 2);
                if (sp.length == 2 && !sp[0].trim().isEmpty()) {
                    targetSender = sp[0].trim();
                    body = sp[1].trim();
                }
            }
            reply = controlManager.replyToMessage(targetSender, body, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ৬. গান বা ভিডিও খুঁজে চালু করা
        if (lower.contains("গান") || lower.contains("মিউজিক") || lower.contains("ভিডিও")
                || lower.contains("song") || lower.contains("music") || lower.contains("video")
                || lower.startsWith("play ")) {
            if (lower.contains("থামাও") || lower.contains("পজ") || lower.contains("pause") || lower.contains("stop")) {
                reply = DeviceActionHelper.controlMedia(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        en ? "Music paused." : "মিউজিক পজ করেছি।");
                memory.logInteraction(trimmed, reply);
                return reply;
            }
            if (lower.contains("পরের") || lower.contains("next")) {
                reply = DeviceActionHelper.controlMedia(context, KeyEvent.KEYCODE_MEDIA_NEXT,
                        en ? "Skipped to next track." : "পরের গানে গিয়েছি।");
                memory.logInteraction(trimmed, reply);
                return reply;
            }
            if (lower.contains("আগের") || lower.contains("previous")) {
                reply = DeviceActionHelper.controlMedia(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                        en ? "Back to previous track." : "আগের গানে ফিরেছি।");
                memory.logInteraction(trimmed, reply);
                return reply;
            }
            String songQuery = trimmed.replaceAll(
                    "(?i)(ইউটিউবে|ইউটিউব|গানটি|গানটা|গান|মিউজিক|ভিডিওটি|ভিডিও|দেখে|খুঁজে|চালু করো|চালাও|বাজাও|শোনাও|প্লে করো|on youtube|youtube|play|watch|song|music|video)",
                    "").trim();
            reply = DeviceActionHelper.playSongOrVideo(context, songQuery, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ৭. সময়, তারিখ ও ডিভাইস স্ট্যাটাস
        if (lower.contains("time") || lower.contains("কয়টা বাজে") || lower.contains("সময়")) {
            String time = new SimpleDateFormat("hh:mm a", Locale.getDefault()).format(new Date());
            reply = en ? "The time is " + time + "." : "এখন সময় " + time + "।";
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("date") || lower.contains("তারিখ") || lower.contains("আজ কি বার") || lower.contains("what day")) {
            String date = new SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(new Date());
            reply = en ? "Today is " + date + "." : "আজ " + date + "।";
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("battery") || lower.contains("ব্যাটারি") || lower.contains("চার্জ")
                || lower.contains("র‍্যাম") || lower.contains("ram") || lower.contains("স্টোরেজ") || lower.contains("storage")) {
            reply = DeviceActionHelper.getFullDeviceStatus(context, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ৮. অ্যালার্ম ও টাইমার
        if (lower.contains("alarm") || lower.contains("অ্যালার্ম") || lower.contains("এলার্ম")) {
            reply = DeviceActionHelper.setAlarmFromText(context, trimmed, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("timer") || lower.contains("টাইমার")) {
            reply = DeviceActionHelper.setTimerFromText(context, trimmed, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ৯. সম্পূর্ণ ফোন ও সিস্টেম কন্ট্রোল (Accessibility + System APIs — Shizuku ছাড়া)
        if (lower.contains("wifi") || lower.contains("wi-fi") || lower.contains("ওয়াইফাই") || lower.contains("ওয়াইফাই")) {
            boolean off = lower.contains("off") || lower.contains("disable") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setWifi(!off, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("hotspot") || lower.contains("হটস্পট")) {
            boolean off = lower.contains("off") || lower.contains("disable") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setHotspot(!off, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("airplane") || lower.contains("flight mode") || lower.contains("এয়ারপ্লেন") || lower.contains("ফ্লাইট মোড")) {
            boolean off = lower.contains("off") || lower.contains("disable") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setAirplaneMode(!off, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("mobile data") || lower.contains("data") || lower.contains("ডাটা") || lower.contains("ইন্টারনেট")) {
            boolean off = lower.contains("off") || lower.contains("disable") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setMobileData(!off, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("bluetooth") || lower.contains("ব্লুটুথ")) {
            boolean off = lower.contains("off") || lower.contains("disable") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setBluetooth(!off, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("dark mode") || lower.contains("dark theme") || lower.contains("ডার্ক মোড")) {
            boolean off = lower.contains("off") || lower.contains("disable") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setDarkMode(!off, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("location") || lower.contains("gps") || lower.contains("লোকেশন")) {
            boolean off = lower.contains("off") || lower.contains("disable") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setLocation(!off, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("auto rotate") || lower.contains("auto-rotate") || lower.contains("অটো রোটেট")
                || lower.contains("স্ক্রিন ঘুরাও") || lower.contains("স্ক্রিন ঘোরাও") || lower.contains("রোটেট")) {
            boolean off = lower.contains("off") || lower.contains("disable") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setAutoRotate(!off, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("do not disturb") || lower.contains("dnd") || lower.contains("ডু নট ডিস্টার্ব")) {
            boolean off = lower.contains("off") || lower.contains("disable") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setDoNotDisturb(!off, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("brightness") || lower.contains("ব্রাইটনেস") || lower.contains("স্ক্রিনের আলো")) {
            boolean down = lower.contains("down") || lower.contains("decrease") || lower.contains("lower")
                    || lower.contains("কমা") || lower.contains("কমিয়ে") || lower.contains("কমিয়ে") || lower.contains("কম ");
            reply = controlManager.setBrightness(!down, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("flash") || lower.contains("torch") || lower.contains("ফ্ল্যাশ")
                || lower.contains("লাইট") || lower.contains("টর্চ") || lower.contains("বাতি")) {
            boolean off = lower.contains("off") || lower.contains("বন্ধ") || lower.contains("অফ")
                    || lower.contains("নিভা") || lower.contains("নিভি");
            reply = DeviceActionHelper.toggleFlashlight(context, !off, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("unmute") || lower.contains("আনমিউট")) {
            reply = DeviceActionHelper.muteVolume(context, false, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("mute") || lower.contains("মিউট")) {
            reply = DeviceActionHelper.muteVolume(context, true, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("volume") || lower.contains("sound") || lower.contains("সাউন্ড") || lower.contains("আওয়াজ") || lower.contains("ভলিউম")) {
            boolean down = lower.contains("down") || lower.contains("decrease") || lower.contains("lower")
                    || lower.contains("কমা") || lower.contains("কমিয়ে") || lower.contains("কমিয়ে") || lower.contains("কম ");
            reply = DeviceActionHelper.adjustVolume(context, !down, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("screenshot") || lower.contains("স্ক্রিনশট")) {
            reply = controlManager.takeScreenshot(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("lock screen") || lower.contains("lock phone") || lower.contains("স্ক্রিন লক") || lower.contains("ফোন লক")) {
            reply = controlManager.lockScreen(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("power menu") || lower.contains("পাওয়ার মেনু") || lower.contains("পাওয়ার মেনু")) {
            reply = controlManager.openPowerMenu(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("split screen") || lower.contains("স্প্লিট স্ক্রিন")) {
            reply = controlManager.splitScreen(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("quick settings") || lower.contains("কুইক সেটিংস")) {
            reply = controlManager.openQuickSettings(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("notification") || lower.contains("নোটিফিকেশন")) {
            reply = controlManager.openNotifications(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("recent") || lower.contains("রিসেন্ট")) {
            reply = controlManager.openRecents(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ১০. স্ক্রোল ও সোয়াইপ
        if (lower.contains("স্ক্রল") || lower.contains("scroll") || lower.contains("swipe")
                || lower.contains("সরাও") || lower.contains("সরা") || lower.contains("নিচে নাম") || lower.contains("নিচে যা")
                || lower.contains("নিচে দেখ") || lower.contains("উপরে দেখ")
                || lower.contains("উপরে ওঠ") || lower.contains("উপরে উঠ") || lower.contains("উপরে যা")
                || lower.equals("page down") || lower.equals("page up")
                || lower.equals("scroll down") || lower.equals("scroll up")) {
            if (lower.contains("ডানে") || lower.contains("swipe left")) {
                reply = controlManager.swipe(AnuAccessibilityService.SwipeDir.LEFT, en);
            } else if (lower.contains("বামে") || lower.contains("swipe right")) {
                reply = controlManager.swipe(AnuAccessibilityService.SwipeDir.RIGHT, en);
            } else {
                boolean up = lower.contains("up") || lower.contains("উপর") || lower.contains("ওঠ") || lower.contains("উঠ");
                reply = controlManager.scroll(!up, en);
            }
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("go home") || lower.equals("home") || lower.contains("হোম")) {
            reply = controlManager.goHome(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("go back") || lower.equals("back") || lower.contains("ব্যাক")
                || lower.contains("পেছনে") || lower.contains("ফিরে যা")) {
            reply = controlManager.goBack(en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ১১. বাটন / টেক্সট / অর্ডিনাল আইটেম ক্লিক করা
        if (lower.contains("ক্লিক") || lower.contains("click") || lower.contains("চাপ দাও") || lower.contains("চাপ দে") || lower.contains("চাপো")
                || lower.contains("ট্যাপ") || lower.contains("টাচ") || lower.contains("টিপ")
                || lower.contains("সিলেক্ট") || lower.startsWith("tap ")
                || lower.startsWith("press ") || lower.startsWith("select ")
                || lower.contains("প্রথমটা") || lower.contains("দ্বিতীয়টা") || lower.contains("দ্বিতীয়টা")
                || lower.contains("তৃতীয়টা") || lower.contains("তৃতীয়টা")) {
            String target = trimmed.replaceAll(
                    "(?i)(বাটনে|বাটন|বোতামে|বোতাম|লেখায়|লেখা|অপশনে|অপশন|আইটেম|ক্লিক করো|ক্লিক কর|ক্লিক|click|চাপ দাও|চাপ দে|চাপো|ট্যাপ করো|ট্যাপ কর|ট্যাপ|টাচ করো|টাচ কর|টাচ|টিপ দাও|টিপ দে|টিপ|সিলেক্ট করো|সিলেক্ট কর|সিলেক্ট|tap|press|select|button|টা)",
                    "").trim();
            if (target.isEmpty() && lower.contains("প্রথম")) target = "প্রথম";
            if (target.isEmpty() && (lower.contains("দ্বিতীয়") || lower.contains("দ্বিতীয়"))) target = "দ্বিতীয়";
            if (target.isEmpty() && (lower.contains("তৃতীয়") || lower.contains("তৃতীয়"))) target = "তৃতীয়";
            reply = addBossFlavor(controlManager.clickTextOnScreen(target, en), en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ১২. হোয়াটসঅ্যাপ ও এসএমএস
        if (lower.contains("whatsapp") || lower.contains("হোয়াটসঅ্যাপ") || lower.contains("হোয়াটসঅ্যাপ")) {
            String msg = trimmed.replaceAll("(?i)(whatsapp|হোয়াটসঅ্যাপে|হোয়াটসঅ্যাপে|হোয়াটসঅ্যাপ|হোয়াটসঅ্যাপ|মেসেজ|পাঠাও|পাঠা|লেখো|লেখ|খোলো|খুলো|খুলে দে|খুলে দাও|খুল|send|message|open)", "").trim();
            reply = msg.isEmpty()
                    ? DeviceActionHelper.openAppByName(context, "whatsapp", en)
                    : DeviceActionHelper.openWhatsAppWithText(context, msg, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("sms") || lower.contains("এসএমএস")) {
            String msg = trimmed.replaceAll("(?i)(sms|এসএমএস|পাঠাও|পাঠা|লেখো|লেখ|send)", "").trim();
            reply = DeviceActionHelper.sendSmsIntent(context, msg, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ১৩. ফোন নম্বর / কন্টাক্ট খুঁজে কল করা
        if (lower.contains("কল করো") || lower.contains("কল কর") || lower.contains("কল দাও") || lower.contains("কল দে")
                || lower.contains("কল লাগাও") || lower.contains("রিং কর") || lower.contains("রিং দাও")
                || lower.contains("ফোন দাও") || lower.contains("ফোন দে") || lower.contains("ফোন করো") || lower.contains("ফোন কর")
                || lower.contains("ফোন লাগাও") || lower.contains("ডায়াল") || lower.contains("ডায়াল")
                || lower.startsWith("call ") || lower.startsWith("dial ")
                || lower.contains("redial") || lower.contains("নম্বরে কল")) {
            String target = trimmed.replaceAll(
                    "(?i)(নম্বরে|নাম্বারে|খুঁজে|কল করো|কল কর|কল দাও|কল দে|কল লাগাও|রিং কর|রিং দাও|ফোন দাও|ফোন দে|ফোন করো|ফোন কর|ফোন লাগাও|ডায়াল করো|ডায়াল করো|ডায়াল কর|ডায়াল কর|ডায়াল|ডায়াল|call|dial|কে)",
                    "").trim();
            if (target.endsWith("-")) target = target.substring(0, target.length() - 1).trim();
            reply = DeviceActionHelper.callContactOrNumber(context, target, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ১৪. গুগল বা ওয়েবে সার্চ করা
        if (lower.contains("গুগলে সার্চ") || lower.contains("গুগল সার্চ") || lower.contains("সার্চ করো")
                || lower.contains("সার্চ কর") || lower.contains("খুঁজে দাও") || lower.contains("খুঁজে দে")
                || lower.startsWith("search ") || lower.startsWith("google ")) {
            String q = trimmed.replaceAll(
                    "(?i)(\\bgoogle\\b|\\bsearch for\\b|\\bsearch\\b|গুগলে সার্চ করো|গুগলে সার্চ কর|গুগলে সার্চ|গুগল সার্চ|গুগলে|সার্চ করো|সার্চ কর|সার্চ|খুঁজে দাও|খুঁজে দে|করে দাও|করে দে)",
                    "").trim();
            reply = DeviceActionHelper.searchWeb(context, q, en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ১৫. যেকোনো জায়গায় যাওয়া / অ্যাপ বা পেজ খোলা ("যেখানে যেতে বলবো সেখানেই যাবে")
        if (lower.startsWith("open ") || lower.startsWith("launch ") || lower.startsWith("go to ")
                || lower.startsWith("navigate to ") || lower.contains("খোলো") || lower.contains("খুলো")
                || lower.contains("খুলে দাও") || lower.contains("খুলে দে") || lower.endsWith(" খুল") || lower.endsWith(" খোল")
                || lower.contains("ওপেন") || lower.contains("চালু করো") || lower.contains("চালু কর")
                || lower.contains("অন করো") || lower.contains("অন কর") || lower.contains("স্টার্ট করো") || lower.contains("স্টার্ট কর")
                || lower.contains("এ যাও") || lower.contains("তে যাও") || lower.contains("-এ যাও")
                || lower.contains("ভেতরে যাও") || lower.contains("ঢোকো") || lower.endsWith(" যাও") || lower.endsWith(" যান")) {
            String dest = trimmed.replaceAll(
                    "(?i)(\\bnavigate to\\b|\\bgo to\\b|\\bopen\\b|\\blaunch\\b|\\bapp\\b|অ্যাপটি|অ্যাপটা|অ্যাপ|খোলো|খুলো|খুলে দাও|খুলে দে|খুল|খোল|ওপেন করো|ওপেন কর|ওপেন|চালু করো|চালু কর|অন করো|অন কর|স্টার্ট করো|স্টার্ট কর|ভেতরে যাও|-এ যাও|এ যাও|তে যাও|যাও|যান|ঢোকো)",
                    "").trim();
            if (dest.endsWith(" এ") || dest.endsWith(" তে")) {
                dest = dest.substring(0, dest.length() - 2).trim();
            } else if (dest.endsWith("-এ")) {
                dest = dest.substring(0, dest.length() - 2).trim();
            }
            reply = addBossFlavor(controlManager.navigateAnywhere(dest, en), en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.startsWith("type ") || lower.startsWith("লেখো ") || lower.startsWith("লেখ ")) {
            String text = trimmed.replaceFirst("(?i)(type|লেখো|লেখ)", "").trim();
            reply = addBossFlavor(controlManager.typeOnScreen(text, en), en);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ১৬. অফলাইন কথোপকথন / Local LLM
        reply = llm.chat(trimmed, memory.getRecentMemories(10), en);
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
        if (s.contains("wifi") || s.contains("ওয়াইফাই")) {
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
                .replaceAll("(অণু|অনু|অনামিকা|মায়া|মায়া)", "")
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
