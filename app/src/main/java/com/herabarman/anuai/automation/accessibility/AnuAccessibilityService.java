package com.herabarman.anuai.automation.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AnuAccessibilityService extends AccessibilityService {

    private static AnuAccessibilityService instance;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private static final Map<String, String[]> BUTTON_ALIASES = new HashMap<>();
    static {
        BUTTON_ALIASES.put("সেন্ড", new String[]{"send", "পাঠান", "submit"});
        BUTTON_ALIASES.put("পাঠান", new String[]{"send", "পাঠান"});
        BUTTON_ALIASES.put("সার্চ", new String[]{"search", "খুঁজুন"});
        BUTTON_ALIASES.put("প্লে", new String[]{"play", "চালান", "watch"});
        BUTTON_ALIASES.put("পজ", new String[]{"pause", "থামান"});
        BUTTON_ALIASES.put("লাইক", new String[]{"like", "পছন্দ"});
        BUTTON_ALIASES.put("শেয়ার", new String[]{"share", "শেয়ার"});
        BUTTON_ALIASES.put("কল", new String[]{"call", "dial", "কল করুন"});
        BUTTON_ALIASES.put("ওকে", new String[]{"ok", "okay", "ঠিক আছে"});
        BUTTON_ALIASES.put("ক্যানসেল", new String[]{"cancel", "বাতিল"});
        BUTTON_ALIASES.put("নেক্সট", new String[]{"next", "পরবর্তী"});
        BUTTON_ALIASES.put("স্কিপ", new String[]{"skip", "এড়িয়ে যান"});
        BUTTON_ALIASES.put("সেভ", new String[]{"save", "সংরক্ষণ"});
        BUTTON_ALIASES.put("সাবস্ক্রাইব", new String[]{"subscribe"});
        BUTTON_ALIASES.put("অনুমতি", new String[]{"allow", "accept", "agree", "চালিয়ে যান"});
        BUTTON_ALIASES.put("বন্ধ", new String[]{"close", "dismiss", "বন্ধ করুন"});
        BUTTON_ALIASES.put("ডিলিট", new String[]{"delete", "remove", "মুছুন"});
        BUTTON_ALIASES.put("ডান", new String[]{"done", "finish", "সম্পন্ন"});
        BUTTON_ALIASES.put("সেটিংস", new String[]{"settings", "setting", "সেটিংস"});
        BUTTON_ALIASES.put("প্রোফাইল", new String[]{"profile", "account", "প্রোফাইল"});
        BUTTON_ALIASES.put("হোম", new String[]{"home", "হোম"});
        BUTTON_ALIASES.put("চ্যাট", new String[]{"chats", "chat", "messages", "চ্যাট"});
        BUTTON_ALIASES.put("রিলস", new String[]{"reels", "shorts", "রিলস"});
        BUTTON_ALIASES.put("শর্টস", new String[]{"shorts", "reels", "শর্টস"});
        BUTTON_ALIASES.put("ভিডিও", new String[]{"videos", "video", "watch", "ভিডিও"});
        BUTTON_ALIASES.put("মেনু", new String[]{"menu", "more options", "more", "মেনু"});
        BUTTON_ALIASES.put("ডাউনলোড", new String[]{"download", "ডাউনলোড"});
        BUTTON_ALIASES.put("হ্যাঁ", new String[]{"yes", "confirm", "continue", "হ্যাঁ"});
        BUTTON_ALIASES.put("না", new String[]{"no", "deny", "decline", "না"});
        BUTTON_ALIASES.put("সাবমিট", new String[]{"submit", "send", "জমা দিন"});
    }

    public static AnuAccessibilityService getInstance() {
        return instance;
    }

    public static boolean isConnected() {
        return instance != null;
    }

    public static boolean isAccessibilitySettingEnabled(android.content.Context context) {
        try {
            String enabled = android.provider.Settings.Secure.getString(
                    context.getContentResolver(),
                    android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) return false;
            return enabled.contains(context.getPackageName() + "/" + AnuAccessibilityService.class.getName())
                    || enabled.contains(context.getPackageName() + "/.automation.accessibility.AnuAccessibilityService");
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        handler.removeCallbacksAndMessages(null);
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        instance = null;
    }

    public boolean performBack() {
        try {
            return performGlobalAction(GLOBAL_ACTION_BACK);
        } catch (Throwable e) {
            return false;
        }
    }

    public boolean performHome() {
        return performGlobalAction(GLOBAL_ACTION_HOME);
    }

    public boolean openRecents() {
        return performGlobalAction(GLOBAL_ACTION_RECENTS);
    }

    public boolean openNotifications() {
        return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
    }

    public boolean openQuickSettings() {
        return performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
    }

    public boolean openPowerDialog() {
        return performGlobalAction(GLOBAL_ACTION_POWER_DIALOG);
    }

    public boolean toggleSplitScreen() {
        return performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN);
    }

    public boolean takeScreenshot() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT);
        }
        return false;
    }

    public boolean lockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        }
        return false;
    }

    public void dismissShade() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)) {
                return;
            }
        }
        performGlobalAction(GLOBAL_ACTION_BACK);
    }

    // Shizuku ছাড়াই Quick Settings টাইল দিয়ে Wi-Fi, Mobile Data, Bluetooth, Hotspot, DND, Dark Mode, Airplane ইত্যাদি টগল করা
    public boolean toggleQuickSettingTile(String[] tileAliases, Boolean desiredOn, boolean isInternetPanelTarget, String internetSubTarget) {
        boolean opened = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
        if (!opened) return false;

        handler.postDelayed(() -> {
            AccessibilityNodeInfo matched = findNodeAcrossWindows(tileAliases);
            if (matched == null && isInternetPanelTarget) {
                matched = findNodeAcrossWindows(new String[]{"internet", "ইন্টারনেট"});
            }
            if (matched != null) {
                AccessibilityNodeInfo clickable = findClickableParent(matched);
                if (clickable != null) {
                    Boolean currentState = detectToggleState(clickable, matched);
                    if (desiredOn == null || currentState == null || currentState != desiredOn) {
                        clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    }

                    // Android 12+ এ "Internet" টাইল ক্লিক করলে প্যানেল খোলে; তার ভেতরের Wi-Fi বা Mobile Data সুইচ ক্লিক
                    if (isInternetPanelTarget && internetSubTarget != null) {
                        handler.postDelayed(() -> {
                            toggleSwitchByLabelAcrossWindows(internetSubTarget, desiredOn);
                            handler.postDelayed(() -> {
                                AccessibilityNodeInfo doneBtn = findNodeAcrossWindows(new String[]{"done", "সম্পন্ন"});
                                if (doneBtn != null) {
                                    AccessibilityNodeInfo c = findClickableParent(doneBtn);
                                    if (c != null) c.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                                } else {
                                    dismissShade();
                                }
                            }, 380);
                        }, 500);
                        return;
                    }
                }
            }
            handler.postDelayed(this::dismissShade, 380);
        }, 550);

        return true;
    }

    public void toggleSwitchInOpenedSettingsDelayed(String labelHint, Boolean desiredOn, long delayMs) {
        handler.postDelayed(() -> toggleSwitchByLabelAcrossWindows(labelHint, desiredOn), delayMs);
    }

    private boolean toggleSwitchByLabelAcrossWindows(String labelHint, Boolean desiredOn) {
        List<AccessibilityNodeInfo> roots = getAllWindowRoots();
        for (AccessibilityNodeInfo root : roots) {
            if (toggleSwitchInNode(root, labelHint, desiredOn)) {
                return true;
            }
        }
        return false;
    }

    private boolean toggleSwitchInNode(AccessibilityNodeInfo root, String labelHint, Boolean desiredOn) {
        if (root == null) return false;
        String hintLower = labelHint != null ? labelHint.toLowerCase(Locale.ROOT) : "";
        List<AccessibilityNodeInfo> switches = new ArrayList<>();
        collectSwitches(root, switches);

        for (AccessibilityNodeInfo sw : switches) {
            AccessibilityNodeInfo parent = sw.getParent();
            String contextText = collectShallowText(parent != null ? parent : sw).toLowerCase(Locale.ROOT);
            if (hintLower.isEmpty() || contextText.contains(hintLower)) {
                if (desiredOn == null || sw.isChecked() != desiredOn) {
                    if (sw.isClickable() && sw.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true;
                    }
                    AccessibilityNodeInfo p = findClickableParent(sw);
                    if (p != null && p.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true;
                    }
                } else {
                    return true;
                }
            }
        }
        return false;
    }

    private void collectSwitches(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out) {
        collectSwitchesDepth(node, out, 0);
    }

    private void collectSwitchesDepth(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out, int depth) {
        if (node == null || depth > 28) return;
        try {
            CharSequence cls = node.getClassName();
            String clsStr = cls != null ? cls.toString() : "";
            if (node.isCheckable() || clsStr.contains("Switch") || clsStr.contains("ToggleButton")) {
                if (node.isVisibleToUser()) out.add(node);
            }
            int count = node.getChildCount();
            for (int i = 0; i < count; i++) {
                collectSwitchesDepth(node.getChild(i), out, depth + 1);
            }
        } catch (Throwable ignored) {}
    }

    private String collectShallowText(AccessibilityNodeInfo node) {
        if (node == null) return "";
        StringBuilder sb = new StringBuilder();
        try {
            if (node.getText() != null) sb.append(node.getText()).append(" ");
            if (node.getContentDescription() != null) sb.append(node.getContentDescription()).append(" ");
            int count = node.getChildCount();
            for (int i = 0; i < count; i++) {
                AccessibilityNodeInfo c = node.getChild(i);
                if (c != null) {
                    if (c.getText() != null) sb.append(c.getText()).append(" ");
                    if (c.getContentDescription() != null) sb.append(c.getContentDescription()).append(" ");
                }
            }
        } catch (Throwable ignored) {}
        return sb.toString();
    }

    private Boolean detectToggleState(AccessibilityNodeInfo clickable, AccessibilityNodeInfo matched) {
        if (clickable.isCheckable()) return clickable.isChecked();
        if (matched.isCheckable()) return matched.isChecked();

        StringBuilder meta = new StringBuilder();
        if (clickable.getContentDescription() != null) meta.append(clickable.getContentDescription()).append(" ");
        if (matched.getContentDescription() != null) meta.append(matched.getContentDescription()).append(" ");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (clickable.getStateDescription() != null) meta.append(clickable.getStateDescription()).append(" ");
            if (matched.getStateDescription() != null) meta.append(matched.getStateDescription()).append(" ");
        }
        String s = meta.toString().toLowerCase(Locale.ROOT);
        if (s.contains(" off") || s.contains("disabled") || s.contains("বন্ধ")) return false;
        if (s.contains(" on") || s.contains("enabled") || s.contains("connected") || s.contains("চালু")) return true;
        return null;
    }

    private List<AccessibilityNodeInfo> getAllWindowRoots() {
        List<AccessibilityNodeInfo> roots = new ArrayList<>();
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo w : windows) {
                    AccessibilityNodeInfo r = w.getRoot();
                    if (r != null) roots.add(r);
                }
            }
        } catch (Throwable ignored) {}
        try {
            AccessibilityNodeInfo active = getRootInActiveWindow();
            if (active != null && !roots.contains(active)) {
                roots.add(0, active);
            }
        } catch (Throwable ignored) {}
        return roots;
    }

    private AccessibilityNodeInfo findNodeAcrossWindows(String[] aliases) {
        List<String> candidates = new ArrayList<>();
        for (String a : aliases) {
            if (a != null && !a.trim().isEmpty()) {
                candidates.add(a.toLowerCase(Locale.ROOT).trim());
            }
        }
        for (AccessibilityNodeInfo root : getAllWindowRoots()) {
            AccessibilityNodeInfo hit = findNodeByTextOrDesc(root, candidates);
            if (hit != null) return hit;
        }
        return null;
    }

    // স্মার্ট ক্লিক: text + contentDescription + বাংলা/ইংরেজি অ্যালিয়াস + প্রথম/দ্বিতীয় আইটেম ম্যাচিং
    public boolean clickByText(String targetText) {
        if (targetText == null || targetText.trim().isEmpty()) return false;
        String query = targetText.toLowerCase(Locale.ROOT).trim();

        if (query.contains("প্রথম") || query.equals("first") || query.equals("1st")) {
            return clickNthClickableItem(1);
        }
        if (query.contains("দ্বিতীয়") || query.contains("দ্বিতীয়") || query.equals("second") || query.equals("2nd")) {
            return clickNthClickableItem(2);
        }
        if (query.contains("তৃতীয়") || query.contains("তৃতীয়") || query.equals("third") || query.equals("3rd")) {
            return clickNthClickableItem(3);
        }

        List<String> candidates = new ArrayList<>();
        candidates.add(query);
        for (Map.Entry<String, String[]> entry : BUTTON_ALIASES.entrySet()) {
            if (query.contains(entry.getKey())) {
                for (String alias : entry.getValue()) {
                    candidates.add(alias);
                }
            }
        }

        for (AccessibilityNodeInfo root : getAllWindowRoots()) {
            for (String c : candidates) {
                List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(c);
                if (nodes != null) {
                    for (AccessibilityNodeInfo node : nodes) {
                        AccessibilityNodeInfo clickable = findClickableParent(node);
                        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            return true;
                        }
                    }
                }
            }
            AccessibilityNodeInfo matched = findNodeByTextOrDesc(root, candidates);
            if (matched != null) {
                AccessibilityNodeInfo clickable = findClickableParent(matched);
                if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true;
                }
            }
        }
        return false;
    }

    private AccessibilityNodeInfo findNodeByTextOrDesc(AccessibilityNodeInfo node, List<String> candidates) {
        return findNodeByTextOrDescDepth(node, candidates, 0);
    }

    private AccessibilityNodeInfo findNodeByTextOrDescDepth(AccessibilityNodeInfo node, List<String> candidates, int depth) {
        if (node == null || depth > 28) return null;
        try {
            CharSequence text = node.getText();
            CharSequence desc = node.getContentDescription();

            String tLower = text != null ? text.toString().toLowerCase(Locale.ROOT) : "";
            String dLower = desc != null ? desc.toString().toLowerCase(Locale.ROOT) : "";

            for (String c : candidates) {
                if ((!tLower.isEmpty() && tLower.contains(c)) || (!dLower.isEmpty() && dLower.contains(c))) {
                    return node;
                }
            }

            int count = node.getChildCount();
            for (int i = 0; i < count; i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                AccessibilityNodeInfo res = findNodeByTextOrDescDepth(child, candidates, depth + 1);
                if (res != null) return res;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    // ইনপুট বক্সে টেক্সট লেখা এবং সেন্ড বাটন ক্লিক করা
    public boolean typeTextInFocusedField(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;

        AccessibilityNodeInfo target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (target == null || !target.isEditable()) {
            target = findFirstEditableNode(root);
        }
        if (target != null) {
            target.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            Bundle args = new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
            return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        }
        return false;
    }

    public boolean typeAndSendReply(String replyText) {
        if (!typeTextInFocusedField(replyText)) return false;
        handler.postDelayed(() -> {
            if (!clickByText("send")) {
                clickByText("পাঠান");
            }
        }, 350);
        return true;
    }

    private AccessibilityNodeInfo findFirstEditableNode(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable() && node.isVisibleToUser()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo res = findFirstEditableNode(node.getChild(i));
            if (res != null) return res;
        }
        return null;
    }

    // YouTube / মিউজিক সার্চ খোলার পর প্রথম ভিডিও বা গানের ফলাফলে স্বয়ংক্রিয়ভাবে ক্লিক করা
    public void clickFirstPlayableResultDelayed(long delayMs) {
        handler.postDelayed(() -> {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return;
            AccessibilityNodeInfo candidate = findFirstYouTubeOrMediaResult(root);
            if (candidate != null) {
                candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
        }, delayMs);
    }

    private AccessibilityNodeInfo findFirstYouTubeOrMediaResult(AccessibilityNodeInfo node) {
        if (node == null) return null;
        String cls = node.getClassName() != null ? node.getClassName().toString() : "";
        if ((cls.contains("RecyclerView") || cls.contains("ListView")) && node.getChildCount() > 0) {
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child == null || !child.isVisibleToUser()) continue;
                AccessibilityNodeInfo clickable = findFirstMeaningfulClickableChild(child);
                if (clickable != null) return clickable;
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo res = findFirstYouTubeOrMediaResult(node.getChild(i));
            if (res != null) return res;
        }
        return null;
    }

    private AccessibilityNodeInfo findFirstMeaningfulClickableChild(AccessibilityNodeInfo node) {
        if (node == null || !node.isVisibleToUser()) return null;
        CharSequence desc = node.getContentDescription();
        CharSequence text = node.getText();
        String combined = (desc != null ? desc.toString() : "") + " " + (text != null ? text.toString() : "");
        if (node.isClickable() && !node.isEditable() && combined.trim().length() > 8) {
            return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo res = findFirstMeaningfulClickableChild(node.getChild(i));
            if (res != null) return res;
        }
        return null;
    }

    // ডায়নামিক স্ক্রিন সাইজ অনুযায়ী স্ক্রল ও সোয়াইপ (Facebook/Chrome/Instagram-সহ সব অ্যাপে কাজ করে)
    public boolean scrollScreen(boolean down) {
        if (dispatchSwipe(down ? SwipeDir.UP : SwipeDir.DOWN)) {
            return true;
        }
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                AccessibilityNodeInfo scrollable = findVerticalScrollableNode(root);
                if (scrollable != null) {
                    int action = down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                            : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
                    if (scrollable.performAction(action)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public enum SwipeDir { UP, DOWN, LEFT, RIGHT }

    public boolean dispatchSwipe(SwipeDir dir) {
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            float w = dm.widthPixels;
            float h = dm.heightPixels;
            Path path = new Path();
            switch (dir) {
                case UP:
                    path.moveTo(w * 0.5f, h * 0.74f);
                    path.lineTo(w * 0.5f, h * 0.30f);
                    break;
                case DOWN:
                    path.moveTo(w * 0.5f, h * 0.30f);
                    path.lineTo(w * 0.5f, h * 0.74f);
                    break;
                case LEFT:
                    path.moveTo(w * 0.84f, h * 0.5f);
                    path.lineTo(w * 0.16f, h * 0.5f);
                    break;
                case RIGHT:
                    path.moveTo(w * 0.16f, h * 0.5f);
                    path.lineTo(w * 0.84f, h * 0.5f);
                    break;
            }
            GestureDescription.Builder builder = new GestureDescription.Builder();
            builder.addStroke(new GestureDescription.StrokeDescription(path, 0, 240));
            return dispatchGesture(builder.build(), null, null);
        } catch (Throwable e) {
            return false;
        }
    }

    public boolean tapAt(float x, float y) {
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            float cx = Math.max(4f, Math.min(dm.widthPixels - 4f, x));
            float cy = Math.max(4f, Math.min(dm.heightPixels - 4f, y));
            Path path = new Path();
            path.moveTo(cx, cy);
            GestureDescription.Builder builder = new GestureDescription.Builder();
            builder.addStroke(new GestureDescription.StrokeDescription(path, 0, 60));
            return dispatchGesture(builder.build(), null, null);
        } catch (Throwable e) {
            return false;
        }
    }

    public boolean doubleTapAt(float x, float y) {
        if (!tapAt(x, y)) return false;
        handler.postDelayed(() -> tapAt(x, y), 120);
        return true;
    }

    public boolean longPressAt(float x, float y) {
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            float cx = Math.max(4f, Math.min(dm.widthPixels - 4f, x));
            float cy = Math.max(4f, Math.min(dm.heightPixels - 4f, y));
            Path path = new Path();
            path.moveTo(cx, cy);
            GestureDescription.Builder builder = new GestureDescription.Builder();
            builder.addStroke(new GestureDescription.StrokeDescription(path, 0, 650));
            return dispatchGesture(builder.build(), null, null);
        } catch (Throwable e) {
            return false;
        }
    }

    public boolean clickNthClickableItem(int oneBasedIndex) {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return false;
            List<AccessibilityNodeInfo> items = new ArrayList<>();
            collectMeaningfulClickables(root, items, 0);
            int idx = oneBasedIndex - 1;
            if (idx >= 0 && idx < items.size()) {
                return items.get(idx).performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private void collectMeaningfulClickables(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out, int depth) {
        if (node == null || depth > 28 || out.size() >= 15) return;
        try {
            if (!node.isVisibleToUser()) return;
            if (node.isClickable() && !node.isEditable()) {
                CharSequence t = node.getText();
                CharSequence d = node.getContentDescription();
                if ((t != null && t.length() > 0) || (d != null && d.length() > 0) || node.getChildCount() > 0) {
                    out.add(node);
                    return;
                }
            }
            int count = node.getChildCount();
            for (int i = 0; i < count; i++) {
                collectMeaningfulClickables(node.getChild(i), out, depth + 1);
            }
        } catch (Throwable ignored) {}
    }

    private AccessibilityNodeInfo findVerticalScrollableNode(AccessibilityNodeInfo node) {
        return findVerticalScrollableNodeDepth(node, 0);
    }

    private AccessibilityNodeInfo findVerticalScrollableNodeDepth(AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > 28) return null;
        try {
            if (node.isScrollable() && node.isVisibleToUser()) {
                CharSequence cls = node.getClassName();
                String clsStr = cls != null ? cls.toString() : "";
                if (!clsStr.contains("HorizontalScrollView") && !clsStr.contains("ViewPager")) {
                    android.graphics.Rect bounds = new android.graphics.Rect();
                    node.getBoundsInScreen(bounds);
                    if (bounds.height() >= bounds.width() * 0.7f && bounds.height() > 250) {
                        return node;
                    }
                }
            }
            int count = node.getChildCount();
            for (int i = 0; i < count; i++) {
                AccessibilityNodeInfo res = findVerticalScrollableNodeDepth(node.getChild(i), depth + 1);
                if (res != null) return res;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public String findPhoneNumberOnScreen() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return null;
        StringBuilder sb = new StringBuilder();
        collectVisibleText(root, sb, 60);
        Matcher m = Pattern.compile("(\\+?\\d[\\d\\s\\-]{6,14}\\d)").matcher(sb.toString());
        if (m.find()) {
            return m.group(1).replaceAll("[\\s\\-]", "");
        }
        return null;
    }

    public String readScreenSummary() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "";
        StringBuilder sb = new StringBuilder();
        collectVisibleText(root, sb, 12);
        return sb.toString().trim();
    }

    private void collectVisibleText(AccessibilityNodeInfo node, StringBuilder sb, int maxItems) {
        if (node == null || maxItems <= 0) return;
        if (node.isVisibleToUser()) {
            CharSequence t = node.getText();
            if (t != null && t.toString().trim().length() > 1) {
                sb.append(t.toString().trim()).append("। ");
                maxItems--;
            }
        }
        for (int i = 0; i < node.getChildCount() && maxItems > 0; i++) {
            collectVisibleText(node.getChild(i), sb, maxItems);
        }
    }

    private AccessibilityNodeInfo findClickableParent(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo current = node;
        while (current != null) {
            if (current.isClickable()) return current;
            current = current.getParent();
        }
        return null;
    }
}
