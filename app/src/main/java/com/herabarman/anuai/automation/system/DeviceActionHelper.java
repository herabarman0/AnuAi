package com.herabarman.anuai.automation.system;

import android.app.ActivityManager;
import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.AlarmClock;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.KeyEvent;
import com.herabarman.anuai.automation.accessibility.AnuAccessibilityService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DeviceActionHelper {

    private static final Map<String, String> APP_ALIASES = new HashMap<>();
    static {
        APP_ALIASES.put("ইউটিউব", "youtube");
        APP_ALIASES.put("হোয়াটসঅ্যাপ", "whatsapp");
        APP_ALIASES.put("হোয়াটসঅ্যাপ", "whatsapp");
        APP_ALIASES.put("ফেসবুক", "facebook");
        APP_ALIASES.put("মেসেঞ্জার", "messenger");
        APP_ALIASES.put("ইনস্টাগ্রাম", "instagram");
        APP_ALIASES.put("ক্যামেরা", "camera");
        APP_ALIASES.put("সেটিংস", "settings");
        APP_ALIASES.put("গ্যালারি", "gallery");
        APP_ALIASES.put("ক্রোম", "chrome");
        APP_ALIASES.put("ম্যাপস", "maps");
        APP_ALIASES.put("প্লে স্টোর", "play store");
        APP_ALIASES.put("ক্যালকুলেটর", "calculator");
        APP_ALIASES.put("ঘড়ি", "clock");
        APP_ALIASES.put("ঘড়ি", "clock");
        APP_ALIASES.put("ফোন", "phone");
        APP_ALIASES.put("ডায়ালার", "phone");
    }

    private static final Map<String, String[]> CONTACT_ALIASES = new HashMap<>();
    static {
        CONTACT_ALIASES.put("মা", new String[]{"ma", "maa", "mom", "mother", "ammu", "আম্মু"});
        CONTACT_ALIASES.put("আম্মু", new String[]{"ammu", "ma", "maa", "mom"});
        CONTACT_ALIASES.put("বাবা", new String[]{"baba", "dad", "father", "abbu", "আব্বু"});
        CONTACT_ALIASES.put("আব্বু", new String[]{"abbu", "baba", "dad"});
        CONTACT_ALIASES.put("ভাই", new String[]{"bhai", "bro", "brother", "dada"});
        CONTACT_ALIASES.put("বোন", new String[]{"bon", "sis", "sister", "apu", "didi"});
        CONTACT_ALIASES.put("দিদি", new String[]{"didi", "di", "sister"});
        CONTACT_ALIASES.put("দাদা", new String[]{"dada", "da", "brother"});
    }

    public static String toggleFlashlight(Context context, boolean on, boolean en) {
        try {
            CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
            if (cm != null && cm.getCameraIdList().length > 0) {
                cm.setTorchMode(cm.getCameraIdList()[0], on);
                return en ? (on ? "Flashlight turned on." : "Flashlight turned off.")
                        : (on ? "ফ্ল্যাশলাইট জ্বালিয়ে দিয়েছি।" : "ফ্ল্যাশলাইট বন্ধ করেছি।");
            }
        } catch (Exception e) {
            return en ? "Could not control flashlight." : "ফ্ল্যাশলাইট নিয়ন্ত্রণ করা যায়নি।";
        }
        return en ? "Flashlight not available." : "ফ্ল্যাশলাইট পাওয়া যায়নি।";
    }

    public static String adjustVolume(Context context, boolean up, boolean en) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
            );
            return en ? (up ? "Volume increased." : "Volume decreased.")
                    : (up ? "সাউন্ড বাড়িয়েছি।" : "সাউন্ড কমিয়েছি।");
        }
        return en ? "Could not change volume." : "ভলিউম পরিবর্তন করা যায়নি।";
    }

    public static String muteVolume(Context context, boolean mute, boolean en) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    mute ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE,
                    AudioManager.FLAG_SHOW_UI);
            return en ? (mute ? "Media muted." : "Media unmuted.")
                    : (mute ? "মিডিয়া সাউন্ড মিউট করেছি।" : "মিডিয়া সাউন্ড আনমিউট করেছি।");
        }
        return en ? "Could not update mute state." : "মিউট পরিবর্তন করা যায়নি।";
    }

    public static String adjustBrightness(Context context, boolean up, boolean en) {
        if (Settings.System.canWrite(context)) {
            try {
                int current = Settings.System.getInt(context.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
                int next = up ? Math.min(255, current + 45) : Math.max(15, current - 45);
                Settings.System.putInt(context.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                Settings.System.putInt(context.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, next);
                return en ? (up ? "Brightness increased." : "Brightness decreased.")
                        : (up ? "স্ক্রিনের আলো বাড়িয়েছি।" : "স্ক্রিনের আলো কমিয়েছি।");
            } catch (Exception ignored) {}
        }
        Intent intent = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return en ? "Opened display settings for brightness." : "ব্রাইটনেস কন্ট্রোলের জন্য ডিসপ্লে সেটিংস খুলে দিয়েছি।";
    }

    public static String controlMedia(Context context, int keyCode, String actionLabel) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            long now = SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
            return actionLabel;
        }
        return "Media control failed.";
    }

    public static String playSongOrVideo(Context context, String songQuery, boolean en) {
        if (songQuery == null || songQuery.trim().isEmpty()) {
            return controlMedia(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    en ? "Toggled media playback." : "গান প্লে বা পজ করেছি।");
        }
        String query = songQuery.trim();
        PackageManager pm = context.getPackageManager();

        if (isPackageInstalled(pm, "com.google.android.youtube")) {
            Intent ytIntent = new Intent(Intent.ACTION_SEARCH);
            ytIntent.setPackage("com.google.android.youtube");
            ytIntent.putExtra("query", query);
            ytIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                context.startActivity(ytIntent);
                AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
                if (acc != null) {
                    acc.clickFirstPlayableResultDelayed(2300);
                    return en ? "Searching and playing '" + query + "' on YouTube."
                            : "ইউটিউবে '" + query + "' খুঁজে চালু করছি।";
                }
                return en ? "Searched '" + query + "' on YouTube." : "ইউটিউবে '" + query + "' খুঁজে দিয়েছি।";
            } catch (Exception ignored) {}
        }

        Intent mediaIntent = new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
        mediaIntent.putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*");
        mediaIntent.putExtra(SearchManager.QUERY, query);
        mediaIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (mediaIntent.resolveActivity(pm) != null) {
            try {
                context.startActivity(mediaIntent);
                return en ? "Playing '" + query + "'." : "'" + query + "' গানটি চালু করছি।";
            } catch (Exception ignored) {}
        }

        Intent webIntent = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query)));
        webIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(webIntent);
            return en ? "Opened search results for '" + query + "'." : "'" + query + "' খুঁজে দিয়েছি।";
        } catch (Exception e) {
            return en ? "No music or video player found." : "গান চালু করার অ্যাপ পাওয়া যায়নি।";
        }
    }

    private static boolean isPackageInstalled(PackageManager pm, String pkg) {
        try {
            pm.getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    public static String searchWeb(Context context, String query, boolean en) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return en ? "What would you like me to search, Boss?" : "কী সার্চ করবো বলো বস?";
        }
        try {
            Intent searchIntent = new Intent(Intent.ACTION_WEB_SEARCH);
            searchIntent.putExtra(SearchManager.QUERY, q);
            searchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(searchIntent);
            return en ? "Searching for '" + q + "', Boss!" : "'" + q + "' গুগলে খুঁজে দিচ্ছি বস!";
        } catch (Exception ignored) {
            try {
                Intent browserIntent = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)));
                browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(browserIntent);
                return en ? "Opened search for '" + q + "', Boss!" : "'" + q + "' ব্রাউজারে খুঁজে দিচ্ছি বস!";
            } catch (Exception e) {
                return en ? "Could not open browser for search." : "সার্চ করার জন্য ব্রাউজার খোলা যায়নি।";
            }
        }
    }

    public static String setAlarmFromText(Context context, String text, boolean en) {
        String normalized = normalizeBengaliDigits(text);
        List<Integer> nums = extractNumbers(normalized);
        int hour = nums.isEmpty() ? 7 : Math.min(23, Math.max(0, nums.get(0)));
        int minute = nums.size() > 1 ? Math.min(59, Math.max(0, nums.get(1))) : 0;
        if ((text.contains("বিকাল") || text.contains("সন্ধ্যা") || text.contains("রাত")
                || text.toLowerCase(Locale.ROOT).contains("pm")) && hour < 12) {
            hour += 12;
        }

        Intent intent = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Anu Alarm")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
            return en ? String.format(Locale.US, "Alarm set for %02d:%02d.", hour, minute)
                    : String.format(Locale.getDefault(), "%02d:%02d-এ অ্যালার্ম সেট করেছি।", hour, minute);
        } catch (Exception e) {
            return en ? "Clock app not found." : "অ্যালার্ম অ্যাপ পাওয়া যায়নি।";
        }
    }

    public static String setTimerFromText(Context context, String text, boolean en) {
        String normalized = normalizeBengaliDigits(text);
        List<Integer> nums = extractNumbers(normalized);
        int val = nums.isEmpty() ? 5 : Math.max(1, nums.get(0));
        boolean isSeconds = text.contains("সেকেন্ড") || text.toLowerCase(Locale.ROOT).contains("sec");
        int seconds = isSeconds ? val : val * 60;

        Intent intent = new Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Anu Timer")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
            if (en) {
                return isSeconds ? "Timer set for " + val + " seconds." : "Timer set for " + val + " minutes.";
            }
            return isSeconds ? val + " সেকেন্ডের টাইমার চালু করেছি।" : val + " মিনিটের টাইমার চালু করেছি।";
        } catch (Exception e) {
            return en ? "Could not set timer." : "টাইমার সেট করা যায়নি।";
        }
    }

    public static String getBatteryStatus(Context context, boolean en) {
        IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = context.registerReceiver(null, ifilter);
        if (batteryStatus != null) {
            int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
            if (level >= 0 && scale > 0) {
                int pct = (level * 100) / scale;
                if (en) {
                    return isCharging
                            ? "Battery is at " + pct + "% and charging."
                            : "Battery is at " + pct + "%.";
                }
                return isCharging
                        ? "ফোনে এখন " + pct + "% চার্জ আছে এবং চার্জিং চলছে।"
                        : "ফোনে এখন " + pct + "% চার্জ আছে।";
            }
        }
        return en ? "Battery info unavailable." : "ব্যাটারির তথ্য পাওয়া যায়নি।";
    }

    public static String getFullDeviceStatus(Context context, boolean en) {
        String battery = getBatteryStatus(context, en);
        String ramInfo = "";
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                double availGb = mi.availMem / (1024.0 * 1024.0 * 1024.0);
                double totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
                ramInfo = en
                        ? String.format(Locale.US, " Free RAM: %.1f GB of %.1f GB.", availGb, totalGb)
                        : String.format(Locale.US, " খালি র‍্যাম %.1f GB / %.1f GB।", availGb, totalGb);
            }
        } catch (Exception ignored) {}

        String storageInfo = "";
        try {
            StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
            double freeGb = (stat.getAvailableBlocksLong() * stat.getBlockSizeLong()) / (1024.0 * 1024.0 * 1024.0);
            storageInfo = en
                    ? String.format(Locale.US, " Free storage: %.1f GB.", freeGb)
                    : String.format(Locale.US, " ফাঁকা স্টোরেজ %.1f GB।", freeGb);
        } catch (Exception ignored) {}

        return battery + ramInfo + storageInfo;
    }

    public static String openAppByName(Context context, String appNameQuery, boolean en) {
        if (appNameQuery == null || appNameQuery.trim().isEmpty()) {
            return en ? "Which app would you like me to open?" : "কোন অ্যাপটি খুলবো বলো?";
        }
        String query = appNameQuery.toLowerCase(Locale.ROOT).trim();
        for (Map.Entry<String, String> entry : APP_ALIASES.entrySet()) {
            if (query.contains(entry.getKey())) {
                query = entry.getValue();
                break;
            }
        }

        PackageManager pm = context.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);

        for (ApplicationInfo app : apps) {
            String label = pm.getApplicationLabel(app).toString().toLowerCase(Locale.ROOT);
            if (label.contains(query) || app.packageName.toLowerCase(Locale.ROOT).contains(query)) {
                Intent launch = pm.getLaunchIntentForPackage(app.packageName);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(launch);
                    CharSequence appLabel = pm.getApplicationLabel(app);
                    return en ? "Opened " + appLabel + "." : appLabel + " খুলে দিয়েছি।";
                }
            }
        }
        return en ? "Could not find " + appNameQuery + " on your phone."
                : appNameQuery + " অ্যাপটি ফোনে খুঁজে পাইনি।";
    }

    public static String callContactOrNumber(Context context, String query, boolean en) {
        if (query == null || query.trim().isEmpty()) {
            return en ? "Who should I call, or what number?" : "কাকে কল করবো বা কোন নম্বর দেবো বলো?";
        }

        String lower = query.toLowerCase(Locale.ROOT).trim();

        if (lower.contains("শেষ কল") || lower.contains("আবার কল") || lower.contains("redial")
                || lower.contains("last call") || lower.contains("last number")
                || lower.contains("মিসড কল") || lower.contains("missed")) {
            boolean missedOnly = lower.contains("মিসড") || lower.contains("missed");
            return callFromCallLog(context, missedOnly, en);
        }

        if (lower.contains("স্ক্রিনের নম্বর") || lower.contains("screen number") || lower.contains("number on screen")) {
            AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
            if (acc != null) {
                String screenNum = acc.findPhoneNumberOnScreen();
                if (screenNum != null) {
                    return dialNumber(context, screenNum, screenNum, en);
                }
            }
            return en ? "No phone number found on screen." : "স্ক্রিনে কোনো ফোন নম্বর খুঁজে পাইনি।";
        }

        String normalized = normalizeBengaliDigits(query);
        String digits = normalized.replaceAll("[^0-9+*#]", "");
        if (digits.length() >= 3) {
            return dialNumber(context, digits, digits, en);
        }

        List<String> searchTerms = new ArrayList<>();
        searchTerms.add(lower);
        for (Map.Entry<String, String[]> entry : CONTACT_ALIASES.entrySet()) {
            if (lower.contains(entry.getKey())) {
                for (String a : entry.getValue()) searchTerms.add(a);
            }
        }
        String transliterated = transliterateBengaliToLatin(lower);
        if (!transliterated.isEmpty() && !transliterated.equals(lower)) {
            searchTerms.add(transliterated);
        }

        try (Cursor cursor = context.getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                },
                null, null, null)) {
            if (cursor != null) {
                String bestName = null;
                String bestNumber = null;
                int bestScore = 0;

                while (cursor.moveToNext()) {
                    String name = cursor.getString(0);
                    String number = cursor.getString(1);
                    if (name == null || number == null) continue;
                    String nameLower = name.toLowerCase(Locale.ROOT).trim();

                    for (String term : searchTerms) {
                        if (nameLower.equals(term)) {
                            bestScore = 100;
                            bestName = name;
                            bestNumber = number;
                            break;
                        } else if (nameLower.startsWith(term) && bestScore < 80) {
                            bestScore = 80;
                            bestName = name;
                            bestNumber = number;
                        } else if (nameLower.contains(term) && bestScore < 60) {
                            bestScore = 60;
                            bestName = name;
                            bestNumber = number;
                        } else if (term.length() >= 3 && consonantSkeleton(nameLower).contains(consonantSkeleton(term))
                                && bestScore < 40) {
                            bestScore = 40;
                            bestName = name;
                            bestNumber = number;
                        }
                    }
                    if (bestScore == 100) break;
                }

                if (bestNumber != null) {
                    return dialNumber(context, bestNumber, bestName, en);
                }
            }
        } catch (SecurityException e) {
            return en ? "Please grant Contacts permission in Settings." : "কন্টাক্টস পড়ার পারমিশন দেওয়া নেই।";
        } catch (Exception ignored) {}

        AnuAccessibilityService acc = AnuAccessibilityService.getInstance();
        if (acc != null) {
            String screenNum = acc.findPhoneNumberOnScreen();
            if (screenNum != null) {
                return dialNumber(context, screenNum, screenNum, en);
            }
        }

        return en ? "Could not find '" + query + "' in contacts."
                : "'" + query + "' নামে কোনো নম্বর কন্টাক্টসে পাইনি।";
    }

    private static String callFromCallLog(Context context, boolean missedOnly, boolean en) {
        try (Cursor c = context.getContentResolver().query(
                CallLog.Calls.CONTENT_URI,
                new String[]{CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE},
                missedOnly ? CallLog.Calls.TYPE + " = ?" : null,
                missedOnly ? new String[]{String.valueOf(CallLog.Calls.MISSED_TYPE)} : null,
                CallLog.Calls.DATE + " DESC")) {
            if (c != null && c.moveToFirst()) {
                String number = c.getString(0);
                String name = c.getString(1);
                String label = (name != null && !name.isEmpty()) ? name : number;
                return dialNumber(context, number, label, en);
            }
        } catch (SecurityException e) {
            return en ? "Call log permission is not granted." : "কল লগ পড়ার পারমিশন দেওয়া নেই।";
        } catch (Exception ignored) {}
        return en ? (missedOnly ? "No missed calls found." : "No recent calls found.")
                : (missedOnly ? "কোনো মিসড কল পাওয়া যায়নি।" : "সাম্প্রতিক কোনো কল পাওয়া যায়নি।");
    }

    public static String openWhatsAppWithText(Context context, String message, boolean en) {
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.setPackage("com.whatsapp");
        sendIntent.putExtra(Intent.EXTRA_TEXT, message == null ? "" : message);
        sendIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(sendIntent);
            return en ? "Opened WhatsApp message composer." : "হোয়াটসঅ্যাপে মেসেজ পাঠানোর স্ক্রিন খুলে দিয়েছি।";
        } catch (Exception e) {
            return en ? "WhatsApp is not installed." : "হোয়াটসঅ্যাপ পাওয়া যায়নি।";
        }
    }

    public static String sendSmsIntent(Context context, String message, boolean en) {
        Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"));
        intent.putExtra("sms_body", message == null ? "" : message);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
            return en ? "Opened SMS composer." : "এসএমএস কম্পোজার খুলে দিয়েছি।";
        } catch (Exception e) {
            return en ? "Could not open Messages app." : "মেসেজ অ্যাপ খোলা যায়নি।";
        }
    }

    private static String dialNumber(Context context, String number, String displayName, boolean en) {
        Intent intent = new Intent(Intent.ACTION_CALL);
        intent.setData(Uri.parse("tel:" + number.replaceAll("[^0-9+*#]", "")));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
            return en ? "Calling " + displayName + "." : displayName + "-কে কল করছি।";
        } catch (SecurityException e) {
            Intent dial = new Intent(Intent.ACTION_DIAL);
            dial.setData(Uri.parse("tel:" + number.replaceAll("[^0-9+*#]", "")));
            dial.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(dial);
            return en ? "Opened dialer for " + displayName + "." : displayName + "-এর ডায়ালার খুলে দিয়েছি।";
        }
    }

    public static String goHomeIntent(Context context, boolean en) {
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(home);
        return en ? "Returned to home screen." : "হোম স্ক্রিনে চলে এসেছি।";
    }

    public static String normalizeBengaliDigits(String input) {
        if (input == null) return "";
        return input.replace('০', '0').replace('১', '1').replace('২', '2')
                .replace('৩', '3').replace('৪', '4').replace('৫', '5')
                .replace('৬', '6').replace('৭', '7').replace('৮', '8').replace('৯', '9');
    }

    public static String transliterateBengaliToLatin(String input) {
        if (input == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case 'অ': out.append("o"); break;
                case 'আ': case 'া': out.append("a"); break;
                case 'ই': case 'ঈ': case 'ি': case 'ী': out.append("i"); break;
                case 'উ': case 'ঊ': case 'ু': case 'ূ': out.append("u"); break;
                case 'এ': case 'ে': out.append("e"); break;
                case 'ও': case 'ো': out.append("o"); break;
                case 'ক': out.append("k"); break;
                case 'খ': out.append("kh"); break;
                case 'গ': out.append("g"); break;
                case 'ঘ': out.append("gh"); break;
                case 'চ': out.append("ch"); break;
                case 'ছ': out.append("chh"); break;
                case 'জ': case 'য': out.append("j"); break;
                case 'ঝ': out.append("jh"); break;
                case 'ট': case 'ত': out.append("t"); break;
                case 'ঠ': case 'থ': out.append("th"); break;
                case 'ড': case 'দ': out.append("d"); break;
                case 'ঢ': case 'ধ': out.append("dh"); break;
                case 'ন': case 'ণ': out.append("n"); break;
                case 'প': out.append("p"); break;
                case 'ফ': out.append("f"); break;
                case 'ব': out.append("b"); break;
                case 'ভ': out.append("bh"); break;
                case 'ম': out.append("m"); break;
                case 'র': case 'ড়': case 'ঢ়': out.append("r"); break;
                case 'ল': out.append("l"); break;
                case 'শ': case 'ষ': out.append("sh"); break;
                case 'স': out.append("s"); break;
                case 'হ': out.append("h"); break;
                case 'য়': out.append("y"); break;
                case 'ং': out.append("ng"); break;
                case '্': break;
                default: out.append(c); break;
            }
        }
        return out.toString().trim();
    }

    private static String consonantSkeleton(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[aeiou\\s\\-_]", "");
    }

    private static List<Integer> extractNumbers(String text) {
        List<Integer> list = new ArrayList<>();
        Matcher m = Pattern.compile("\\d+").matcher(text);
        while (m.find()) {
            try {
                list.add(Integer.parseInt(m.group()));
            } catch (NumberFormatException ignored) {}
        }
        return list;
    }
}
