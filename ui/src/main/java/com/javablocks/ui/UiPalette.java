package com.javablocks.ui;

import com.badlogic.gdx.graphics.Color;

/**
 * Semantic colour roles for the JavaBlocks design system. Components reference roles instead of
 * hard-coded colours, so themes (dark, high-contrast, light) can be swapped consistently.
 */
public final class UiPalette {
    public final Color canvas;
    public final Color background;
    public final Color surface;
    public final Color surfaceRaised;
    public final Color surfaceHover;
    public final Color surfacePressed;
    public final Color border;
    public final Color borderStrong;
    public final Color textPrimary;
    public final Color textSecondary;
    public final Color textMuted;
    public final Color textDisabled;
    public final Color accent;
    public final Color accentHover;
    public final Color accentPressed;
    public final Color accentSoft;
    public final Color accentText;
    public final Color accentOnSurface;
    public final Color secondary;
    public final Color success;
    public final Color warning;
    public final Color danger;
    public final Color dangerHover;
    public final Color info;
    public final Color selection;
    public final Color selectionBorder;
    public final Color focusRing;
    public final Color scrim;
    public final Color shadow;
    public final Color consoleBackground;
    public final Color viewportChrome;
    public final Color transparent;

    private UiPalette(Builder b) {
        canvas = b.canvas.cpy();
        background = b.background.cpy();
        surface = b.surface.cpy();
        surfaceRaised = b.surfaceRaised.cpy();
        surfaceHover = b.surfaceHover.cpy();
        surfacePressed = b.surfacePressed.cpy();
        border = b.border.cpy();
        borderStrong = b.borderStrong.cpy();
        textPrimary = b.textPrimary.cpy();
        textSecondary = b.textSecondary.cpy();
        textMuted = b.textMuted.cpy();
        textDisabled = b.textDisabled.cpy();
        accent = b.accent.cpy();
        accentHover = b.accentHover.cpy();
        accentPressed = b.accentPressed.cpy();
        accentSoft = b.accentSoft.cpy();
        accentText = b.accentText.cpy();
        accentOnSurface = b.accentOnSurface.cpy();
        secondary = b.secondary.cpy();
        success = b.success.cpy();
        warning = b.warning.cpy();
        danger = b.danger.cpy();
        dangerHover = b.dangerHover.cpy();
        info = b.info.cpy();
        selection = b.selection.cpy();
        selectionBorder = b.selectionBorder.cpy();
        focusRing = b.focusRing.cpy();
        scrim = b.scrim.cpy();
        shadow = b.shadow.cpy();
        consoleBackground = b.consoleBackground.cpy();
        viewportChrome = b.viewportChrome.cpy();
        transparent = new Color(0f, 0f, 0f, 0f);
    }

    /** Modern deep-navy studio palette with cobalt accent and teal secondary. */
    public static UiPalette studioDark() {
        return new Builder()
                .canvas(0.027f, 0.039f, 0.071f)
                .background(0.047f, 0.067f, 0.110f)
                .surface(0.070f, 0.098f, 0.157f)
                .surfaceRaised(0.094f, 0.133f, 0.212f)
                .surfaceHover(0.118f, 0.169f, 0.271f)
                .surfacePressed(0.059f, 0.086f, 0.149f)
                .border(0.141f, 0.192f, 0.290f)
                .borderStrong(0.224f, 0.294f, 0.427f)
                .textPrimary(0.933f, 0.953f, 1.000f)
                .textSecondary(0.718f, 0.769f, 0.863f)
                .textMuted(0.518f, 0.576f, 0.690f)
                .textDisabled(0.345f, 0.396f, 0.494f)
                .accent(0.145f, 0.392f, 0.878f)
                .accentHover(0.180f, 0.435f, 0.910f)
                .accentPressed(0.110f, 0.320f, 0.780f)
                .accentSoft(0.102f, 0.176f, 0.322f)
                .accentText(1f, 1f, 1f)
                .accentOnSurface(0.451f, 0.671f, 1.000f)
                .secondary(0.243f, 0.839f, 0.769f)
                .success(0.239f, 0.863f, 0.592f)
                .warning(1.000f, 0.706f, 0.329f)
                .danger(1.000f, 0.365f, 0.424f)
                .dangerHover(1.000f, 0.486f, 0.533f)
                .info(0.384f, 0.722f, 1.000f)
                .selection(0.110f, 0.208f, 0.369f)
                .selectionBorder(0.302f, 0.553f, 1.000f)
                .focusRing(0.498f, 0.690f, 1.000f)
                .scrim(0.010f, 0.015f, 0.030f, 0.72f)
                .shadow(0f, 0f, 0f, 0.35f)
                .consoleBackground(0.031f, 0.047f, 0.082f)
                .viewportChrome(0.039f, 0.059f, 0.098f, 0.86f)
                .build();
    }

