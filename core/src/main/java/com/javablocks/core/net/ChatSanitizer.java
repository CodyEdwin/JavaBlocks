package com.javablocks.core.net;

import java.util.Locale;
import java.util.Set;

/** Minimal profanity/control-character filter used by the core chat relay. */
public final class ChatSanitizer {
    private static final Set<String> BLOCKED = Set.of("damn", "hell", "idiot", "stupid", "hate", "bastard");
    public static final int MAX_MESSAGE_LENGTH = 200;

    private ChatSanitizer() {
    }

    public static String sanitizeMessage(String raw) {
        if (raw == null) return "";
        StringBuilder cleaned = new StringBuilder(Math.min(raw.length(), MAX_MESSAGE_LENGTH));
        for (int i = 0; i < raw.length() && cleaned.length() < MAX_MESSAGE_LENGTH; i++) {
            char c = raw.charAt(i);
            if (c == '\n' || c == '\t') {
                if (cleaned.length() > 0 && cleaned.charAt(cleaned.length() - 1) != ' ') cleaned.append(' ');
            } else if (!Character.isISOControl(c)) {
                cleaned.append(c);
            }
        }
        String trimmed = cleaned.toString().trim().replaceAll(" {2,}", " ");
        if (trimmed.isEmpty()) return "";
        StringBuilder result = new StringBuilder(trimmed.length());
        int i = 0;
        while (i < trimmed.length()) {
            if (Character.isLetter(trimmed.charAt(i))) {
                int start = i;
                while (i < trimmed.length() && (Character.isLetter(trimmed.charAt(i)) || trimmed.charAt(i) == '\'')) i++;
                String word = trimmed.substring(start, i);
                String lower = word.toLowerCase(Locale.ROOT);
                if (BLOCKED.contains(lower)) {
                    result.append(lower.charAt(0)).append("*".repeat(lower.length() - 1));
                } else {
                    result.append(word);
                }
            } else {
                result.append(trimmed.charAt(i++));
            }
        }
        return result.toString();
    }

    public static String sanitizeName(String raw) {
        if (raw == null) return "Player";
        String filtered = raw.replaceAll("[^A-Za-z0-9_-]", "").trim();
        if (filtered.isEmpty()) return "Player";
        return filtered.length() > 24 ? filtered.substring(0, 24) : filtered;
    }
}
