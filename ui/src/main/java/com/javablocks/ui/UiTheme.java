package com.javablocks.ui;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;

/**
 * Immutable design tokens: palette, spacing scale, corner radii, control metrics and typography
 * scales. Pass a theme to {@link UiKit#create(UiTheme)} to build the matching Scene2D skin.
 */
public final class UiTheme {
    public final String name;
    public final boolean dark;
    public final UiPalette palette;

    // 4px spacing scale: space(1)=4, space(2)=8, space(3)=12, space(4)=16, space(6)=24...
    public final float spacingUnit = 4f;
    public final float radiusSmall = 6f;
    public final float radiusMedium = 10f;
    public final float radiusLarge = 14f;
    public final float radiusPill = 18f;
    public final float borderWidth = 1f;
    public final float controlHeight = 34f;
    public final float controlHeightSmall = 28f;
    public final float fieldHeight = 32f;
    public final float toolbarHeight = 60f;
    public final float statusBarHeight = 30f;

    // Typography scales applied to the default bitmap font.
    public final float captionScale = 0.78f;
    public final float bodyScale = 0.95f;
    public final float subtitleScale = 1.06f;
    public final float headingScale = 1.22f;
    public final float titleScale = 1.46f;

    private UiTheme(String name, boolean dark, UiPalette palette) {
        this.name = name;
        this.dark = dark;
        this.palette = palette;
    }

    public static UiTheme studioDark() {
        return new UiTheme("JavaBlocks Studio Dark", true, UiPalette.studioDark());
    }

    public static UiTheme studioDarkHighContrast() {
        return new UiTheme("JavaBlocks Studio Dark High Contrast", true, UiPalette.studioDarkHighContrast());
    }

    public static UiTheme light() {
        return new UiTheme("JavaBlocks Light", false, UiPalette.light());
    }

    /** Multiplies the 4px spacing scale (rounded to whole pixels for crisp pixel alignment). */
    public float space(int units) {
        return Math.round(units * spacingUnit);
    }

    /** WCAG 2.x relative luminance of an sRGB colour. */
    public static double relativeLuminance(Color color) {
        return 0.2126 * channel(color.r) + 0.7152 * channel(color.g) + 0.0722 * channel(color.b);
    }

    private static double channel(float value) {
        double v = Math.max(0f, Math.min(1f, value));
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    /** WCAG contrast ratio between two opaque colours (1..21). */
    public static double contrast(Color a, Color b) {
        double la = relativeLuminance(a);
        double lb = relativeLuminance(b);
        double lighter = Math.max(la, lb);
        double darker = Math.min(la, lb);
        return (lighter + 0.05) / (darker + 0.05);
    }

    /**
     * Checks key foreground/background pairs against WCAG AA normal-text contrast (4.5:1).
     * Returns human-readable failures; an empty list means the theme passes the design-system bar.
     */
    public List<String> contrastFailures() {
        List<String> failures = new ArrayList<>();
        check(failures, "textPrimary on surface", palette.textPrimary, palette.surface, 7.0);
        check(failures, "textPrimary on background", palette.textPrimary, palette.background, 7.0);
        check(failures, "textPrimary on surfaceRaised", palette.textPrimary, palette.surfaceRaised, 7.0);
        check(failures, "textSecondary on surface", palette.textSecondary, palette.surface, 4.5);
        check(failures, "textMuted on surface", palette.textMuted, palette.surface, 4.5);
        check(failures, "textMuted on background", palette.textMuted, palette.background, 4.5);
        check(failures, "textMuted on surfaceRaised", palette.textMuted, palette.surfaceRaised, 4.5);
        check(failures, "accentText on accent", palette.accentText, palette.accent, 4.5);
        check(failures, "accentText on accentHover", palette.accentText, palette.accentHover, 4.5);
        check(failures, "accentText on accentPressed", palette.accentText, palette.accentPressed, 4.5);
        check(failures, "accentOnSurface on surface", palette.accentOnSurface, palette.surface, 4.5);
        check(failures, "accentOnSurface on background", palette.accentOnSurface, palette.background, 4.5);
        check(failures, "accentOnSurface on accentSoft", palette.accentOnSurface, palette.accentSoft, 4.5);
        check(failures, "textPrimary on selection", palette.textPrimary, palette.selection, 4.5);
        check(failures, "success on surface", palette.success, palette.surface, 3.0);
        check(failures, "warning on surface", palette.warning, palette.surface, 3.0);
        check(failures, "danger on surface", palette.danger, palette.surface, 3.0);
        check(failures, "info on surface", palette.info, palette.surface, 3.0);
        check(failures, "console text on consoleBackground", palette.textSecondary, palette.consoleBackground, 4.5);
        return failures;
    }

    /** Linearly mixes two colours (t=0 returns a, t=1 returns b), preserving the result's alpha 1. */
    public static Color mix(Color a, Color b, float t) {
        float u = Math.max(0f, Math.min(1f, t));
        return new Color(a.r + (b.r - a.r) * u, a.g + (b.g - a.g) * u, a.b + (b.b - a.b) * u, 1f);
    }

    /** Returns a copy of {@code color} with the given alpha. */
    public static Color withAlpha(Color color, float alpha) {
        return new Color(color.r, color.g, color.b, alpha);
    }

    private static void check(List<String> failures, String label, Color foreground, Color background, double minimum) {
        double ratio = contrast(foreground, background);
        if (ratio + 1.0e-6 < minimum) {
            failures.add(String.format(java.util.Locale.ROOT, "%s: %.2f:1 (needs %.1f:1)", label, ratio, minimum));
        }
    }

    @Override
    public String toString() {
        return "UiTheme{" + name + "}";
    }
}