    /** Studio dark with boosted text/border contrast for low-light or accessibility use. */
    public static UiPalette studioDarkHighContrast() {
        Builder b = new Builder(studioDark());
        b.textPrimary = new Color(1f, 1f, 1f, 1f);
        b.textSecondary = new Color(0.851f, 0.894f, 0.961f, 1f);
        b.textMuted = new Color(0.698f, 0.749f, 0.839f, 1f);
        b.border = new Color(0.231f, 0.298f, 0.435f, 1f);
        b.borderStrong = new Color(0.416f, 0.510f, 0.678f, 1f);
        b.accentOnSurface = new Color(0.588f, 0.769f, 1f, 1f);
        b.focusRing = new Color(0.678f, 0.820f, 1f, 1f);
        b.selection = new Color(0.145f, 0.259f, 0.435f, 1f);
        return b.build();
    }

    /** Light studio palette for bright environments and documentation screenshots. */
    public static UiPalette light() {
        return new Builder()
                .canvas(0.914f, 0.937f, 0.965f)
                .background(0.953f, 0.965f, 0.984f)
                .surface(1f, 1f, 1f)
                .surfaceRaised(1f, 1f, 1f)
                .surfaceHover(0.914f, 0.941f, 0.980f)
                .surfacePressed(0.871f, 0.910f, 0.961f)
                .border(0.843f, 0.878f, 0.929f)
                .borderStrong(0.722f, 0.773f, 0.855f)
                .textPrimary(0.090f, 0.125f, 0.200f)
                .textSecondary(0.278f, 0.329f, 0.427f)
                .textMuted(0.380f, 0.435f, 0.537f)
                .textDisabled(0.604f, 0.651f, 0.729f)
                .accent(0.141f, 0.376f, 0.855f)
                .accentHover(0.180f, 0.420f, 0.880f)
                .accentPressed(0.100f, 0.300f, 0.750f)
                .accentSoft(0.878f, 0.922f, 1.000f)
                .accentText(1f, 1f, 1f)
                .accentOnSurface(0.141f, 0.376f, 0.855f)
                .secondary(0.055f, 0.624f, 0.569f)
                .success(0.078f, 0.561f, 0.353f)
                .warning(0.702f, 0.416f, 0.000f)
                .danger(0.851f, 0.212f, 0.290f)
                .dangerHover(0.718f, 0.149f, 0.224f)
                .info(0.114f, 0.471f, 0.816f)
                .selection(0.851f, 0.906f, 1.000f)
                .selectionBorder(0.180f, 0.435f, 0.910f)
                .focusRing(0.180f, 0.435f, 0.910f)
                .scrim(0.05f, 0.08f, 0.15f, 0.45f)
                .shadow(0.05f, 0.08f, 0.15f, 0.18f)
                .consoleBackground(0.945f, 0.961f, 0.984f)
                .viewportChrome(0.965f, 0.976f, 0.992f, 0.92f)
                .build();
    }

    private static final class Builder {
        Color canvas = new Color(0, 0, 0, 1);
        Color background = new Color(0, 0, 0, 1);
        Color surface = new Color(0, 0, 0, 1);
        Color surfaceRaised = new Color(0, 0, 0, 1);
        Color surfaceHover = new Color(0, 0, 0, 1);
        Color surfacePressed = new Color(0, 0, 0, 1);
        Color border = new Color(1, 1, 1, 1);
        Color borderStrong = new Color(1, 1, 1, 1);
        Color textPrimary = new Color(1, 1, 1, 1);
        Color textSecondary = new Color(1, 1, 1, 1);
        Color textMuted = new Color(1, 1, 1, 1);
        Color textDisabled = new Color(1, 1, 1, 1);
        Color accent = new Color(1, 1, 1, 1);
        Color accentHover = new Color(1, 1, 1, 1);
        Color accentPressed = new Color(1, 1, 1, 1);
        Color accentSoft = new Color(1, 1, 1, 1);
        Color accentText = new Color(1, 1, 1, 1);
        Color accentOnSurface = new Color(1, 1, 1, 1);
        Color secondary = new Color(1, 1, 1, 1);
        Color success = new Color(1, 1, 1, 1);
        Color warning = new Color(1, 1, 1, 1);
        Color danger = new Color(1, 1, 1, 1);
        Color dangerHover = new Color(1, 1, 1, 1);
        Color info = new Color(1, 1, 1, 1);
        Color selection = new Color(1, 1, 1, 1);
        Color selectionBorder = new Color(1, 1, 1, 1);
        Color focusRing = new Color(1, 1, 1, 1);
        Color scrim = new Color(0, 0, 0, 0.7f);
        Color shadow = new Color(0, 0, 0, 0.3f);
        Color consoleBackground = new Color(0, 0, 0, 1);
        Color viewportChrome = new Color(0, 0, 0, 0.8f);

        Builder() {
        }

