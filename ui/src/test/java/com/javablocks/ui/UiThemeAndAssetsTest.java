package com.javablocks.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;

class UiThemeAndAssetsTest {

    @Test
    void defaultThemeIsDarkAndBothModesMeetContrastBar() {
        UiTheme dark = UiTheme.studioDark();
        assertTrue(dark.dark, "Studio Dark must be the default dark theme");
        assertEquals("JavaBlocks Studio Dark", dark.name);
        assertTrue(dark.contrastFailures().isEmpty(), "dark theme contrast failures: " + dark.contrastFailures());

        UiTheme highContrast = UiTheme.studioDarkHighContrast();
        assertTrue(highContrast.dark);
        assertTrue(highContrast.contrastFailures().isEmpty(),
                "high-contrast theme failures: " + highContrast.contrastFailures());
        assertTrue(UiTheme.contrast(highContrast.palette.textMuted, highContrast.palette.surface)
                > UiTheme.contrast(dark.palette.textMuted, dark.palette.surface), "high contrast should boost muted text");

        UiTheme light = UiTheme.light();
        assertFalse(light.dark, "Light theme must be flagged as light mode");
        assertTrue(light.contrastFailures().isEmpty(), "light theme contrast failures: " + light.contrastFailures());
        assertTrue(light.palette.surface.r > dark.palette.surface.r, "light surface is brighter than dark surface");
    }

    @Test
    void contrastMathMatchesWcagExtremes() {
        assertEquals(21.0, UiTheme.contrast(Color.WHITE, Color.BLACK), 0.01);
        assertEquals(1.0, UiTheme.contrast(Color.WHITE, Color.WHITE), 0.001);
        assertTrue(UiTheme.contrast(new Color(0.5f, 0.5f, 0.5f, 1f), Color.BLACK) > 4.0);
        assertEquals(1.0, UiTheme.relativeLuminance(Color.WHITE), 1.0e-6);
        assertEquals(0.0, UiTheme.relativeLuminance(Color.BLACK), 1.0e-6);
        // Alpha is ignored for luminance: transparent red and opaque red share the same luminance.
        assertEquals(UiTheme.relativeLuminance(new Color(1f, 0f, 0f, 1f)),
                UiTheme.relativeLuminance(new Color(1f, 0f, 0f, 0.2f)), 1.0e-6);
    }

    @Test
    void spacingAndRadiusTokensAreThemeAware() {
        UiTheme theme = UiTheme.studioDark();
        assertEquals(4f, theme.space(1));
        assertEquals(8f, theme.space(2));
        assertEquals(24f, theme.space(6));
        assertEquals(34f, theme.controlHeight);
        assertEquals(30f, theme.statusBarHeight);
        assertTrue(theme.radiusSmall < theme.radiusMedium && theme.radiusMedium < theme.radiusLarge);
        assertTrue(UiTheme.mix(Color.BLACK, Color.WHITE, 0.5f).r > 0.49f);
        assertEquals(0.25f, UiTheme.withAlpha(Color.WHITE, 0.25f).a, 1.0e-6f);
    }

    @Test
    void everyNamedIconRasterizesUsableCoverage() {
        Set<String> names = new HashSet<>(UiIconMasks.names());
        assertTrue(names.size() >= 28, "expected a rich icon set, got " + names.size());
        for (String required : new String[]{"cube", "sphere", "folder", "layers", "play", "pause", "stop", "plus", "trash",
                "save", "undo", "redo", "sparkles", "terminal", "controller", "search", "settings", "eye", "chevronDown",
                "chevronRight", "close", "check", "warning", "info", "refresh", "camera", "light"}) {
            assertTrue(names.contains(required), "missing icon " + required);
        }
        int size = 20;
        int total = size * size * 255;
        for (String name : names) {
            byte[] alpha = UiIconMasks.rasterize(name, size);
            assertEquals(size * size, alpha.length, name);
            int coverage = UiIconMasks.coverage(alpha, size);
            assertTrue(coverage > total * 0.04, name + " coverage too sparse: " + coverage);
            assertTrue(coverage < total * 0.80, name + " coverage too dense: " + coverage);
            assertTrue(alpha[0] == 0 || alpha[size - 1] == 0, name + " should not be a solid block");
        }
        // Distinct icons must actually differ.
        assertFalse(Arrays.equals(UiIconMasks.rasterize("play", size), UiIconMasks.rasterize("pause", size)));
        assertFalse(Arrays.equals(UiIconMasks.rasterize("chevronDown", size), UiIconMasks.rasterize("chevronRight", size)));
        assertThrows(IllegalArgumentException.class, () -> UiIconMasks.rasterize("not-an-icon", size));
        assertThrows(IllegalArgumentException.class, () -> UiIconMasks.rasterize("play", 2));
    }

