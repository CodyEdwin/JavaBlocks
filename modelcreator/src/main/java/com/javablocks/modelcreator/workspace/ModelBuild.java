package com.javablocks.modelcreator.workspace;

import java.nio.file.Path;

import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.mesh.ModelMesh;
import com.javablocks.modelcreator.mesh.QualityReport;

/** Validated recipe plus compiled mesh and AAA-quality report. */
public record ModelBuild(String slug, Path recipeFile, ModelRecipe recipe, ModelMesh mesh, QualityReport quality) {
}
