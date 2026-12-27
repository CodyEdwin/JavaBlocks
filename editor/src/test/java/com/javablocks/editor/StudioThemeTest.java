package com.javablocks.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.javablocks.ui.UiTheme;

class StudioThemeTest {

    @Test
    void themeKeyNormalizationDefaultsToDark() {
        assertEquals("dark", StudioApplication.normalizeThemeKey(null));
        assertEquals("dark", StudioApplication.normalizeThemeKey(""));
        assertEquals("dark", StudioApplication.normalizeThemeKey("dark"));
        assertEquals("dark", StudioApplication.normalizeThemeKey("unknown-theme"));
        assertEquals("light", StudioApplication.normalizeThemeKey("Light"));
        assertEquals("light", StudioApplication.normalizeThemeKey("  light-mode "));
        assertEquals("contrast", StudioApplication.normalizeThemeKey("high-contrast"));
        assertEquals("contrast", StudioApplication.normalizeThemeKey("contrast"));
    }

    @Test
    void themeForBuildsDarkByDefaultAndLightOnRequest() {
        UiTheme fallback = StudioApplication.themeFor(null);
        assertTrue(fallback.dark);
        assertEquals("JavaBlocks Studio Dark", fallback.name);
        assertTrue(fallback.contrastFailures().isEmpty());

        UiTheme light = StudioApplication.themeFor("light");
        assertFalse(light.dark);
        assertEquals("JavaBlocks Light", light.name);
        assertTrue(light.contrastFailures().isEmpty());

        UiTheme contrast = StudioApplication.themeFor("contrast");
        assertTrue(contrast.dark);
        assertTrue(contrast.name.contains("High Contrast"));
        assertTrue(contrast.contrastFailures().isEmpty());
    }

    @Test
    void materialPresetsAreUniqueFriendlyAndResolvable() {
        Set<String> ids = new HashSet<>();
        for (String[] preset : StudioApplication.MATERIAL_PRESETS) {
            assertTrue(ids.add(preset[0]), "duplicate material id " + preset[0]);
            assertFalse(preset[1].isBlank());
            assertEquals(preset[1], StudioApplication.materialDisplayName(preset[0]));
            assertNotNull(preset[1]);
        }
        assertTrue(ids.containsAll(Set.of("gold", "brushed_steel", "cobalt_plastic", "neon_cyan", "glass")));
        assertEquals("Brushed Steel", StudioApplication.materialDisplayName("brushed_steel"));
        assertEquals("custom_matte", StudioApplication.materialDisplayName("custom_matte"));
        assertEquals("None", StudioApplication.materialDisplayName(null));
        assertEquals("None", StudioApplication.materialDisplayName("  "));
    }
}
