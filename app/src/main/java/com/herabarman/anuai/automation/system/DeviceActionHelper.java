package com.herabarman.anuai.automation.system;

import android.app.ActivityManager;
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
import android.provider.ContactsContract;
import android.provider.Settings;
import android.view.KeyEvent;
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
    }

    public static String toggleFlashlight(Context context, boolean on) {
        try {
            CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
            if (cm != null && cm.getCameraIdList().length > 0) {
                cm.setTorchMode(cm.getCameraIdList()[0], on);
                return on ? "ফ্ল্যাশলাইট জ্বালিয়ে দিয়েছি।" : "ফ্ল্যাশলাইট বন্ধ করেছি।";
            }
        } catch (Exception e) {
            return "ফ্ল্যাশলাইট নিয়ন্ত্রণ করা যায়নি।";
        }
        return "ফ্ল্যাশলাইট পাওয়া যায়নি।";
    }

    public static String adjustVolume(Context context, boolean up) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
            );
            return up ? "সাউন্ড বাড়িয়েছি।" : "সাউন্ড কমিয়েছি।";
        }
        return "ভলিউম পরিবর্তন করা যায়নি।";
    }

    public static String muteVolume(Context context) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
            return "মিডিয়া সাউন্ড মিউট করেছি।";
        }
        return "মিউট করা যায়নি।";
    }

    public static String adjustBrightness(Context context, boolean up) {
        if (Settings.System.canWrite(context)) {
            try {
                int current = Settings.System.getInt(context.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
                int next = up ? Math.min(255, current + 45) : Math.max(15, current - 45);
                Settings.System.putInt(context.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                Settings.System.putInt(context.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, next);
                return up ? "স্ক্রিনের আলো বাড়িয়েছি।" : "স্ক্রিনের আলো কমিয়েছি।";
            } catch (Exception ignored) {}
        }
        Intent intent = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return "ব্রাইটনেস কন্ট্রোলের জন্য ডিসপ্লে সেটিংস খুলে দিয়েছি।";
    }

    public static String controlMedia(Context context, int keyCode, String actionLabel) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            long now = SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
            return actionLabel;
        }
        return "মিডিয়া কন্ট্রোল করা যায়নি।";
    }

    public static String setAlarmFromText(Context context, String text) {
        String normalized = normalizeBengaliDigits(text);
        List<Integer> nums = extractNumbers(normalized);
        int hour = nums.isEmpty() ? 7 : Math.min(23, Math.max(0, nums.get(0)));
        int minute = nums.size() > 1 ? Math.min(59, Math.max(0, nums.get(1))) : 0;
        if ((text.contains("বিকাল") || text.contains("সন্ধ্যা") || text.contains("রাত") || text.toLowerCase(Locale.ROOT).contains("pm"))
                && hour < 12) {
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
            return String.format(Locale.getDefault(), "%02d:%02d-এ অ্যালার্ম সেট করেছি।", hour, minute);
        } catch (Exception e) {
            return "অ্যালার্ম অ্যাপ পাওয়া যায়নি।";
        }
    }

    public static String setTimerFromText(Context context, String text) {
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
            return isSeconds ? val + " সেকেন্ডের টাইমার চালু করেছি।" : val + " মিনিটের টাইমার চালু করেছি।";
        } catch (Exception e) {
            return "টাইমার সেট করা যায়নি।";
        }
    }

    public static String getBatteryStatus(Context context) {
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
                return isCharging
                        ? "ফোনে এখন " + pct + "% চার্জ আছে এবং চার্জিং চলছে।"
                        : "ফোনে এখন " + pct + "% চার্জ আছে।";
            }
        }
        return "ব্যাটারির তথ্য পাওয়া যায়নি।";
    }

    public static String getFullDeviceStatus(Context context) {
        String battery = getBatteryStatus(context);
        String ramInfo = "";
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                double availGb = mi.availMem / (1024.0 * 1024.0 * 1024.0);
                double totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
                ramInfo = String.format(Locale.US, " খালি র‍্যাম %.1f GB / %.1f GB।", availGb, totalGb);
            }
        } catch (Exception ignored) {}

        String storageInfo = "";
        try {
            StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
            double freeGb = (stat.getAvailableBlocksLong() * stat.getBlockSizeLong()) / (1024.0 * 1024.0 * 1024.0);
            storageInfo = String.format(Locale.US, " ফাঁকা স্টোরেজ %.1f GB।", freeGb);
        } catch (Exception ignored) {}

        return battery + ramInfo + storageInfo;
    }

    public static String openAppByName(Context context, String appNameQuery) {
        if (appNameQuery == null || appNameQuery.trim().isEmpty()) {
            return "কোন অ্যাপটি খুলবো বলো?";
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
                    return pm.getApplicationLabel(app) + " খুলে দিয়েছি।";
                }
            }
        }
        return appNameQuery + " অ্যাপটি ফোনে খুঁজে পাইনি।";
    }

    public static String callContactOrNumber(Context context, String query) {
        if (query == null || query.trim().isEmpty()) {
            return "কাকে কল করবো বলো?";
        }
        String normalized = normalizeBengaliDigits(query);
        String digits = normalized.replaceAll("[^0-9+*#]", "");
        if (digits.length() >= 3) {
            return dialNumber(context, digits, digits);
        }

        try (Cursor cursor = context.getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                },
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                new String[]{"%" + query.trim() + "%"},
                null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return dialNumber(context, cursor.getString(1), cursor.getString(0));
            }
        } catch (SecurityException e) {
            return "কন্টাক্টস পড়ার পারমিশন দেওয়া নেই।";
        } catch (Exception ignored) {}

        return "'" + query + "' নামে কোনো নম্বর কন্টাক্টসে পাইনি।";
    }

    public static String openWhatsAppWithText(Context context, String message) {
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.setPackage("com.whatsapp");
        sendIntent.putExtra(Intent.EXTRA_TEXT, message == null ? "" : message);
        sendIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(sendIntent);
            return "হোয়াটসঅ্যাপে মেসেজ পাঠানোর স্ক্রিন খুলে দিয়েছি।";
        } catch (Exception e) {
            return "হোয়াটসঅ্যাপ পাওয়া যায়নি।";
        }
    }

    public static String sendSmsIntent(Context context, String message) {
        Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"));
        intent.putExtra("sms_body", message == null ? "" : message);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
            return "এসএমএস কম্পোজার খুলে দিয়েছি।";
        } catch (Exception e) {
            return "মেসেজ অ্যাপ খোলা যায়নি।";
        }
    }

    private static String dialNumber(Context context, String number, String displayName) {
        Intent intent = new Intent(Intent.ACTION_CALL);
        intent.setData(Uri.parse("tel:" + number.replaceAll("[^0-9+*#]", "")));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
            return displayName + "-কে কল করছি।";
        } catch (SecurityException e) {
            Intent dial = new Intent(Intent.ACTION_DIAL);
            dial.setData(Uri.parse("tel:" + number.replaceAll("[^0-9+*#]", "")));
            dial.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(dial);
            return displayName + "-এর ডায়ালার খুলে দিয়েছি।";
        }
    }

    public static String goHomeIntent(Context context) {
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(home);
        return "হোম স্ক্রিনে চলে এসেছি।";
    }

    public static String normalizeBengaliDigits(String input) {
        if (input == null) return "";
        return input.replace('০', '0').replace('১', '1').replace('২', '2')
                .replace('৩', '3').replace('৪', '4').replace('৫', '5')
                .replace('৬', '6').replace('৭', '7').replace('৮', '8').replace('৯', '9');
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