        Builder(UiPalette p) {
            canvas = p.canvas.cpy();
            background = p.background.cpy();
            surface = p.surface.cpy();
            surfaceRaised = p.surfaceRaised.cpy();
            surfaceHover = p.surfaceHover.cpy();
            surfacePressed = p.surfacePressed.cpy();
            border = p.border.cpy();
            borderStrong = p.borderStrong.cpy();
            textPrimary = p.textPrimary.cpy();
            textSecondary = p.textSecondary.cpy();
            textMuted = p.textMuted.cpy();
            textDisabled = p.textDisabled.cpy();
            accent = p.accent.cpy();
            accentHover = p.accentHover.cpy();
            accentPressed = p.accentPressed.cpy();
            accentSoft = p.accentSoft.cpy();
            accentText = p.accentText.cpy();
            accentOnSurface = p.accentOnSurface.cpy();
            secondary = p.secondary.cpy();
            success = p.success.cpy();
            warning = p.warning.cpy();
            danger = p.danger.cpy();
            dangerHover = p.dangerHover.cpy();
            info = p.info.cpy();
            selection = p.selection.cpy();
            selectionBorder = p.selectionBorder.cpy();
            focusRing = p.focusRing.cpy();
            scrim = p.scrim.cpy();
            shadow = p.shadow.cpy();
            consoleBackground = p.consoleBackground.cpy();
            viewportChrome = p.viewportChrome.cpy();
        }

        Builder canvas(float r, float g, float b) { canvas = new Color(r, g, b, 1f); return this; }
        Builder background(float r, float g, float b) { background = new Color(r, g, b, 1f); return this; }
        Builder surface(float r, float g, float b) { surface = new Color(r, g, b, 1f); return this; }
        Builder surfaceRaised(float r, float g, float b) { surfaceRaised = new Color(r, g, b, 1f); return this; }
        Builder surfaceHover(float r, float g, float b) { surfaceHover = new Color(r, g, b, 1f); return this; }
        Builder surfacePressed(float r, float g, float b) { surfacePressed = new Color(r, g, b, 1f); return this; }
        Builder border(float r, float g, float b) { border = new Color(r, g, b, 1f); return this; }
        Builder borderStrong(float r, float g, float b) { borderStrong = new Color(r, g, b, 1f); return this; }
        Builder textPrimary(float r, float g, float b) { textPrimary = new Color(r, g, b, 1f); return this; }
        Builder textSecondary(float r, float g, float b) { textSecondary = new Color(r, g, b, 1f); return this; }
        Builder textMuted(float r, float g, float b) { textMuted = new Color(r, g, b, 1f); return this; }
        Builder textDisabled(float r, float g, float b) { textDisabled = new Color(r, g, b, 1f); return this; }
        Builder accent(float r, float g, float b) { accent = new Color(r, g, b, 1f); return this; }
        Builder accentHover(float r, float g, float b) { accentHover = new Color(r, g, b, 1f); return this; }
        Builder accentPressed(float r, float g, float b) { accentPressed = new Color(r, g, b, 1f); return this; }
        Builder accentSoft(float r, float g, float b) { accentSoft = new Color(r, g, b, 1f); return this; }
        Builder accentText(float r, float g, float b) { accentText = new Color(r, g, b, 1f); return this; }
        Builder accentOnSurface(float r, float g, float b) { accentOnSurface = new Color(r, g, b, 1f); return this; }
        Builder secondary(float r, float g, float b) { secondary = new Color(r, g, b, 1f); return this; }
        Builder success(float r, float g, float b) { success = new Color(r, g, b, 1f); return this; }
        Builder warning(float r, float g, float b) { warning = new Color(r, g, b, 1f); return this; }
        Builder danger(float r, float g, float b) { danger = new Color(r, g, b, 1f); return this; }
        Builder dangerHover(float r, float g, float b) { dangerHover = new Color(r, g, b, 1f); return this; }
        Builder info(float r, float g, float b) { info = new Color(r, g, b, 1f); return this; }
        Builder selection(float r, float g, float b) { selection = new Color(r, g, b, 1f); return this; }
        Builder selectionBorder(float r, float g, float b) { selectionBorder = new Color(r, g, b, 1f); return this; }
        Builder focusRing(float r, float g, float b) { focusRing = new Color(r, g, b, 1f); return this; }
        Builder scrim(float r, float g, float b, float a) { scrim = new Color(r, g, b, a); return this; }
        Builder shadow(float r, float g, float b, float a) { shadow = new Color(r, g, b, a); return this; }
        Builder consoleBackground(float r, float g, float b) { consoleBackground = new Color(r, g, b, 1f); return this; }
        Builder viewportChrome(float r, float g, float b, float a) { viewportChrome = new Color(r, g, b, a); return this; }

        UiPalette build() {
            return new UiPalette(this);
        }
    }
}
