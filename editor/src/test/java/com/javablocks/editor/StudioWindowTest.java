package com.javablocks.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Rectangle;

import org.junit.jupiter.api.Test;

class StudioWindowTest {

    private static void assertFits(Rectangle usable, StudioWindow.Bounds bounds) {
        assertTrue(bounds.width() <= usable.width, "width fits usable area");
        assertTrue(bounds.height() <= usable.height, "height fits usable area");
        assertTrue(bounds.x() >= usable.x && bounds.y() >= usable.y, "window origin inside usable area");
        assertTrue(bounds.x() + bounds.width() <= usable.x + usable.width, "window right edge inside usable area");
        assertTrue(bounds.y() + bounds.height() <= usable.y + usable.height, "window bottom edge inside usable area");
    }

    @Test
    void preferredSizeUsedOnLargeDesktop() {
        Rectangle usable = new Rectangle(0, 0, 1920, 1032);
        StudioWindow.Bounds bounds = StudioWindow.fit(usable, 1440, 900);
        assertEquals(1440, bounds.width());
        assertEquals(900, bounds.height());
        assertEquals(240, bounds.x());
        assertEquals(66, bounds.y());
        assertFits(usable, bounds);
    }

    @Test
    void clampsHeightOn1600x900DisplayIncludingTitleBarRoom() {
        Rectangle usable = new Rectangle(0, 0, 1600, 900);
        StudioWindow.Bounds bounds = StudioWindow.fit(usable, 1440, 900);
        assertEquals(1440, bounds.width());
        assertEquals(900 - StudioWindow.SCREEN_MARGIN_Y, bounds.height());
        assertTrue(bounds.height() < usable.height, "reserves room for window decorations");
        assertEquals(80, bounds.x());
        assertEquals(36, bounds.y());
        assertFits(usable, bounds);
    }

    @Test
    void clampsToLaptopDisplays() {
        Rectangle usable768 = new Rectangle(0, 40, 1366, 728);
        StudioWindow.Bounds bounds768 = StudioWindow.fit(usable768, 1440, 900);
        assertFits(usable768, bounds768);
        assertEquals(1334, bounds768.width());
        assertEquals(656, bounds768.height());

        Rectangle usable720 = new Rectangle(0, 0, 1280, 720);
        StudioWindow.Bounds bounds720 = StudioWindow.fit(usable720, 1440, 900);
        assertEquals(1248, bounds720.width());
        assertEquals(648, bounds720.height());
        assertFits(usable720, bounds720);

        Rectangle small = new Rectangle(0, 0, 1024, 600);
        StudioWindow.Bounds smallBounds = StudioWindow.fit(small, 1440, 900);
        assertEquals(992, smallBounds.width());
        assertEquals(528, smallBounds.height());
        assertFits(small, smallBounds);
    }

    @Test
    void respectsSmallerPreferredOverride() {
        Rectangle usable = new Rectangle(100, 50, 1920, 1080);
        StudioWindow.Bounds bounds = StudioWindow.fit(usable, 1200, 760);
        assertEquals(1200, bounds.width());
        assertEquals(760, bounds.height());
        assertEquals(460, bounds.x());
        assertEquals(210, bounds.y());
        assertFits(usable, bounds);
    }

    @Test
    void handlesUnknownDesktopGracefully() {
        StudioWindow.Bounds bounds = StudioWindow.fit(null, 1440, 900);
        assertEquals(-1, bounds.x());
        assertEquals(-1, bounds.y());
        assertEquals(1440, bounds.width());
        assertEquals(900, bounds.height());
        StudioWindow.Bounds tiny = StudioWindow.fit(new Rectangle(0, 0, 100, 100), 1440, 900);
        assertEquals(640, tiny.width());
        assertEquals(480, tiny.height());
    }
}
