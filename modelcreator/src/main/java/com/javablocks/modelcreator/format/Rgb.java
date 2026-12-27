package com.javablocks.modelcreator.format;

import java.util.Locale;

/** Linear RGB color in the 0..1 range. */
public record Rgb(float r, float g, float b) {
    public static final Rgb WHITE = new Rgb(1f, 1f, 1f);
    public static final Rgb BLACK = new Rgb(0f, 0f, 0f);

    public Rgb {
        requireFinite("r", r);
        requireFinite("g", g);
        requireFinite("b", b);
    }

    private static void requireFinite(String name, float value) {
        if (!Float.isFinite(value)) throw new IllegalArgumentException(name + " must be finite");
    }

    public Rgb scaled(float factor) {
        return new Rgb(r * factor, g * factor, b * factor);
    }

    /** Parses {@code #RGB} or {@code #RRGGBB} (leading # optional). */
    public static Rgb parseHex(String text) {
        if (text == null) throw new IllegalArgumentException("color text required");
        String hex = text.trim();
        if (hex.startsWith("#")) hex = hex.substring(1);
        if (hex.length() == 3) {
            hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
        }
        if (hex.length() != 6) throw new IllegalArgumentException("color must be #RGB or #RRGGBB: " + text);
        try {
            int value = Integer.parseInt(hex, 16);
            return new Rgb(((value >> 16) & 0xFF) / 255f, ((value >> 8) & 0xFF) / 255f, (value & 0xFF) / 255f);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("invalid hex color: " + text);
        }
    }

    public String toHex() {
        return String.format(Locale.ROOT, "#%02x%02x%02x", channel(r), channel(g), channel(b));
    }

    private static int channel(float value) {
        return Math.max(0, Math.min(255, Math.round(value * 255f)));
    }
}
