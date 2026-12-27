package com.javablocks.core.input;

/**
 * Accessibility options shared by input, rendering and UI. Colour-blind transforms are simulation /
 * remapping matrices applied when daltonization is enabled; UI code can scale layout via uiScale.
 */
public final class AccessibilitySettings {
    public enum ColorBlindMode {
        NONE,
        PROTANOPIA,
        DEUTERANOPIA,
        TRITANOPIA
    }

    private ColorBlindMode colorBlindMode = ColorBlindMode.NONE;
    private float uiScale = 1f;
    private boolean highContrast;
    private boolean reduceMotion;
    private boolean screenReaderHints;
    private boolean colorInversion;
    private float textScale = 1f;
    private final float[] matrix = new float[9];

    public ColorBlindMode colorBlindMode() {
        return colorBlindMode;
    }

    public AccessibilitySettings setColorBlindMode(ColorBlindMode mode) {
        if (mode == null) throw new IllegalArgumentException("mode required");
        this.colorBlindMode = mode;
        return this;
    }

    public float uiScale() {
        return uiScale;
    }

    public AccessibilitySettings setUiScale(float scale) {
        if (!Float.isFinite(scale) || scale < 0.75f || scale > 2f) {
            throw new IllegalArgumentException("uiScale must be in [0.75, 2.0]");
        }
        this.uiScale = scale;
        return this;
    }

    public float textScale() {
        return textScale;
    }

    public AccessibilitySettings setTextScale(float scale) {
        if (!Float.isFinite(scale) || scale < 0.75f || scale > 2.5f) {
            throw new IllegalArgumentException("textScale must be in [0.75, 2.5]");
        }
        this.textScale = scale;
        return this;
    }

    public boolean highContrast() {
        return highContrast;
    }

    public AccessibilitySettings setHighContrast(boolean value) {
        this.highContrast = value;
        return this;
    }

    public boolean reduceMotion() {
        return reduceMotion;
    }

    public AccessibilitySettings setReduceMotion(boolean value) {
        this.reduceMotion = value;
        return this;
    }

    public boolean screenReaderHints() {
        return screenReaderHints;
    }

    public AccessibilitySettings setScreenReaderHints(boolean value) {
        this.screenReaderHints = value;
        return this;
    }

    public boolean colorInversion() {
        return colorInversion;
    }

    public AccessibilitySettings setColorInversion(boolean value) {
        this.colorInversion = value;
        return this;
    }

    /** Transforms an RGB color in-place using the selected colour-vision matrix (identity for NONE). */
    public void transformColor(float[] rgb) {
        if (rgb == null || rgb.length < 3) throw new IllegalArgumentException("rgb must have at least 3 components");
        fillMatrix(colorBlindMode, matrix);
        float r = rgb[0], g = rgb[1], b = rgb[2];
        rgb[0] = clamp01(matrix[0] * r + matrix[1] * g + matrix[2] * b);
        rgb[1] = clamp01(matrix[3] * r + matrix[4] * g + matrix[5] * b);
        rgb[2] = clamp01(matrix[6] * r + matrix[7] * g + matrix[8] * b);
        if (colorInversion) {
            rgb[0] = 1f - rgb[0];
            rgb[1] = 1f - rgb[1];
            rgb[2] = 1f - rgb[2];
        }
        if (highContrast) {
            for (int i = 0; i < 3; i++) {
                float v = rgb[i];
                rgb[i] = v < 0.5f ? v * 0.72f : 1f - (1f - v) * 0.72f;
            }
        }
    }

    private static void fillMatrix(ColorBlindMode mode, float[] m) {
        switch (mode) {
            case NONE -> {
                m[0] = 1; m[1] = 0; m[2] = 0;
                m[3] = 0; m[4] = 1; m[5] = 0;
                m[6] = 0; m[7] = 0; m[8] = 1;
            }
            case PROTANOPIA -> {
                m[0] = 0.567f; m[1] = 0.433f; m[2] = 0f;
                m[3] = 0.558f; m[4] = 0.442f; m[5] = 0f;
                m[6] = 0f; m[7] = 0.242f; m[8] = 0.758f;
            }
            case DEUTERANOPIA -> {
                m[0] = 0.625f; m[1] = 0.375f; m[2] = 0f;
                m[3] = 0.7f; m[4] = 0.3f; m[5] = 0f;
                m[6] = 0f; m[7] = 0.3f; m[8] = 0.7f;
            }
            case TRITANOPIA -> {
                m[0] = 0.95f; m[1] = 0.05f; m[2] = 0f;
                m[3] = 0f; m[4] = 0.433f; m[5] = 0.567f;
                m[6] = 0f; m[7] = 0.475f; m[8] = 0.525f;
            }
        }
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
