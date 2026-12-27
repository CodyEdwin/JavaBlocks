package com.javablocks.editor;

import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Toolkit;

/**
 * Chooses a Studio window rectangle that always fits on the current screen. The preferred design
 * size is 1440x900, but on smaller or shorter monitors (for example 1600x900, 1366x768 or
 * 1280x720) the window is clamped to the usable desktop area with room reserved for window
 * decorations/taskbars, and centred on the monitor. Set the {@code javablocks.studio.windowWidth}
 * / {@code javablocks.studio.windowHeight} system properties to request a smaller preferred size
 * (still clamped to the screen).
 */
public final class StudioWindow {
    public static final int PREFERRED_WIDTH = 1440;
    public static final int PREFERRED_HEIGHT = 900;
    /** Horizontal room reserved for window borders / breathing space. */
    public static final int SCREEN_MARGIN_X = 32;
    /** Vertical room reserved for title bar, dock/taskbar panels and breathing space. */
    public static final int SCREEN_MARGIN_Y = 72;
    public static final int MIN_WIDTH = 800;
    public static final int MIN_HEIGHT = 520;

    /** Window bounds in desktop coordinates. Negative x/y means "let the window manager place it". */
    public record Bounds(int x, int y, int width, int height) {
    }

    private StudioWindow() {
    }

    /** Computes the Studio window rectangle for the current desktop, respecting optional size properties. */
    public static Bounds computeBounds() {
        int preferredWidth = Integer.getInteger("javablocks.studio.windowWidth", PREFERRED_WIDTH);
        int preferredHeight = Integer.getInteger("javablocks.studio.windowHeight", PREFERRED_HEIGHT);
        Rectangle usable = usableScreenBounds();
        if (usable == null) {
            return new Bounds(-1, -1, clampPreferredWidth(preferredWidth), clampPreferredHeight(preferredHeight));
        }
        return fit(usable, preferredWidth, preferredHeight);
    }

    /** Fits the preferred size inside {@code usable} (desktop coordinates), centring the window. */
    public static Bounds fit(Rectangle usable, int preferredWidth, int preferredHeight) {
        if (usable == null || usable.width <= 0 || usable.height <= 0) {
            return new Bounds(-1, -1, clampPreferredWidth(preferredWidth), clampPreferredHeight(preferredHeight));
        }
        int availableWidth = Math.max(MIN_WIDTH, usable.width - SCREEN_MARGIN_X);
        int availableHeight = Math.max(MIN_HEIGHT, usable.height - SCREEN_MARGIN_Y);
        int width = Math.min(clampPreferredWidth(preferredWidth), availableWidth);
        int height = Math.min(clampPreferredHeight(preferredHeight), availableHeight);
        // Never exceed the physical usable desktop even on extremely small screens.
        width = Math.max(640, Math.min(width, usable.width));
        height = Math.max(480, Math.min(height, usable.height));
        int x = usable.x + Math.max(0, (usable.width - width) / 2);
        int y = usable.y + Math.max(0, (usable.height - height) / 2);
        return new Bounds(x, y, width, height);
    }

    private static int clampPreferredWidth(int requested) {
        if (requested <= 0) return PREFERRED_WIDTH;
        return Math.max(MIN_WIDTH, Math.min(4096, requested));
    }

    private static int clampPreferredHeight(int requested) {
        if (requested <= 0) return PREFERRED_HEIGHT;
        return Math.max(MIN_HEIGHT, Math.min(2160, requested));
    }

    private static Rectangle usableScreenBounds() {
        try {
            if (GraphicsEnvironment.isHeadless()) return null;
            GraphicsEnvironment environment = GraphicsEnvironment.getLocalGraphicsEnvironment();
            Rectangle bounds = environment.getMaximumWindowBounds();
            if (bounds != null && bounds.width >= 640 && bounds.height >= 480) return bounds;
            Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
            if (screen != null && screen.width > 0 && screen.height > 0) {
                return new Rectangle(0, 0, screen.width, screen.height);
            }
        } catch (Throwable ignored) {
            // Fall through to preferred non-clamped size if AWT cannot query the display.
        }
        return null;
    }
}
