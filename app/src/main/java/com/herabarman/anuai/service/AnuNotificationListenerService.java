package com.herabarman.anuai.service;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import androidx.core.app.NotificationCompat;
import androidx.core.app.RemoteInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AnuNotificationListenerService extends NotificationListenerService {

    public static class ReplyableMessage {
        public final String key;
        public final String packageName;
        public final String sender;
        public final String text;
        public final long timestamp;
        public final Notification.Action replyAction;
        public final android.app.RemoteInput[] remoteInputs;

        public ReplyableMessage(String key, String packageName, String sender, String text,
                                long timestamp, Notification.Action replyAction,
                                android.app.RemoteInput[] remoteInputs) {
            this.key = key;
            this.packageName = packageName;
            this.sender = sender;
            this.text = text;
            this.timestamp = timestamp;
            this.replyAction = replyAction;
            this.remoteInputs = remoteInputs;
        }
    }

    private static AnuNotificationListenerService instance;
    private static final List<ReplyableMessage> recentMessages = new ArrayList<>();

    public static boolean isNotificationAccessEnabled(Context context) {
        String flat = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
        if (flat == null) return false;
        ComponentName cn = new ComponentName(context, AnuNotificationListenerService.class);
        return flat.contains(cn.flattenToString()) || flat.contains(cn.flattenToShortString());
    }

    public static boolean isConnected() {
        return instance != null;
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        instance = this;
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    captureNotification(sbn);
                }
            }
        } catch (Exception ignored) {}
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        instance = null;
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        captureNotification(sbn);
    }

    private void captureNotification(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return;
        Notification notification = sbn.getNotification();
        Bundle extras = notification.extras;
        if (extras == null) return;

        CharSequence titleCs = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence textCs = extras.getCharSequence(Notification.EXTRA_TEXT);
        if (titleCs == null || textCs == null) return;

        String sender = titleCs.toString().trim();
        String text = textCs.toString().trim();
        if (sender.isEmpty() || text.isEmpty()) return;

        Notification.Action foundReplyAction = null;
        android.app.RemoteInput[] foundInputs = null;

        if (notification.actions != null) {
            for (Notification.Action action : notification.actions) {
                if (action.getRemoteInputs() != null && action.getRemoteInputs().length > 0) {
                    foundReplyAction = action;
                    foundInputs = action.getRemoteInputs();
                    break;
                }
            }
        }

        if (foundReplyAction == null) {
            NotificationCompat.WearableExtender wearable = new NotificationCompat.WearableExtender(notification);
            for (NotificationCompat.Action compatAction : wearable.getActions()) {
                if (compatAction.getRemoteInputs() != null && compatAction.getRemoteInputs().length > 0) {
                    // Wearable-only action fallback handled if platform actions exist
                    break;
                }
            }
        }

        // শুধুমাত্র মেসেজ বা রিপ্লাই-যোগ্য নোটিফিকেশন রাখা
        if (foundReplyAction != null || Notification.CATEGORY_MESSAGE.equals(notification.category)) {
            synchronized (recentMessages) {
                recentMessages.removeIf(m -> m.key.equals(sbn.getKey()));
                recentMessages.add(0, new ReplyableMessage(
                        sbn.getKey(),
                        sbn.getPackageName(),
                        sender,
                        text,
                        sbn.getPostTime(),
                        foundReplyAction,
                        foundInputs
                ));
                if (recentMessages.size() > 15) {
                    recentMessages.remove(recentMessages.size() - 1);
                }
            }
        }
    }

    public static ReplyableMessage getLatestMessage() {
        synchronized (recentMessages) {
            return recentMessages.isEmpty() ? null : recentMessages.get(0);
        }
    }

    public static List<ReplyableMessage> getRecentMessages(int max) {
        synchronized (recentMessages) {
            int end = Math.min(max, recentMessages.size());
            return new ArrayList<>(recentMessages.subList(0, end));
        }
    }

    public static String replyToNotification(Context context, String targetSender, String replyBody) {
        if (replyBody == null || replyBody.trim().isEmpty()) {
            return "রিপ্লাই হিসেবে কী লিখবো বলো?";
        }

        ReplyableMessage target = null;
        synchronized (recentMessages) {
            if (targetSender != null && !targetSender.trim().isEmpty()) {
                String q = targetSender.toLowerCase(Locale.ROOT).trim();
                for (ReplyableMessage m : recentMessages) {
                    if (m.replyAction != null && m.sender.toLowerCase(Locale.ROOT).contains(q)) {
                        target = m;
                        break;
                    }
                }
            }
            if (target == null) {
                for (ReplyableMessage m : recentMessages) {
                    if (m.replyAction != null) {
                        target = m;
                        break;
                    }
                }
            }
        }

        if (target == null || target.replyAction == null || target.remoteInputs == null) {
            return null;
        }

        try {
            Intent intent = new Intent();
            Bundle bundle = new Bundle();
            for (android.app.RemoteInput input : target.remoteInputs) {
                bundle.putCharSequence(input.getResultKey(), replyBody.trim());
            }
            android.app.RemoteInput.addResultsToIntent(target.remoteInputs, intent, bundle);
            target.replyAction.actionIntent.send(context, 0, intent);
            return target.sender + "-কে রিপ্লাই পাঠিয়েছি: \"" + replyBody.trim() + "\"";
        } catch (PendingIntent.CanceledException e) {
            return "মেসেজে রিপ্লাই পাঠানো যায়নি।";
        }
    }
}
