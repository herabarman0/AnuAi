package com.herabarman.anuai.core.hybrid;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import com.herabarman.anuai.automation.accessibility.AnuAccessibilityService;
import com.herabarman.anuai.automation.system.DeviceActionHelper;
import com.herabarman.anuai.service.AnuNotificationListenerService;
import java.util.List;

public class HybridControlManager {

    private final Context context;

    public HybridControlManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public boolean isFullControlReady() {
        return AnuAccessibilityService.isConnected();
    }

    public String getActiveModeLabel(boolean english) {
        if (AnuAccessibilityService.isConnected()) {
            return english ? "Full Voice Control Active" : "সম্পূর্ণ ভয়েস কন্ট্রোল চালু";
        }
        return english ? "Enable Accessibility in Settings" : "সেটিংস থেকে অ্যাক্সেসিবিলিটি চালু করুন";
    }

    public String setWifi(boolean enable, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            if (acc.toggleQuickSettingTile(new String[]{"wi-fi", "wifi", "wlan", "ওয়াইফাই"}, enable, true, "wi-fi")) {
                return en ? (enable ? "Turning Wi-Fi on." : "Turning Wi-Fi off.")
                        : (enable ? "ওয়াইফাই চালু করছি।" : "ওয়াইফাই বন্ধ করছি।");
            }
        }
        Intent intent = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ? new Intent(Settings.Panel.ACTION_WIFI)
                : new Intent(Settings.ACTION_WIFI_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        if (acc != null) {
            acc.toggleSwitchInOpenedSettingsDelayed("wi-fi", enable, 850);
        }
        return en ? "Opened Wi-Fi settings for you." : "ওয়াইফাই সেটিংস খুলে দিয়েছি।";
    }

    public String setMobileData(boolean enable, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            if (acc.toggleQuickSettingTile(new String[]{"mobile data", "cellular", "data", "মোবাইল ডাটা"}, enable, true, "mobile data")) {
                return en ? (enable ? "Turning mobile data on." : "Turning mobile data off.")
                        : (enable ? "মোবাইল ডাটা চালু করছি।" : "মোবাইল ডাটা বন্ধ করছি।");
            }
        }
        Intent intent = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ? new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                : new Intent(Settings.ACTION_DATA_ROAMING_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return en ? "Opened internet settings." : "ইন্টারনেট সেটিংস খুলে দিয়েছি।";
    }

