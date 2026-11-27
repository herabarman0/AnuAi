package com.herabarman.anuai.ui.model;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ChatMessage {
    public final String text;
    public final boolean isUser;
    public final String timestamp;

    public ChatMessage(String text, boolean isUser) {
        this.text = text;
        this.isUser = isUser;
        this.timestamp = new SimpleDateFormat("hh:mm a", Locale.getDefault()).format(new Date());
    }
}
