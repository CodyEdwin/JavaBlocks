package com.javablocks.modelcreator.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.StarterRecipes;
import com.javablocks.modelcreator.format.Vec3;

class ModelQualityAnalyzerTest {
    @Test
    void singlePrimitiveScoresLowAndGetsActionableWarnings() {
        ModelRecipe box = new ModelRecipe("Box", "", Map.of(), List.of(
                Part.of("cube", new Shape.Box(1f, 1f, 1f), "gold").at(0f, 0.5f, 0f)));
        QualityReport report = ModelQualityAnalyzer.analyze(box);
        assertTrue(report.score() < 40, report.detailedText());
        assertFalse(report.aaaReady());
        assertEquals("D", report.grade());
        assertEquals(1, report.parts());
        assertEquals(1, report.materials());
        assertEquals(1, report.distinctShapes());
        assertTrue(report.warnings().stream().anyMatch(w -> w.contains("part")));
        assertTrue(report.warnings().stream().anyMatch(w -> w.contains("material")));
        assertTrue(report.warnings().stream().anyMatch(w -> w.contains("shape families")));
        assertTrue(report.summary().contains("Quality score:"));
        assertTrue(report.detailedText().contains("Warnings / improvements"));
    }

    @Test
    void layeredStarterAndShowcaseAreAaaReady() {
        QualityReport starter = ModelQualityAnalyzer.analyze(StarterRecipes.starter("Beacon"));
        assertTrue(starter.score() >= 75, starter.detailedText());
        assertTrue(starter.aaaReady(), starter.detailedText());
        assertTrue(starter.grade().equals("S") || starter.grade().equals("A"));
        assertEquals(13, starter.parts());
        assertTrue(starter.triangles() > 500);
        assertTrue(starter.warnings().stream().noneMatch(w -> w.contains("single primitive")));

        QualityReport showcase = ModelQualityAnalyzer.analyze(StarterRecipes.showcase("Showcase"));
        assertTrue(showcase.score() >= 75, showcase.detailedText());
        assertFalse(showcase.aaaReady(), "nine-part shape showcase should be told to add hero-asset density");
        assertEquals("B", showcase.grade(), "sparse part count should cap the grade below AAA");
        assertTrue(showcase.warnings().stream().anyMatch(w -> w.contains("Part count 9")));
        assertTrue(showcase.strengths().stream().anyMatch(s -> s.contains("shape vocabulary")));
        assertTrue(showcase.strengths().stream().anyMatch(s -> s.contains("Emissive accent")));
    }

    @Test
    void groundingWarningsDetectBelowGroundAndFloatingModels() {
        ModelRecipe below = new ModelRecipe("Buried", "", Map.of(), List.of(
                Part.of("cube", new Shape.Box(1f, 1f, 1f), "gold").at(0f, -2f, 0f)));
        QualityReport belowReport = ModelQualityAnalyzer.analyze(below);
        assertTrue(belowReport.warnings().stream().anyMatch(w -> w.contains("below y=0")), belowReport.detailedText());
        assertFalse(belowReport.aaaReady());

        ModelRecipe floating = new ModelRecipe("Floating", "", Map.of(), List.of(
                Part.of("cube", new Shape.Box(1f, 1f, 1f), "gold").at(0f, 10f, 0f)));
        QualityReport floatReport = ModelQualityAnalyzer.analyze(floating);
        assertTrue(floatReport.warnings().stream().anyMatch(w -> w.contains("floats")));
    }
}
