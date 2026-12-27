package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.javablocks.core.debug.Profiler;
import com.javablocks.core.resource.ResourcePath;

class ProfilerAndResourcePathTest {
    @Test
    void profilerAggregatesFramesAndSections() {
        Profiler profiler = new Profiler();
        profiler.record("Render", 1_000_000);
        profiler.record("Physics", 500_000);
        profiler.endFrame(2_000_000);
        profiler.record("Render", 3_000_000);
        profiler.endFrame(4_000_000);

        assertEquals(2, profiler.frameCount());
        assertEquals(3.0, profiler.averageFrameMs(), 1.0e-6);
        assertEquals(4.0, profiler.lastFrameMs(), 1.0e-6);
        assertEquals(4.0, profiler.peakFrameMs(), 1.0e-6);
        assertEquals(2.0, profiler.averageSectionMs("Render"), 1.0e-6);
        assertEquals(3.0, profiler.lastSectionMs("Render"), 1.0e-6);
        assertEquals(3.0, profiler.peakSectionMs("Render"), 1.0e-6);
        assertEquals(2, profiler.totalSectionCalls("Render"));
        assertEquals(0.0, profiler.averageSectionMs("Unknown"), 1.0e-6);
        assertEquals(1000.0 / 3.0, profiler.estimatedFps(), 1.0e-3);
        String report = profiler.report();
        assertTrue(report.contains("Render"));
        assertTrue(report.contains("Physics"));
        profiler.reset();
        assertEquals(0, profiler.frameCount());
        assertEquals(0, profiler.sectionNames().size);
    }

    @Test
    void resourcePathsNormalizeAndBlockTraversal() {
        ResourcePath p = ResourcePath.of("res://textures\\hero.png");
        assertEquals("res://textures/hero.png", p.toString());
        assertEquals("hero.png", p.fileName());
        assertEquals("hero", p.baseName());
        assertEquals("png", p.extension());
        assertEquals("res://textures/hero.png", ResourcePath.of("textures/./hero.png").toString());
        assertEquals("res://textures/hero.png", ResourcePath.resolve("res://textures/base.png", "../textures/hero.png").toString());
        assertEquals("res://textures/hero.png", ResourcePath.resolve("res://textures/", "hero.png").toString());
        assertEquals("res://audio/music.ogg", ResourcePath.of("res://audio/music.ogg").toString());
        assertEquals("res://textures/other.png", p.sibling("other.png").toString());

        assertThrows(IllegalArgumentException.class, () -> ResourcePath.of("res://../secret"));
        assertThrows(IllegalArgumentException.class, () -> ResourcePath.of(""));
        assertThrows(IllegalArgumentException.class, () -> ResourcePath.of("res://bad name.png"));
        assertThrows(IllegalArgumentException.class, () -> ResourcePath.resolve("res://textures/", "../../escape.png"));
    }
}
