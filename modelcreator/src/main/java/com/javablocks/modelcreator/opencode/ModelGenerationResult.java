package com.javablocks.modelcreator.opencode;

import java.nio.file.Path;

import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.mesh.QualityReport;

/** Outcome of an AI model generation (draft plus optional AAA critique/refine pass). */
public record ModelGenerationResult(
        boolean success,
        ModelRecipe recipe,
        Path recipeFile,
        QualityReport draftQuality,
        QualityReport finalQuality,
        OpenCodeResult draftResult,
        OpenCodeResult refineResult,
        boolean refined,
        String error,
        String notice
) {
    public QualityReport quality() {
        return finalQuality != null ? finalQuality : draftQuality;
    }

    public static ModelGenerationResult failure(String error, Path recipeFile, OpenCodeResult draftResult, OpenCodeResult refineResult) {
        return new ModelGenerationResult(false, null, recipeFile, null, null, draftResult, refineResult, false,
                error == null ? "Model generation failed" : error, null);
    }
}
