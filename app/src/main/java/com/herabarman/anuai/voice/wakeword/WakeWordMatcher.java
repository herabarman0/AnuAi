package com.herabarman.anuai.voice.wakeword;

import com.herabarman.anuai.core.config.AppConstants;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WakeWordMatcher {

    public static class MatchResult {
        public final boolean woken;
        public final String matchedName;
        public final String remainingCommand;

        public MatchResult(boolean woken, String matchedName, String remainingCommand) {
            this.woken = woken;
            this.matchedName = matchedName;
            this.remainingCommand = remainingCommand;
        }
    }

    public static MatchResult check(String spokenText) {
        if (spokenText == null || spokenText.trim().isEmpty()) {
            return new MatchResult(false, "", "");
        }

        String trimmed = spokenText.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);

        for (String wake : AppConstants.WAKE_WORDS) {
            Pattern p = Pattern.compile("(^|\\s)" + Pattern.quote(wake) + "(?:কে|রে|জি)?($|[\\s,।!?:\\-]+)");
            Matcher m = p.matcher(lower);
            if (m.find()) {
                int endIdx = Math.min(trimmed.length(), m.end());
                String after = trimmed.substring(endIdx).trim();
                after = after.replaceFirst("^[,।!?:\\-\\s]+", "");
                return new MatchResult(true, wake, after);
            }
        }
        return new MatchResult(false, "", "");
    }
}