    @Test
    void iconPreviewAndCoverageValidation() {
        String preview = UiIconMasks.preview("check", 16);
        String[] lines = preview.split("\n");
        assertEquals(16, lines.length);
        assertEquals(16, lines[0].length());
        assertTrue(preview.contains("#"));
        byte[] mask = UiIconMasks.rasterize("dot", 8);
        assertEquals(UiIconMasks.coverage(mask, 8), UiIconMasks.coverage(mask, 8));
        assertThrows(IllegalArgumentException.class, () -> UiIconMasks.coverage(new byte[3], 8));
    }

    @Test
    void roundedMasksClampRadiusAndOutlineInteriorIsEmpty() {
        byte[] square = UiRoundedMask.rasterize(12, 0);
        assertEquals(255, square[0] & 0xff, "radius 0 fills corners");
        byte[] circle = UiRoundedMask.rasterize(12, 100);
        assertEquals(0, circle[0] & 0xff, "clamped radius rounds corners away");
        int center = 6 * 12 + 6;
        assertTrue((circle[center] & 0xff) > 240, "centre stays opaque");
        assertTrue((square[center] & 0xff) > 240);

        byte[] outline = UiRoundedMask.rasterizeOutline(14, 5, 2);
        assertEquals(0, outline[7 * 14 + 7] & 0xff, "outline interior is transparent");
        assertTrue((outline[0 * 14 + 7] & 0xff) > 200, "outline top edge is opaque");
        assertEquals(0, outline[7 * 14 + 7] & 0xff);
        assertThrows(IllegalArgumentException.class, () -> UiRoundedMask.rasterize(2, 1));
        assertThrows(IllegalArgumentException.class, () -> UiRoundedMask.rasterizeOutline(12, 4, 0));
    }

    @Test
    void roundedPixmapDrawsFillAndBorderPixels() {
        com.badlogic.gdx.utils.GdxNativesLoader.load();
        Color fill = new Color(0.1f, 0.2f, 0.3f, 1f);
        Color border = new Color(0.9f, 0.8f, 0.1f, 1f);
        Pixmap pixmap = UiDrawables.roundedPixmap(20, 8, 1, fill, border);
        try {
            assertEquals(20, pixmap.getWidth());
            assertEquals(0, pixmap.getPixel(0, 0) & 0xff, "corner is transparent");
            int centre = pixmap.getPixel(10, 10);
            assertEquals(Math.round(fill.r * 255f), (centre >>> 24) & 0xff, 1);
            assertEquals(Math.round(fill.g * 255f), (centre >>> 16) & 0xff, 1);
            assertEquals(Math.round(fill.b * 255f), (centre >>> 8) & 0xff, 1);
            assertEquals(255, centre & 0xff);
            int topEdge = pixmap.getPixel(10, 0);
            assertEquals(Math.round(border.r * 255f), (topEdge >>> 24) & 0xff, 1);
            assertEquals(Math.round(border.g * 255f), (topEdge >>> 16) & 0xff, 1);
            assertEquals(Math.round(border.b * 255f), (topEdge >>> 8) & 0xff, 1);
            // Fully transparent drawable (used by ghost/transparent states) must stay invisible.
            Pixmap clear = UiDrawables.roundedPixmap(12, 4, 1, new Color(0, 0, 0, 0), new Color(0, 0, 0, 0));
            for (int y = 0; y < 12; y++) {
                for (int x = 0; x < 12; x++) assertEquals(0, clear.getPixel(x, y));
            }
            clear.dispose();
            assertThrows(IllegalArgumentException.class, () -> UiDrawables.roundedPixmap(2, 1, 0, fill, border));
        } finally {
            pixmap.dispose();
        }
    }

    @Test
    void skinBuilderDeclaresTheDocumentedStyleCatalog() {
        assertTrue(UiSkinBuilder.LABEL_STYLES.length >= 18);
        assertNotNull(UiSkinBuilder.BUTTON_STYLES);
        assertEquals(9, UiSkinBuilder.BUTTON_STYLES.length);
        assertEquals(4, UiSkinBuilder.FIELD_STYLES.length);
        Set<String> drawables = new HashSet<>(Arrays.asList(UiSkinBuilder.DRAWABLE_NAMES));
        assertTrue(drawables.containsAll(Set.of("panel", "toolbar", "field", "search", "pill-accent", "toast-success",
                "row-selected", "scroll-knob-v", "window", "palette")));
    }
}
