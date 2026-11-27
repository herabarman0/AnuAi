package com.herabarman.anuai.ai.brain;

import android.content.Context;
import android.view.KeyEvent;
import com.herabarman.anuai.ai.llm.LocalLlmEngine;
import com.herabarman.anuai.ai.memory.SelfLearningEngine;
import com.herabarman.anuai.automation.system.DeviceActionHelper;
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
        if (input == null || input.trim().isEmpty()) {
            return "হ্যাঁ বলো, আমি শুনছি।";
        }

        String trimmed = input.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        String reply;

        // ১. কথা দিয়ে সরাসরি মনে রাখা
        if (lower.startsWith("মনে রাখো") || lower.startsWith("remember that") || lower.startsWith("আমার নাম ")) {
            String fact = lower.startsWith("আমার নাম ")
                    ? trimmed
                    : trimmed.replaceFirst("(?i)(মনে রাখো|remember that)", "").trim();
            memory.rememberFact(fact);
            reply = "ঠিক আছে, এটা মনে রাখলাম: " + fact;
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ২. কথা দিয়েই নতুন অটোমেশন স্কিল শেখানো ("যখন বলবো X তখন Y করবে")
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

        // ৩. আগে শেখানো কোনো শর্টকাট কমান্ড চেক করা
        String[] skill = memory.findLearnedSkill(lower);
        if (skill != null) {
            executeScript(skill[0]);
            reply = skill[1];
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ৪. অফলাইন অংক / হিসাব কষা
        String mathReply = tryEvaluateMath(trimmed);
        if (mathReply != null) {
            memory.logInteraction(trimmed, mathReply);
            return mathReply;
        }

        // ৫. সময়, তারিখ ও ডিভাইস স্ট্যাটাস
        if (lower.contains("time") || lower.contains("কয়টা বাজে") || lower.contains("সময়")) {
            String time = new SimpleDateFormat("hh:mm a", Locale.getDefault()).format(new Date());
            reply = "এখন সময় " + time + "।";
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("date") || lower.contains("তারিখ") || lower.contains("আজ কি বার")) {
            String date = new SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(new Date());
            reply = "আজ " + date + "।";
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("battery") || lower.contains("ব্যাটারি") || lower.contains("চার্জ")
                || lower.contains("র‍্যাম") || lower.contains("ram") || lower.contains("স্টোরেজ")) {
            reply = DeviceActionHelper.getFullDeviceStatus(context);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ৬. অ্যালার্ম ও টাইমার
        if (lower.contains("alarm") || lower.contains("অ্যালার্ম") || lower.contains("এলার্ম")) {
            reply = DeviceActionHelper.setAlarmFromText(context, trimmed);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("timer") || lower.contains("টাইমার")) {
            reply = DeviceActionHelper.setTimerFromText(context, trimmed);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ৭. মিডিয়া ও গান কন্ট্রোল
        if (lower.contains("next song") || lower.contains("পরের গান") || lower.contains("next track")) {
            reply = DeviceActionHelper.controlMedia(context, KeyEvent.KEYCODE_MEDIA_NEXT, "পরের গানে গিয়েছি।");
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("previous song") || lower.contains("আগের গান")) {
            reply = DeviceActionHelper.controlMedia(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "আগের গানে ফিরেছি।");
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("play music") || lower.contains("pause music") || lower.contains("গান চালাও")
                || lower.contains("গান থামাও") || lower.contains("গান প্লে") || lower.contains("গান পজ")) {
            reply = DeviceActionHelper.controlMedia(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "মিউজিক প্লে/পজ করেছি।");
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ৮. কুইক সিস্টেম ও হাইব্রিড কন্ট্রোল
        if (lower.contains("wifi") || lower.contains("ওয়াইফাই") || lower.contains("ওয়াইফাই")) {
            boolean off = lower.contains("off") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setWifi(!off);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("data") || lower.contains("ডাটা") || lower.contains("নেট")) {
            boolean off = lower.contains("off") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setMobileData(!off);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("bluetooth") || lower.contains("ব্লুটুথ")) {
            boolean off = lower.contains("off") || lower.contains("বন্ধ") || lower.contains("অফ");
            reply = controlManager.setBluetooth(!off);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("brightness") || lower.contains("ব্রাইটনেস") || lower.contains("স্ক্রিনের আলো")) {
            boolean down = lower.contains("down") || lower.contains("কমাও") || lower.contains("কম");
            reply = controlManager.setBrightness(!down);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("flash") || lower.contains("torch") || lower.contains("ফ্ল্যাশ") || lower.contains("লাইট") || lower.contains("টর্চ")) {
            boolean off = lower.contains("off") || lower.contains("বন্ধ") || lower.contains("অফ") || lower.contains("নিভাও");
            reply = DeviceActionHelper.toggleFlashlight(context, !off);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("mute") || lower.contains("মিউট")) {
            reply = DeviceActionHelper.muteVolume(context);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("volume") || lower.contains("সাউন্ড") || lower.contains("আওয়াজ") || lower.contains("ভলিউম")) {
            boolean down = lower.contains("down") || lower.contains("কমাও") || lower.contains("কম");
            reply = DeviceActionHelper.adjustVolume(context, !down);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("screenshot") || lower.contains("স্ক্রিনশট")) {
            reply = controlManager.takeScreenshot();
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("lock screen") || lower.contains("স্ক্রিন লক") || lower.contains("ফোন লক")) {
            reply = controlManager.lockScreen();
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("quick settings") || lower.contains("কুইক সেটিংস")) {
            reply = controlManager.openQuickSettings();
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("notification") || lower.contains("নোটিফিকেশন")) {
            reply = controlManager.openNotifications();
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("recent") || lower.contains("রিসেন্ট")) {
            reply = controlManager.openRecents();
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("scroll down") || lower.contains("নিচে স্ক্রল") || lower.contains("নিচে নামাও")) {
            reply = controlManager.scroll(true);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("scroll up") || lower.contains("উপরে স্ক্রল") || lower.contains("উপরে ওঠাও")) {
            reply = controlManager.scroll(false);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("home") || lower.contains("হোম")) {
            reply = controlManager.goHome();
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("back") || lower.contains("ব্যাক") || lower.contains("পেছনে")) {
            reply = controlManager.goBack();
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("whatsapp") && (lower.contains("পাঠাও") || lower.contains("লেখো") || lower.contains("send"))) {
            String msg = trimmed.replaceAll("(?i)(whatsapp|হোয়াটসঅ্যাপে|হোয়াটসঅ্যাপ|মেসেজ|পাঠাও|লেখো|send)", "").trim();
            reply = DeviceActionHelper.openWhatsAppWithText(context, msg);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("sms") || lower.contains("এসএমএস")) {
            String msg = trimmed.replaceAll("(?i)(sms|এসএমএস|পাঠাও|লেখো)", "").trim();
            reply = DeviceActionHelper.sendSmsIntent(context, msg);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.startsWith("open ") || lower.contains("খোলো") || lower.contains("ওপেন")) {
            String appName = trimmed.replaceAll("(?i)(open|খোলো|ওপেন করো|ওপেন)", "").trim();
            reply = DeviceActionHelper.openAppByName(context, appName);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.startsWith("call ") || lower.contains("কল করো") || lower.contains("ফোন দাও")) {
            String target = trimmed.replaceAll("(?i)(call|কল করো|ফোন দাও)", "").trim();
            reply = DeviceActionHelper.callContactOrNumber(context, target);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.startsWith("click ") || lower.contains("ক্লিক")) {
            String target = trimmed.replaceAll("(?i)(click|ক্লিক করো|ক্লিক)", "").trim();
            reply = controlManager.clickTextOnScreen(target);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.startsWith("type ") || lower.startsWith("লেখো ")) {
            String text = trimmed.replaceFirst("(?i)(type|লেখো)", "").trim();
            reply = controlManager.typeOnScreen(text);
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        if (lower.contains("কেমন আছো") || lower.contains("কেমন আছেন") || lower.contains("how are you")) {
            reply = "আমি খুব ভালো আছি! তুমি কেমন আছো? বলো আজ কী কাজ করবো?";
            memory.logInteraction(trimmed, reply);
            return reply;
        }

        // ৯. অফলাইন কথোপকথন / Local LLM
        reply = llm.chat(trimmed, memory.getRecentMemories(10));
        memory.logInteraction(trimmed, reply);
        return reply;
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

    private String tryEvaluateMath(String raw) {
        String s = DeviceActionHelper.normalizeBengaliDigits(raw)
                .replace("যোগ", "+")
                .replace("বিয়োগ", "-")
                .replace("বিয়োগ", "-")
                .replace("গুণ", "*")
                .replace("ভাগ", "/")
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
                    if (b == 0) return "শূন্য দিয়ে ভাগ করা যায় না।";
                    res = a / b;
                    break;
                default: return null;
            }
            if (res == Math.floor(res)) {
                return "হিসাব করে পেলাম " + (long) res + "।";
            }
            return String.format(Locale.US, "হিসাব করে পেলাম %.2f।", res);
        } catch (Exception e) {
            return null;
        }
    }

    private void executeScript(String script) {
        if (script == null || script.trim().isEmpty()) return;
        for (String act : script.split(";")) {
            switch (act.trim().toUpperCase(Locale.ROOT)) {
                case "WIFI_OFF": controlManager.setWifi(false); break;
                case "WIFI_ON": controlManager.setWifi(true); break;
                case "DATA_ON": controlManager.setMobileData(true); break;
                case "DATA_OFF": controlManager.setMobileData(false); break;
                case "BT_ON": controlManager.setBluetooth(true); break;
                case "BT_OFF": controlManager.setBluetooth(false); break;
                case "FLASH_ON": DeviceActionHelper.toggleFlashlight(context, true); break;
                case "FLASH_OFF": DeviceActionHelper.toggleFlashlight(context, false); break;
                case "MUTE": DeviceActionHelper.muteVolume(context); break;
                case "HOME": controlManager.goHome(); break;
                case "BACK": controlManager.goBack(); break;
                case "SCREENSHOT": controlManager.takeScreenshot(); break;
            }
        }
    }

    public HybridControlManager getControlManager() { return controlManager; }
    public SelfLearningEngine getMemory() { return memory; }
    public LocalLlmEngine getLlm() { return llm; }
}