    public String setBluetooth(boolean enable, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            if (acc.toggleQuickSettingTile(new String[]{"bluetooth", "ব্লুটুথ"}, enable, false, null)) {
                return en ? (enable ? "Turning Bluetooth on." : "Turning Bluetooth off.")
                        : (enable ? "ব্লুটুথ চালু করছি।" : "ব্লুটুথ বন্ধ করছি।");
            }
        }
        Intent intent = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        if (acc != null) {
            acc.toggleSwitchInOpenedSettingsDelayed("bluetooth", enable, 850);
        }
        return en ? "Opened Bluetooth settings." : "ব্লুটুথ সেটিংস খুলে দিয়েছি।";
    }

    public String setHotspot(boolean enable, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            if (acc.toggleQuickSettingTile(new String[]{"hotspot", "tethering", "হটস্পট"}, enable, false, null)) {
                return en ? (enable ? "Turning hotspot on." : "Turning hotspot off.")
                        : (enable ? "হটস্পট চালু করছি।" : "হটস্পট বন্ধ করছি।");
            }
        }
        Intent intent = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return en ? "Opened hotspot settings." : "হটস্পট সেটিংস খুলে দিয়েছি।";
    }

    public String setAirplaneMode(boolean enable, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            if (acc.toggleQuickSettingTile(new String[]{"airplane", "flight", "বিমান"}, enable, false, null)) {
                return en ? (enable ? "Turning airplane mode on." : "Turning airplane mode off.")
                        : (enable ? "এয়ারপ্লেন মোড চালু করছি।" : "এয়ারপ্লেন মোড বন্ধ করছি।");
            }
        }
        Intent intent = new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return en ? "Opened airplane mode settings." : "এয়ারপ্লেন মোড সেটিংস খুলে দিয়েছি।";
    }

    public String setDarkMode(boolean enable, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.toggleQuickSettingTile(new String[]{"dark theme", "dark mode", "ডার্ক"}, enable, false, null)) {
            return en ? (enable ? "Turning dark mode on." : "Turning dark mode off.")
                    : (enable ? "ডার্ক মোড চালু করছি।" : "ডার্ক মোড বন্ধ করছি।");
        }
        Intent intent = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return en ? "Opened display settings." : "ডিসপ্লে সেটিংস খুলে দিয়েছি।";
    }

    public String setLocation(boolean enable, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.toggleQuickSettingTile(new String[]{"location", "gps", "লোকেশন"}, enable, false, null)) {
            return en ? (enable ? "Turning location on." : "Turning location off.")
                    : (enable ? "লোকেশন চালু করছি।" : "লোকেশন বন্ধ করছি।");
        }
        Intent intent = new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return en ? "Opened location settings." : "লোকেশন সেটিংস খুলে দিয়েছি।";
    }

    public String setAutoRotate(boolean enable, boolean en) {
        if (Settings.System.canWrite(context)) {
            Settings.System.putInt(context.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, enable ? 1 : 0);
            return en ? (enable ? "Auto-rotate enabled." : "Auto-rotate disabled.")
                    : (enable ? "অটো-রোটেট চালু করেছি।" : "অটো-রোটেট বন্ধ করেছি।");
        }
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.toggleQuickSettingTile(new String[]{"auto-rotate", "rotate", "রোটেট"}, enable, false, null)) {
            return en ? (enable ? "Toggling auto-rotate on." : "Toggling auto-rotate off.")
                    : (enable ? "অটো-রোটেট চালু করছি।" : "অটো-রোটেট বন্ধ করছি।");
        }
        return en ? "Enable Accessibility or Modify System Settings first." : "অটো-রোটেটের জন্য সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String setDoNotDisturb(boolean enable, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.toggleQuickSettingTile(new String[]{"do not disturb", "dnd", "বিরক্ত"}, enable, false, null)) {
            return en ? (enable ? "Turning Do Not Disturb on." : "Turning Do Not Disturb off.")
                    : (enable ? "ডু নট ডিস্টার্ব চালু করছি।" : "ডু নট ডিস্টার্ব বন্ধ করছি।");
        }
        return en ? "Enable Accessibility in Settings to toggle Do Not Disturb." : "এর জন্য সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String setBrightness(boolean up, boolean en) {
        return DeviceActionHelper.adjustBrightness(context, up, en);
    }

    public String clickTextOnScreen(String text, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            if (acc.clickByText(text)) {
                return en ? "Tapped '" + text + "'." : "'" + text + "' ক্লিক করেছি।";
            }
            return en ? "Could not find '" + text + "' on screen." : "স্ক্রিনে '" + text + "' বাটনটি খুঁজে পাইনি।";
        }
        return en ? "Please turn on Accessibility in Settings to tap buttons."
                : "বাটন ক্লিক করতে সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String typeOnScreen(String text, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.typeTextInFocusedField(text)) {
            return en ? "Typed: " + text : "লিখে দিয়েছি: " + text;
        }
        return en ? "Could not find an active text box. Ensure Accessibility is enabled."
                : "ইনপুট বক্সে লিখতে পারিনি। সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String readIncomingMessages(boolean en) {
        List<AnuNotificationListenerService.ReplyableMessage> msgs =
                AnuNotificationListenerService.getRecentMessages(3);
        if (!msgs.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (AnuNotificationListenerService.ReplyableMessage m : msgs) {
                if (en) {
                    sb.append(m.sender).append(" said: ").append(m.text).append(". ");
                } else {
                    sb.append(m.sender).append(" লিখেছে: ").append(m.text).append("। ");
                }
            }
            return sb.toString().trim();
        }
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            String summary = acc.readScreenSummary();
            if (!summary.isEmpty()) return summary;
            return en ? "Nothing readable on screen right now." : "স্ক্রিনে কোনো লেখা পাওয়া যায়নি।";
        }
        return en ? "No recent messages. Turn on Notification Access or Accessibility in Settings."
                : "নতুন কোনো মেসেজ নেই। মেসেজ পড়তে সেটিংস থেকে Notification Access চালু করুন।";
    }

    public String replyToMessage(String targetSender, String replyBody, boolean en) {
        if (replyBody == null || replyBody.trim().isEmpty()) {
            return en ? "What reply should I send?" : "রিপ্লাই হিসেবে কী পাঠাবো বলো?";
        }

        String notifRes = AnuNotificationListenerService.replyToNotification(context, targetSender, replyBody);
        if (notifRes != null) {
            return notifRes;
        }

        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.typeAndSendReply(replyBody)) {
            return en ? "Sent reply: \"" + replyBody + "\"" : "রিপ্লাই পাঠিয়েছি: \"" + replyBody + "\"";
        }

        return en ? "No active message or chat box found. Enable Notification Access or Accessibility in Settings."
                : "রিপ্লাই দেওয়ার মতো মেসেজ বা চ্যাট বক্স পাওয়া যায়নি। সেটিংস থেকে Notification Access বা Accessibility চালু করুন।";
    }

    public String scroll(boolean down, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            if (acc.scrollScreen(down)) {
                return en ? (down ? "Scrolled down." : "Scrolled up.")
                        : (down ? "নিচে স্ক্রল করেছি।" : "উপরে স্ক্রল করেছি।");
            }
            return en ? "Could not scroll this screen." : "এই স্ক্রিনটি স্ক্রল করা যায়নি।";
        }
        return en ? "Enable Accessibility in Settings to scroll."
                : "স্ক্রল করতে সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String swipe(AnuAccessibilityService.SwipeDir dir, boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            acc.dispatchSwipe(dir);
            if (en) {
                return dir == AnuAccessibilityService.SwipeDir.LEFT ? "Swiped left." : "Swiped right.";
            }
            return dir == AnuAccessibilityService.SwipeDir.LEFT ? "ডানে সরিয়েছি।" : "বামে সরিয়েছি।";
        }
        return en ? "Enable Accessibility in Settings to swipe."
                : "সোয়াইপ করতে সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String takeScreenshot(boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.takeScreenshot()) {
            return en ? "Screenshot captured." : "স্ক্রিনশট নিয়েছি।";
        }
        return en ? "Enable Accessibility in Settings to take screenshots."
                : "স্ক্রিনশট নিতে সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String openNotifications(boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.openNotifications()) {
            return en ? "Opened notification panel." : "নোটিফিকেশন প্যানেল খুলে দিয়েছি।";
        }
        return en ? "Enable Accessibility in Settings to open notifications."
                : "নোটিফিকেশন খুলতে সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String openQuickSettings(boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.openQuickSettings()) {
            return en ? "Opened Quick Settings." : "কুইক সেটিংস খুলে দিয়েছি।";
        }
        return en ? "Enable Accessibility in Settings to open Quick Settings."
                : "কুইক সেটিংস খুলতে সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String openRecents(boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.openRecents()) {
            return en ? "Opened recent apps." : "রিসেন্ট অ্যাপ তালিকা খুলে দিয়েছি।";
        }
        return en ? "Enable Accessibility in Settings to view recent apps."
                : "রিসেন্ট অ্যাপ দেখতে সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String openPowerMenu(boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.openPowerDialog()) {
            return en ? "Opened power menu." : "পাওয়ার মেনু খুলে দিয়েছি।";
        }
        return en ? "Enable Accessibility in Settings to open power menu."
                : "পাওয়ার মেনু খুলতে সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String splitScreen(boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.toggleSplitScreen()) {
            return en ? "Toggled split screen." : "স্প্লিট স্ক্রিন চালু করেছি।";
        }
        return en ? "Enable Accessibility in Settings for split screen."
                : "স্প্লিট স্ক্রিনের জন্য সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String lockScreen(boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.lockScreen()) {
            return en ? "Screen locked." : "স্ক্রিন লক করেছি।";
        }
        return en ? "Enable Accessibility in Settings to lock screen."
                : "স্ক্রিন লক করতে সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String goHome(boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            acc.performHome();
            return en ? "Returned to home screen." : "হোম স্ক্রিনে ফিরে এসেছি।";
        }
        return DeviceActionHelper.goHomeIntent(context, en);
    }

    public String goBack(boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            acc.performBack();
            return en ? "Went back, Boss." : "পেছনে চলে এলাম, বস।";
        }
        return en ? "Enable Accessibility in Settings to go back."
                : "ব্যাক করার জন্য সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String toggleVisionMouse(boolean enable, boolean en) {
        if (!enable) {
            context.stopService(new Intent(context, com.herabarman.anuai.vision.AnuVisionCursorService.class));
            return en ? "Eye and hand mouse cursor turned off, Boss."
                    : "চোখ ও হাতের ইশারার মাউস কার্সর বন্ধ করেছি, বস।";
        }
        boolean hasCam = androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED;
        if (!hasCam) {
            return en ? "Grant Camera permission in Settings to use eye and hand control, Boss."
                    : "চোখ ও হাতের ইশারা বুঝতে সেটিংস থেকে ক্যামেরা পারমিশন দিন, বস।";
        }
        if (!Settings.canDrawOverlays(context)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return en ? "Enable Display over other apps to show the mouse pointer, Boss."
                    : "মাউস কার্সর দেখাতে Display over other apps অনুমতি চালু করুন, বস।";
        }
        Intent svc = new Intent(context, com.herabarman.anuai.vision.AnuVisionCursorService.class);
        androidx.core.content.ContextCompat.startForegroundService(context, svc);
        return en ? "Vision Mouse cursor is live! Move your head or hand to steer, wink or pinch to click, Boss."
                : "ভিশন মাউস চালু করে দিয়েছি, বস! মাথা বা হাত নাড়ালে মাউস চলবে, বাম চোখ টিপলে বা দুবার পলক ফেললে ক্লিক হবে!";
    }

    public String doubleTapCenter(boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            android.util.DisplayMetrics dm = context.getResources().getDisplayMetrics();
            acc.doubleTapAt(dm.widthPixels * 0.5f, dm.heightPixels * 0.5f);
            return en ? "Double tapped, Boss." : "ডাবল ক্লিক করে দিয়েছি, বস!";
        }
        return en ? "Enable Accessibility in Settings first." : "এর জন্য সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String longPressCenter(boolean en) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            android.util.DisplayMetrics dm = context.getResources().getDisplayMetrics();
            acc.longPressAt(dm.widthPixels * 0.5f, dm.heightPixels * 0.5f);
            return en ? "Long pressed, Boss." : "চাপ দিয়ে ধরে রেখেছি, বস!";
        }
        return en ? "Enable Accessibility in Settings first." : "এর জন্য সেটিংস থেকে Accessibility চালু করুন।";
    }

    public String navigateAnywhere(String destinationRaw, boolean en) {
        if (destinationRaw == null || destinationRaw.trim().isEmpty()) {
            return en ? "Where should I take you, Boss?" : "কোথায় নিয়ে যাবো বলো, বস?";
        }
        String dest = destinationRaw.trim();
        String lower = dest.toLowerCase(java.util.Locale.ROOT);

        // 1. System screens
        String settingsAction = matchSystemSettingsAction(lower);
        if (settingsAction != null) {
            try {
                Intent i = new Intent(settingsAction);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(i);
                return en ? "Taking you to " + dest + ", Boss." : dest + "-এ নিয়ে গেলাম, বস!";
            } catch (Exception ignored) {}
        }

        // 2. Web URLs
        if (lower.startsWith("http://") || lower.startsWith("https://")
                || lower.endsWith(".com") || lower.endsWith(".org") || lower.endsWith(".net")
                || lower.endsWith(".bd") || lower.endsWith(".in")) {
            String url = (lower.startsWith("http://") || lower.startsWith("https://")) ? dest : "https://" + dest;
            try {
                Intent web = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
                web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(web);
                return en ? "Opening " + dest + ", Boss." : dest + " খুলে দিয়েছি, বস!";
            } catch (Exception ignored) {}
        }

        // 3. Installed app launch
        String appResult = DeviceActionHelper.openAppByName(context, dest, en);
        if (!appResult.contains("খুঁজে পাইনি") && !appResult.contains("Could not find")) {
            return appResult;
        }

        // 4. Button / tab / option right on the current screen
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.clickByText(dest)) {
            return en ? "Navigated to '" + dest + "', Boss." : "'" + dest + "'-এ ঢুকে পড়েছি, বস!";
        }

        return appResult;
    }

    private String matchSystemSettingsAction(String lower) {
        if (lower.contains("accessibility") || lower.contains("অ্যাক্সেসিবিলিটি")) return Settings.ACTION_ACCESSIBILITY_SETTINGS;
        if (lower.contains("display") || lower.contains("ডিসপ্লে") || lower.contains("স্ক্রিন")) return Settings.ACTION_DISPLAY_SETTINGS;
        if (lower.contains("sound") || lower.contains("সাউন্ড") || lower.contains("অডিও")) return Settings.ACTION_SOUND_SETTINGS;
        if (lower.contains("battery") || lower.contains("ব্যাটারি")) return Intent.ACTION_POWER_USAGE_SUMMARY;
        if (lower.contains("storage") || lower.contains("স্টোরেজ")) return Settings.ACTION_INTERNAL_STORAGE_SETTINGS;
        if (lower.contains("security") || lower.contains("সিকিউরিটি") || lower.contains("লক")) return Settings.ACTION_SECURITY_SETTINGS;
        if (lower.contains("language") || lower.contains("ভাষা")) return Settings.ACTION_LOCALE_SETTINGS;
        if (lower.contains("apps") || lower.contains("অ্যাপস")) return Settings.ACTION_APPLICATION_SETTINGS;
        if (lower.contains("developer") || lower.contains("ডেভেলপার")) return Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS;
        if (lower.contains("date") || lower.contains("তারিখ") || lower.contains("সময়")) return Settings.ACTION_DATE_SETTINGS;
        if (lower.contains("setting") || lower.contains("সেটিংস")) return Settings.ACTION_SETTINGS;
        return null;
    }
}
