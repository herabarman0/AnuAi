package com.herabarman.anuai.core.hybrid;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import com.herabarman.anuai.automation.accessibility.AnuAccessibilityService;
import com.herabarman.anuai.automation.shizuku.ShizukuHelper;
import com.herabarman.anuai.automation.system.DeviceActionHelper;

public class HybridControlManager {

    private final Context context;

    public HybridControlManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public String getActiveModeLabel() {
        boolean shizuku = ShizukuHelper.isShizukuAvailable();
        boolean acc = AnuAccessibilityService.isConnected();
        if (shizuku && acc) return "হাইব্রিড কন্ট্রোল";
        if (shizuku) return "Shizuku সক্রিয়";
        if (acc) return "অ্যাক্সেসিবিলিটি সক্রিয়";
        return "স্ট্যান্ডার্ড কন্ট্রোল";
    }

    public String setWifi(boolean enable) {
        if (ShizukuHelper.isShizukuAvailable()) {
            ShizukuHelper.runCommand("svc wifi " + (enable ? "enable" : "disable"));
            return enable ? "ওয়াইফাই চালু করেছি।" : "ওয়াইফাই বন্ধ করেছি।";
        }
        Intent intent = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ? new Intent(Settings.Panel.ACTION_WIFI)
                : new Intent(Settings.ACTION_WIFI_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return "ওয়াইফাই সেটিংস খুলে দিয়েছি।";
    }

    public String setMobileData(boolean enable) {
        if (ShizukuHelper.isShizukuAvailable()) {
            ShizukuHelper.runCommand("svc data " + (enable ? "enable" : "disable"));
            return enable ? "মোবাইল ডাটা চালু করেছি।" : "মোবাইল ডাটা বন্ধ করেছি।";
        }
        Intent intent = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ? new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                : new Intent(Settings.ACTION_DATA_ROAMING_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return "ইন্টারনেট সেটিংস খুলে দিয়েছি।";
    }

    public String setBluetooth(boolean enable) {
        if (ShizukuHelper.isShizukuAvailable()) {
            ShizukuHelper.runCommand("cmd bluetooth_manager " + (enable ? "enable" : "disable"));
            return enable ? "ব্লুটুথ চালু করেছি।" : "ব্লুটুথ বন্ধ করেছি।";
        }
        Intent intent = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return "ব্লুটুথ সেটিংস খুলে দিয়েছি।";
    }

    public String setBrightness(boolean up) {
        if (ShizukuHelper.isShizukuAvailable()) {
            String cur = ShizukuHelper.runCommand("settings get system screen_brightness");
            int val = 128;
            try {
                if (cur != null) val = Integer.parseInt(cur.trim());
            } catch (NumberFormatException ignored) {}
            int next = up ? Math.min(255, val + 50) : Math.max(15, val - 50);
            ShizukuHelper.runCommand("settings put system screen_brightness_mode 0");
            ShizukuHelper.runCommand("settings put system screen_brightness " + next);
            return up ? "স্ক্রিনের আলো বাড়িয়েছি।" : "স্ক্রিনের আলো কমিয়েছি।";
        }
        return DeviceActionHelper.adjustBrightness(context, up);
    }

    public String clickTextOnScreen(String text) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.clickByText(text)) {
            return "'" + text + "' ক্লিক করেছি।";
        }
        return "স্ক্রিনে '" + text + "' খুঁজে পাইনি, অথবা Accessibility চালু নেই।";
    }

    public String typeOnScreen(String text) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.typeTextInFocusedField(text)) {
            return "লিখে দিয়েছি: " + text;
        }
        return "ইনপুট বক্সে লিখতে পারিনি। Accessibility চালু আছে কি না দেখুন।";
    }

    public String scroll(boolean down) {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            acc.scrollScreen(down);
            return down ? "নিচে স্ক্রল করেছি।" : "উপরে স্ক্রল করেছি।";
        }
        return "স্ক্রল করতে Accessibility চালু করুন।";
    }

    public String takeScreenshot() {
        if (ShizukuHelper.isShizukuAvailable()) {
            ShizukuHelper.runCommand("input keyevent 120");
            return "স্ক্রিনশট নিয়েছি।";
        }
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.takeScreenshot()) {
            return "স্ক্রিনশট নিয়েছি।";
        }
        return "স্ক্রিনশট নিতে Accessibility অথবা Shizuku চালু করুন।";
    }

    public String openNotifications() {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.openNotifications()) {
            return "নোটিফিকেশন প্যানেল খুলে দিয়েছি।";
        }
        if (ShizukuHelper.isShizukuAvailable()) {
            ShizukuHelper.runCommand("cmd statusbar expand-notifications");
            return "নোটিফিকেশন প্যানেল খুলে দিয়েছি।";
        }
        return "নোটিফিকেশন খুলতে Accessibility অথবা Shizuku চালু করুন।";
    }

    public String openQuickSettings() {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.openQuickSettings()) {
            return "কুইক সেটিংস খুলে দিয়েছি।";
        }
        if (ShizukuHelper.isShizukuAvailable()) {
            ShizukuHelper.runCommand("cmd statusbar expand-settings");
            return "কুইক সেটিংস খুলে দিয়েছি।";
        }
        return "কুইক সেটিংস খুলতে Accessibility অথবা Shizuku চালু করুন।";
    }

    public String openRecents() {
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null && acc.openRecents()) {
            return "রিসেন্ট অ্যাপ তালিকা খুলে দিয়েছি।";
        }
        if (ShizukuHelper.isShizukuAvailable()) {
            ShizukuHelper.runCommand("input keyevent 187");
            return "রিসেন্ট অ্যাপ তালিকা খুলে দিয়েছি।";
        }
        return "রিসেন্ট অ্যাপ দেখতে Accessibility অথবা Shizuku চালু করুন।";
    }

    public String lockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
            if (acc != null && acc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)) {
                return "স্ক্রিন লক করেছি।";
            }
        }
        if (ShizukuHelper.isShizukuAvailable()) {
            ShizukuHelper.runCommand("input keyevent 26");
            return "স্ক্রিন লক করেছি।";
        }
        return "স্ক্রিন লক করতে Accessibility অথবা Shizuku চালু করুন।";
    }

    public String goHome() {
        if (ShizukuHelper.isShizukuAvailable()) {
            ShizukuHelper.runCommand("input keyevent 3");
            return "হোম স্ক্রিনে ফিরে এসেছি।";
        }
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            acc.performHome();
            return "হোম স্ক্রিনে ফিরে এসেছি।";
        }
        return DeviceActionHelper.goHomeIntent(context);
    }

    public String goBack() {
        if (ShizukuHelper.isShizukuAvailable()) {
            ShizukuHelper.runCommand("input keyevent 4");
            return "পেছনে গিয়েছি।";
        }
        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            acc.performBack();
            return "পেছনে গিয়েছি।";
        }
        return "ব্যাক করার জন্য Accessibility অথবা Shizuku চালু করুন।";
    }
}
